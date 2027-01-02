"""Add a verified firmware profile to a sealed HMI+ USB release."""

import argparse
import ast
from copy import copy
from dataclasses import dataclass, field
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
from typing import Callable, Optional
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from module_tools import validate_release  # noqa: E402
from mu1969_hmi import build_tile_runtime
from mu0889_native import CARPLAY_FIRMWARE_H40
from mu1899_native import CARPLAY_FIRMWARE_1899
from prepare_smartlink_update import (
    CLUSTER, HERE, SMARTLINK, build_payloads, json_bytes, pinned, sha, upstream_patches,
)
from prepare_mu1940 import replace_once

HMI = 'HMI+/system/hmi/'
APP = '/lge/app_rw/smartlink/androidauto/androidauto'
RECEIVER = '/lge/app_rw/lib64/libreceiver-lib.so'


@dataclass(frozen=True)
class FirmwareUpdate:
    software: str
    firmware: str
    stock_hmi: dict
    stock_skins: dict
    native_stock: dict
    native_payload: Callable
    guide: tuple
    notes: str
    smartlink_stock: dict = field(default_factory=dict)
    carplay_changes: Optional[Callable] = None
    minimum_sequence: int = 0
    title: str = ''               # Changelog heading, if it is not "support"
    own_modules: bool = False     # Ship a separate module set, built by build_mu0889.py
    supervisor: bool = False      # Needs the maintained cluster supervisor instead of the one in the base package
    optional_audio: bool = False  # Install without the audio change if this unit has another audio table
    screen: Optional[dict] = None  # Refuse units of this firmware with other files, such as those of another screen


def definitions(source):
    result = {}
    for node in ast.parse(source).body:
        if isinstance(node, ast.FunctionDef):
            result[node.name] = node
        elif isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
            result[node.targets[0].id] = node
    return result


def carplay_activation(base_source, update, patches):
    # Keep the sealed receiver staging and rollback, and replace the ABI data and selector.
    live = (HERE.parents[1] / 'moi3-carplay-cluster/activate.py').read_text(encoding='utf-8')
    definitions_live = definitions(live)
    stock = update.smartlink_stock.get('carplay')
    expected = patches['carplay'][stock][0] if stock else None
    if ast.literal_eval(definitions_live['ALTITUDE_PATCHED'].value).get(update.software) != expected:
        raise ValueError(f'The MU{update.software} CarPlay altitude pin differs from the verified profile')
    definitions_base = definitions(base_source)
    result = base_source.splitlines(keepends=True)
    live_lines = live.splitlines(keepends=True)
    names = ('STOCK', 'ALTITUDE_PATCHED', 'display_bindings', 'firmware')
    for name in sorted(names, key=lambda member: definitions_base[member].lineno, reverse=True):
        before, after = definitions_base[name], definitions_live[name]
        snippet = ''.join(live_lines[after.lineno - 1:after.end_lineno])
        if name == 'firmware':
            snippet = snippet.replace(CARPLAY_FIRMWARE_1899, '').replace(CARPLAY_FIRMWARE_H40, '')
        result[before.lineno - 1:before.end_lineno] = snippet.splitlines(keepends=True)
    return ''.join(result).encode('utf-8')


def cluster_changes(archive, dump, update, patches):
    changes = {}
    if update.smartlink_stock:
        version = update.software
        changes.update(build_payloads({version: dump}, patches, {version: update.smartlink_stock}))
        profile = SMARTLINK + 'profile'
        changes[profile] = archive.read(profile) + changes[profile]
        counter = SMARTLINK + 'counter.py'
        if changes.pop(counter) != archive.read(counter):
            raise ValueError('Unexpected change to the shared Simplenav counter')
    if update.carplay_changes:
        changes.update(update.carplay_changes(archive))
    elif update.smartlink_stock.get('carplay'):
        activation = CLUSTER + 'activate.py'
        changes[activation] = carplay_activation(archive.read(activation).decode('utf-8'), update, patches)
    if update.supervisor:
        source = (HERE.parents[1] / 'moi3-aa-cluster/cluster-supervisor.sh').read_bytes().replace(b'\r\n', b'\n')
        changes[CLUSTER + 'cluster-supervisor.sh'] = source
    if not changes:
        return changes
    checksum = CLUSTER + 'SHA256SUMS'
    inventory = {name: digest for digest, name in
                 (line.split() for line in archive.read(checksum).decode('ascii').splitlines())}
    inventory.update((name[len(CLUSTER):], sha(data)) for name, data in changes.items())
    changes[checksum] = ''.join(f'{digest}  {name}\n' for name, digest in sorted(inventory.items())).encode('ascii')
    return changes


def module_set(update, modules):
    """Return the firmware's own module files. The engine installs them instead of system/hmi."""
    release = validate_release(modules)
    main = next(digest for path, digest in update.stock_hmi.items() if path.startswith('/vw/hmi/jar/'))
    if release['main_jar_sha256'] != main:
        raise ValueError(f'The module set was not built for MU{update.software}')
    names = ['loader.jar', 'manifest.json', 'modules.properties', *(module['jar'] for module in release['modules'])]
    return [module['id'] for module in release['modules']], {name: (modules / name).read_bytes() for name in names}


def assemble(archive, dump, reference, update, release, patches, modules=None):
    for path, digest in update.stock_hmi.items():
        pinned(dump / path.lstrip('/'), digest)
    package_member = 'HMI+/package.json'
    manifest_member = HMI + 'manifest.json'
    package = json.loads(archive.read(package_member))
    manifest = json.loads(archive.read(manifest_member))
    changes = cluster_changes(archive, dump, update, patches)
    changes['HMI+/installer/engine.py'] = (HERE / 'engine.py').read_bytes().replace(b'\r\n', b'\n')
    software, firmware = update.software, update.firmware
    native_folder = f'native-variants/{software}/'
    native = update.native_payload(archive, dump, reference)
    if set(native) != {'androidauto-nav-startup', 'cluster-control.so', 'boot-runtime.sh'}:
        raise ValueError(f'Invalid MU{software} native payload inventory')
    package['native_variant_' + software] = {
        'stock': update.native_stock,
        'native_hashes': {APP: sha(native['androidauto-nav-startup']), RECEIVER: sha(native['cluster-control.so'])},
        'payload': {name: native_folder + name for name in native},
    }
    changes.update(('HMI+/' + native_folder + name, data) for name, data in native.items())
    package['supported_software'].append(software)
    if firmware not in package['supported_firmware']:
        package['supported_firmware'].append(firmware)
    variant = {'stock': update.stock_hmi, 'native_variant': software}
    other = package['hmi_variants'].get(firmware)
    if other is not None:  # Another software version with the same HMI
        if other['stock'] != update.stock_hmi:
            raise ValueError(f'MU{software} has another HMI with the version {firmware}')
        # Installers from before this only know native_variant, so the version that they can have stays there: build it last.
        variant['more_native_variants'] = [*other.get('more_native_variants', []), other['native_variant']]
    if update.optional_audio:
        variant['optional_audio'] = True
    if update.screen:
        variant['screen'] = update.screen
    if update.own_modules:
        folder = f'hmi-variants/{firmware}/'
        variant['module_ids'], files = module_set(update, modules)
        variant['modules'] = folder
        changes.update(('HMI+/' + folder + name, data) for name, data in files.items())
    package['hmi_variants'][firmware] = variant
    package.update(base=package['release'], release=release,
                   sequence=max(package['sequence'] + 1, update.minimum_sequence))

    runtime_member = HMI + 'modules/tile-runtime.jar'
    config_member = HMI + 'modules.properties'
    original_runtime = archive.read(runtime_member)
    runtime = build_tile_runtime(original_runtime, dump, firmware, update.stock_skins) if update.stock_skins else original_runtime
    if runtime != original_runtime:
        module = next(item for item in manifest['modules'] if item['id'] == 'tile-runtime')
        config = replace_once(archive.read(config_member).decode(), 'tile-runtime.sha256=' + module['sha256'],
                              'tile-runtime.sha256=' + sha(runtime)).encode()
        module['sha256'] = sha(runtime)
        manifest['config_sha256'] = sha(config)
        changes.update({runtime_member: runtime, config_member: config})
    title = update.title or f'HMI+ 1.3 MU{software} support'
    manifest.update(release=release, status=title)
    changes[manifest_member] = json_bytes(manifest)
    package['files'].update((name[len('HMI+/'):], sha(data)) for name, data in changes.items())
    changes[package_member] = json_bytes(package)
    introduction = archive.read('START_HERE.html').decode()
    changes['START_HERE.html'] = replace_once(introduction, *update.guide).encode()
    changes['CHANGELOG.md'] = (f'## {title}\n\n{update.notes}\n\n'.encode() + archive.read('CHANGELOG.md'))
    return changes


def build(update, release, base, base_sha, dump, reference, upstream, out, modules=None):
    pinned(base, base_sha)
    patches = upstream_patches(upstream) if update.smartlink_stock else {}
    out.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=out) as directory, ZipFile(base) as archive:
        work = Path(directory)
        changes = assemble(archive, dump, reference, update, release, patches, modules)
        software = sorted(json.loads(changes['HMI+/package.json'])['supported_software'])
        filename = 'HMIPlus-v1.3-MOI3-' + '-'.join(software) + '.zip'
        target = out / filename
        staged = work / filename
        with ZipFile(staged, 'w') as result:
            for item in archive.infolist():
                result.writestr(copy(item), changes.get(item.filename, archive.read(item)))
            for name in sorted(set(changes) - set(archive.namelist())):
                info = ZipInfo(name)
                info.external_attr = 0o644 << 16
                result.writestr(info, changes[name], compress_type=ZIP_DEFLATED)
        with ZipFile(staged) as result:
            names = result.namelist()
            if (result.testzip() is not None or len(names) != len(set(names)) or
                    set(names) != set(archive.namelist()) | set(changes) or any(
                        result.read(name) != (changes[name] if name in changes else archive.read(name)) for name in names)):
                raise ValueError(f'MU{update.software} USB readback differs')
        digest = sha(staged.read_bytes())
        if target.exists() and sha(target.read_bytes()) != digest:
            raise ValueError('Existing build differs. Choose a new output directory.')
        staged.replace(target)
        (out / (filename + '.sha256')).write_bytes((digest + '  ' + filename + '\n').encode('ascii'))
    print(target)


def run(update, release, base, base_sha):
    parser = argparse.ArgumentParser(description=f'Build the MU{update.software} HMI+ USB update.')
    parser.add_argument('--base', default=base, type=Path)
    parser.add_argument('--dump', required=True, type=Path)
    parser.add_argument('--native-input', '--reference-dump', dest='native_input', required=True, type=Path,
                        help='Pinned reference dump or compiled receiver required by the firmware profile')
    parser.add_argument('--upstream', required=bool(update.smartlink_stock), type=Path,
                        help='Pinned lg-moi3-fixes v1.3.0 src directory')
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    build(update, release, args.base, base_sha, args.dump, args.native_input, args.upstream, args.out)

"""Extend the final HMI+ 1.3 USB with the complete supported SmartLink matrix."""
import argparse
import ast
from copy import copy
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from mu0889_native import CARPLAY_FIRMWARE_0889
from mu1899_native import CARPLAY_FIRMWARE_1899
from prepare_mu1940 import replace_once

HERE = Path(__file__).resolve().parent
BUILD = HERE.parent / 'build'
BASE = BUILD / 'HMIPlus-v1.3-final/HMIPlus-v1.3-Final-MOI3-1940-1988-1989.zip'
BASE_SHA = 'e5e7c03af375c0acf0acd0deee8b578b87c6b13709335bee0cdf65c5a1370c91'
RELEASE = '20261228-v13-smartlink-fixes-all-supported'
FILENAME = 'HMIPlus-v1.3-MOI3-1940-1988-1989-smartlink-fixes.zip'
CLUSTER = 'HMI+/system/cluster/'
SMARTLINK = CLUSTER + 'smartlink-fixes/'
SOURCE_SHA = {
    'simplenav': '276c972985a9baf8b2f5646eb8bf3671e2e3928c2bb5f0c21c0acade247e8c20',
    'carplay': 'f8841122e3502d204bb006f1c69140f19fd8c8cdf50c8943c9d7b9cc6f5e8d37',
}
STOCK = {
    '1940': {
        'simplenav': '925fe647edd907f6efda22a3920f46857e2cdfc114386ec9afc76b6074742db6',
        'carplay': '796a7f7e4461010c2ff347838686af11c78132d24707d92515d321e1c9e5e37c',
    },
    '1988': {
        'simplenav': 'f75f8f1926d88e5945e25556a3af661367e31bbb07d6c2611b8ccb773b5cb1cd',
        'carplay': '415911e408de71d388e7fac65d7cb409cff991de574c2bbf8d9be89aaa2e4181',
    },
    '1989': {
        'simplenav': 'b30a3180126b618a23ee2069d681b5f1b957ca1d95824ef7ec63d39c7f89795a',
        'carplay': 'ee8113e636e4465aabb482606ae2470d6746de6e73c1ca3e65d065a8e3cdfc0d',
    },
}
UNITS = {
    'simplenav': '79522413e01fa7bf7507d4fe970193a43e39fdd39547929ecb73ac686e9f7b5c',
    'carplay': '74f1fbab6470f462d937a37cd31a55277a0aa13e9aa2c211f9fb138afde09b3f',
}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def pinned(path, expected):
    data = path.read_bytes()
    if sha(data) != expected:
        raise ValueError(f'Unexpected SHA-256 for {path}')
    return data


def json_bytes(value):
    return (json.dumps(value, indent=2, sort_keys=True) + '\n').encode()


def upstream_patches(upstream):
    patches = {}
    for name, digest in SOURCE_SHA.items():
        path = upstream / (name + '.py')
        namespace = {}
        exec(compile(pinned(path, digest), str(path), 'exec'), namespace)
        patches[name] = {stock: (fixed, edits) for stock, fixed, edits in namespace['VARIANTS']}
    return patches


def stock_path(dump, name):
    relative = Path('smartlink') / name / name
    installed = dump / 'lge/app_rw' / relative
    return installed if installed.is_file() else dump / relative


def build_payloads(dumps, patches, stock_versions=STOCK, units=UNITS):
    files = {}
    profile = []
    for version, stock in stock_versions.items():
        for name, digest in stock.items():
            pinned(dumps[version] / 'lib/systemd/system' / (name + '.service'), units[name])
            program = bytearray(pinned(stock_path(dumps[version], name), digest))
            fixed, edits = patches[name][digest]
            for offset, old, new in edits:
                if len(old) != len(new) or program[offset:offset + len(old)] != old:
                    raise ValueError(f'MU{version} {name} has unexpected bytes at {offset:#x}')
                program[offset:offset + len(old)] = new
            if sha(program) != fixed:
                raise ValueError(f'MU{version} {name} differs from the upstream fixed binary')
            files[SMARTLINK + version + '/' + name] = bytes(program)
            profile.append(f'{version} {name} {digest} {fixed} {units[name]}\n')
    files[SMARTLINK + 'profile'] = ''.join(profile).encode('ascii')
    files[SMARTLINK + 'boot.sh'] = (HERE / 'smartlink_fixes_boot.sh').read_bytes().replace(b'\r\n', b'\n')
    files[SMARTLINK + 'counter.py'] = (HERE / 'smartlink_counter.py').read_bytes().replace(b'\r\n', b'\n')
    return files


def carplay_activation(base_source, patches):
    # Keep the final archive's receiver staging and activation logic. Update
    # only its firmware selector from the maintained CarPlay source.
    source = (HERE.parents[1] / 'moi3-carplay-cluster/activate.py').read_text(encoding='utf-8')
    tree = ast.parse(source)
    pins = next(node for node in tree.body if isinstance(node, ast.Assign)
                and any(isinstance(target, ast.Name) and target.id == 'ALTITUDE_PATCHED'
                        for target in node.targets))
    expected = {version: patches['carplay'][stock['carplay']][0] for version, stock in STOCK.items()}
    maintained = ast.literal_eval(pins.value)
    if {version: maintained.get(version) for version in STOCK} != expected:
        raise ValueError('CarPlay activation hashes differ from the upstream patched binaries')
    lines = source.splitlines(keepends=True)
    function = next(node for node in tree.body if isinstance(node, ast.FunctionDef) and node.name == 'firmware')
    versions = next(node.iter.args[0] for node in function.body if isinstance(node, ast.For)
                    and isinstance(node.iter, ast.Call) and isinstance(node.iter.func, ast.Name)
                    and node.iter.func.id == 'enumerate')
    pins_source = ('ALTITUDE_PATCHED = {\n' + ''.join(
        f'    {version!r}: {digest!r},\n' for version, digest in expected.items()) + '}\n')
    firmware = ''.join(lines[function.lineno - 1:function.end_lineno]).replace(CARPLAY_FIRMWARE_1899, '').replace(CARPLAY_FIRMWARE_0889, '')
    firmware = replace_once(firmware, ast.get_source_segment(source, versions), repr(tuple(STOCK)))
    start = base_source.index('def firmware(root):')
    end = base_source.index('def elf_dynsym(path):', start)
    return base_source[:start] + pins_source + '\n\n\n' + firmware + '\n\n\n' + base_source[end:]


def update_archive(archive, dumps, patches):
    changes = build_payloads(dumps, patches)
    boot = SMARTLINK + 'boot.sh'
    changes[boot] = replace_once(changes[boot].decode('ascii'),
                                 'case "$software" in [0-9][0-9][0-9][0-9])',
                                 'case "$software" in ' + '|'.join(STOCK) + ')').encode('ascii')
    removed = {SMARTLINK + name for name in ('simplenav', 'carplay')}
    old_register = archive.read(CLUSTER + 'boot-register.sh').decode()
    changes[CLUSTER + 'boot-register.sh'] = replace_once(
        old_register, 'MU1940 SmartLink registration skipped', 'SmartLink registration skipped').encode()
    changes[CLUSTER + 'activate.py'] = carplay_activation(
        archive.read(CLUSTER + 'activate.py').decode(), patches).encode()
    inventory = {name: digest for digest, name in
                 (line.split() for line in archive.read(CLUSTER + 'SHA256SUMS').decode().splitlines())}
    for name in removed:
        del inventory[name[len(CLUSTER):]]
    inventory.update((name[len(CLUSTER):], sha(data)) for name, data in changes.items())
    changes[CLUSTER + 'SHA256SUMS'] = ''.join(
        f'{digest}  {name}\n' for name, digest in sorted(inventory.items())).encode('ascii')

    hmi_manifest = 'HMI+/system/hmi/manifest.json'
    manifest = json.loads(archive.read(hmi_manifest))
    manifest.update(release=RELEASE, status='HMI+ 1.3 SmartLink fixes')
    changes[hmi_manifest] = json_bytes(manifest)
    package_member = 'HMI+/package.json'
    package = json.loads(archive.read(package_member))
    if set(package['supported_software']) != set(STOCK):
        raise ValueError('Final USB firmware inventory differs')
    package.update(base=package['release'], release=RELEASE, sequence=package['sequence'] + 1)
    for name in removed:
        del package['files'][name[len('HMI+/'):]]
    package['files'].update((name[len('HMI+/'):], sha(data)) for name, data in changes.items())
    changes[package_member] = json_bytes(package)

    introduction = archive.read('START_HERE.html').decode()
    changes['START_HERE.html'] = replace_once(
        introduction,
        'MU1940 adds HMI skin bindings, Android Auto cluster support, a Simplenav empty-route guard, and the CarPlay altitude correction. Parked vehicle validation is pending for MU1940 and the reconnect guard.',
        'MU1940 adds HMI skin bindings and Android Auto cluster support. MU1940, MU1988 and MU1989 include '
        'the Simplenav empty-route guard and CarPlay altitude correction. MU1988 and MU1989 include '
        'the CarPlay and Bluetooth reconnect guard. The Simplenav and altitude fixes load at the next '
        'matching service start after HMI+ boot registration. Parked vehicle validation is pending.'
    ).encode()
    changes['CHANGELOG.md'] = (
        b'## HMI+ 1.3 SmartLink fixes\n\n'
        b'- Apply the upstream Simplenav empty-route and CarPlay altitude fixes on MU1940, MU1988 and MU1989.\n'
        b'- Keep CarPlay cluster activation compatible with the exact altitude-corrected executables.\n'
        b'- Include the optional Simplenav counter and the existing MU1988/MU1989 reconnect guard.\n\n'
        + archive.read('CHANGELOG.md'))
    return changes, removed


def build(base, dumps, upstream, out):
    pinned(base, BASE_SHA)
    patches = upstream_patches(upstream)
    out.mkdir(parents=True, exist_ok=True)
    destination = out / FILENAME
    with TemporaryDirectory(dir=out) as directory, ZipFile(base) as archive:
        changes, removed = update_archive(archive, dumps, patches)
        staged = Path(directory) / FILENAME
        retained = set(archive.namelist()) - removed
        with ZipFile(staged, 'w') as result:
            for item in archive.infolist():
                if item.filename in retained:
                    result.writestr(copy(item), changes.get(item.filename, archive.read(item)))
            for name in sorted(set(changes) - retained):
                item = ZipInfo(name)
                item.external_attr = 0o644 << 16
                result.writestr(item, changes[name], compress_type=ZIP_DEFLATED)
        with ZipFile(staged) as result:
            if (result.testzip() is not None or len(result.namelist()) != len(set(result.namelist())) or
                    set(result.namelist()) != retained | set(changes) or any(
                        result.read(name) != (changes[name] if name in changes else archive.read(name))
                        for name in result.namelist())):
                raise ValueError('SmartLink USB readback differs')
        digest = sha(staged.read_bytes())
        if destination.exists() and sha(destination.read_bytes()) != digest:
            raise ValueError('Existing build differs. Choose a new output directory.')
        staged.replace(destination)
        (out / (FILENAME + '.sha256')).write_bytes((digest + '  ' + FILENAME + '\n').encode('ascii'))
    print(destination)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', type=Path, default=BASE)
    for version in STOCK:
        parser.add_argument('--mu' + version, type=Path, required=True)
    parser.add_argument('--upstream', type=Path, required=True,
                        help='Pinned lg-moi3-fixes v1.3.0 src directory')
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    build(args.base, {version: getattr(args, 'mu' + version) for version in STOCK}, args.upstream, args.out)

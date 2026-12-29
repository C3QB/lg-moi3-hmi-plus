#!/usr/bin/env python3
"""Rebuild the five-firmware HMI+ USB from the published v1.3 base and stock dumps."""

import argparse
from io import BytesIO
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from prepare_firmware_update import build as add_firmware
from prepare_mu1899 import PROFILE as MU1899, RELEASE as RELEASE_1899
from prepare_mu1969 import PROFILE as MU1969, RELEASE as RELEASE_1969
from prepare_smartlink_update import FILENAME as SMARTLINK_ZIP, STOCK, build as add_smartlink, json_bytes, sha
from prepare_mu1940 import replace_once

TOOLS = Path(__file__).resolve().parents[2]
MANIFEST = Path(__file__).with_name('v1.31-release-manifest.json')
FIRMWARE = ('1899', '1940', '1969', '1988', '1989')
RUNTIME = 'HMI+/system/hmi/modules/tile-runtime.jar'
CONFIG = 'HMI+/system/hmi/modules.properties'
HMI_MANIFEST = 'HMI+/system/hmi/manifest.json'
PACKAGE = 'HMI+/package.json'
RECEIVER_FLAGS = (
    '--nav-translate', '--worker', '--reliable', '--live', '--map-only', '--external-config',
    '--startup-focus', '--session-recovery', '--session-end', '--session-liveness', '--quality-profile',
)


def build_receiver(dump, zig, out):
    relative = Path('lib64/libreceiver-lib.so')
    stock = dump / 'lge/app_rw' / relative
    if not stock.is_file():
        stock = dump / relative
    subprocess.run([sys.executable, str(TOOLS / 'moi3-aa-cluster/build.py'), '--zig', str(zig.resolve()),
                    '--library', str(stock.resolve()), '--out', str(out), *RECEIVER_FLAGS], check=True)
    return out / 'cluster-17.so'


def normalize_runtime_checksums(archive, manifest):
    reference = manifest['members']
    runtime = archive.read(RUNTIME)
    runtime_sha = sha(runtime)
    if runtime_sha == reference[RUNTIME]:
        return {}
    with ZipFile(BytesIO(runtime)) as jar:
        names = jar.namelist()
        if len(names) != len(set(names)) or jar.testzip() is not None:
            raise ValueError('Unexpected tile-runtime JAR inventory or CRC')
        contents = [[name, sha(jar.read(name))] for name in names]
    if sha(json_bytes(contents)) != manifest['tile_runtime_contents_sha256']:
        raise ValueError('Unexpected content inside the tile-runtime JAR')

    config = archive.read(CONFIG)
    config_sha = sha(config)
    metadata_bytes = archive.read(HMI_MANIFEST)
    metadata = json.loads(metadata_bytes)
    module = next(item for item in metadata['modules'] if item['id'] == 'tile-runtime')
    if (metadata_bytes != json_bytes(metadata) or module['sha256'] != runtime_sha
            or metadata['config_sha256'] != config_sha):
        raise ValueError('HMI metadata does not match the rebuilt runtime JAR')
    module['sha256'], metadata['config_sha256'] = reference[RUNTIME], reference[CONFIG]

    package_bytes = archive.read(PACKAGE)
    package = json.loads(package_bytes)
    if package_bytes != json_bytes(package):
        raise ValueError('Unexpected package metadata format')
    for member, actual in ((RUNTIME, runtime_sha), (CONFIG, config_sha), (HMI_MANIFEST, sha(metadata_bytes))):
        key = member[len('HMI+/'):]
        if package['files'][key] != actual:
            raise ValueError(f'Package checksum does not match rebuilt member: {member}')
        package['files'][key] = reference[member]
    return {
        CONFIG: replace_once(config.decode(), 'tile-runtime.sha256=' + runtime_sha,
                             'tile-runtime.sha256=' + reference[RUNTIME]).encode(),
        HMI_MANIFEST: json_bytes(metadata),
        PACKAGE: json_bytes(package),
    }


def verify_archive(path, manifest):
    members = manifest['members']
    with ZipFile(path) as archive:
        names = archive.namelist()
        if len(names) != len(members) or set(names) != set(members) or archive.testzip() is not None:
            raise ValueError(f'Unexpected USB ZIP inventory or CRC: {path}')
        normalized = normalize_runtime_checksums(archive, manifest)
        for name, digest in members.items():
            if name == RUNTIME and normalized:
                continue  # The JAR's individual contents and their actual checksums were verified above.
            data = normalized[name] if name in normalized else archive.read(name)
            if sha(data) != digest:
                raise ValueError(f'Unexpected USB ZIP member SHA-256: {name}')


def run(args):
    manifest = json.loads(MANIFEST.read_text(encoding='utf-8'))
    dumps = {version: getattr(args, 'mu' + version) for version in FIRMWARE}
    args.out.mkdir(parents=True, exist_ok=True)
    target = args.out / manifest['archive']
    if not target.exists():
        with TemporaryDirectory(prefix='hmi-build-', dir=args.out.resolve()) as directory:
            work = Path(directory)
            add_smartlink(args.base, {version: dumps[version] for version in STOCK}, args.upstream, work)
            smartlink = work / SMARTLINK_ZIP
            add_firmware(MU1969, RELEASE_1969, smartlink, sha(smartlink.read_bytes()),
                         dumps['1969'], dumps['1989'], args.upstream, work)
            mu1969 = work / 'HMIPlus-v1.3-MOI3-1940-1969-1988-1989.zip'
            receiver = build_receiver(dumps['1899'], args.zig, work / 'receiver')
            add_firmware(MU1899, RELEASE_1899, mu1969, sha(mu1969.read_bytes()),
                         dumps['1899'], receiver, args.upstream, work)
            candidate = work / target.name
            verify_archive(candidate, manifest)
            candidate.replace(target)
    verify_archive(target, manifest)
    digest = sha(target.read_bytes())
    target.with_name(target.name + '.sha256').write_bytes((digest + '  ' + target.name + '\n').encode('ascii'))
    print(f'Verified {len(manifest["members"])} ZIP members: {target}')
    print(f'SHA-256: {digest}')
    if digest != manifest['archive_sha256']:
        print('Compression differs from the verified reference. Payload contents and linked checksums match.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', required=True, type=Path, help='Published v1.3 Beta final-r3 USB ZIP')
    for version in FIRMWARE:
        parser.add_argument('--mu' + version, required=True, type=Path, help='Stock MU' + version + ' dump root')
    parser.add_argument('--upstream', required=True, type=Path, help='Pinned lg-moi3-fixes v1.3.0 src directory')
    parser.add_argument('--zig', required=True, type=Path, help='Path to Zig 0.16.0')
    parser.add_argument('--out', type=Path, default=Path('build/HMIPlus-v1.31'))
    run(parser.parse_args())

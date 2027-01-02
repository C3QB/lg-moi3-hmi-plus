#!/usr/bin/env python3
"""Add MU0841 (H40.272.254), MU0870 (H40.272.284), MU0888 and MU0889 (both H40.272.324) to an HMI+ USB package: compile the receiver
and the modules, then assemble the ZIP. Give --dump more than once for one package with several versions.

The base is the published v1.3 package or a v1.31 build. The dump is the unit's own stock firmware:
  vw/hmi/{runHMI.sh,jar,lib,Resources}  lib/systemd/system/vw-hmi.service
  lge/app_rw/smartlink/androidauto/androidauto  lge/app_rw/lib64/libreceiver-lib.so
"""
import argparse
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

from build_v1_31 import TOOLS, build_receiver
from prepare_firmware_update import build as add_firmware, sha
import prepare_mu0841
import prepare_mu0870
import prepare_mu0888
import prepare_mu0889

sys.path.insert(0, str(TOOLS / 'hmi-h40'))
from build_modules import build as build_modules  # noqa: E402

BASES = {'e5e7c03af375c0acf0acd0deee8b578b87c6b13709335bee0cdf65c5a1370c91': 'v1.3'}


def matches(profile, dump):
    """The Android Auto program has the software version in it. The HMI can be the same in two versions."""
    path = dump / prepare_mu0889.APP.lstrip('/')
    return path.is_file() and sha(path.read_bytes()) == profile.native_stock[prepare_mu0889.APP]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--base', required=True, type=Path, help='HMI+ USB package to extend')
    parser.add_argument('--base-sha256', help='Required for a base other than the published v1.3 package')
    parser.add_argument('--dump', required=True, type=Path, action='append', help='Stock MU0841, MU0870, MU0888 or MU0889 dump root')
    parser.add_argument('--zig', required=True, type=Path, help='Path to Zig 0.16.0')
    parser.add_argument('--out', type=Path, help='Default: build/HMIPlus- and the versions')
    args = parser.parse_args()
    digest = sha(args.base.read_bytes())
    if digest not in BASES and digest != args.base_sha256:
        parser.error(f'Unknown base package {digest}; confirm it with --base-sha256')
    dumps = [(profile, dump) for profile in (
        prepare_mu0841.PROFILE, prepare_mu0870.PROFILE, prepare_mu0888.PROFILE, prepare_mu0889.PROFILE)
             for dump in args.dump if matches(profile, dump)]
    if len(dumps) != len(args.dump) or len({profile.software for profile, _ in dumps}) != len(dumps):
        parser.error('Give one dump of each version: MU0841, MU0870, MU0888 or MU0889')
    args.out = args.out or Path('build/HMIPlus-' + '-'.join('MU' + profile.software for profile, _ in dumps))
    args.out.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix='hmi-build-', dir=args.out.resolve()) as directory:
        work = Path(directory)
        base = args.base
        for profile, dump in dumps:
            step = work / profile.software
            receiver = build_receiver(dump, args.zig, step / 'receiver')
            modules = build_modules(dump, step / 'hmi', args.base)
            out = args.out if dump == dumps[-1][1] else step / 'package'
            add_firmware(profile, prepare_mu0889.RELEASE, base, digest, dump, receiver, None, out, modules)
            base = next(out.glob('*.zip'))
            digest = sha(base.read_bytes())


if __name__ == '__main__':
    main()

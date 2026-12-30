#!/usr/bin/env python3
"""Add MU0889 (H40.272.324) to an HMI+ USB package: compile the receiver and the modules, then assemble the ZIP.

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
from prepare_mu0889 import PROFILE, RELEASE

sys.path.insert(0, str(TOOLS / 'hmi-h40'))
from build_modules import build as build_modules  # noqa: E402

BASES = {'e5e7c03af375c0acf0acd0deee8b578b87c6b13709335bee0cdf65c5a1370c91': 'v1.3'}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--base', required=True, type=Path, help='HMI+ USB package to extend')
    parser.add_argument('--base-sha256', help='Required for a base other than the published v1.3 package')
    parser.add_argument('--dump', required=True, type=Path, help='Stock MU0889 dump root')
    parser.add_argument('--zig', required=True, type=Path, help='Path to Zig 0.16.0')
    parser.add_argument('--out', type=Path, default=Path('build/HMIPlus-MU0889'))
    args = parser.parse_args()
    digest = sha(args.base.read_bytes())
    if digest not in BASES and digest != args.base_sha256:
        parser.error(f'Unknown base package {digest}; confirm it with --base-sha256')
    args.out.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix='hmi-build-', dir=args.out.resolve()) as directory:
        work = Path(directory)
        receiver = build_receiver(args.dump, args.zig, work / 'receiver')
        modules = build_modules(args.dump, work / 'hmi')
        add_firmware(PROFILE, RELEASE, args.base, digest, args.dump, receiver, None, args.out, modules)


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Create a separate GAL4.3 request experiment from an independent GAL1.7 build.

Exact stock-build instruction checks; no deployment. Keep message ID0001 intact:
the stock routine reuses w0 for both that ID and the major version, so changing
its initial MOV would corrupt the message ID as well as change the version.
"""
import argparse,hashlib,json,struct
from pathlib import Path


def mov(reg, value):
    return 0x52800000 | (value << 5) | reg


def patch(data, version_site=0xeb9b4):
    data = bytearray(data)
    instructions = {
        version_site: (mov(2, 7), mov(2, 3)),
        version_site + 4: (0x3900027f, 0xb900027f),  # Clear bytes 0–3 before writing ID and major.
        version_site + 12: (0x39000a7f, mov(3, 4)),
        version_site + 16: (0x39000e60, 0x39000e63),  # Write the major byte from w3.
        version_site + 44: (mov(2, 7), mov(2, 3)),
        version_site + 48: (mov(1, 1), mov(1, 4)),
    }
    for offset, (expected, replacement) in instructions.items():
        actual = struct.unpack_from('<I', data, offset)[0]
        if actual != expected:
            raise ValueError(f'Unexpected instruction at {offset:#x}: {actual:#x} != {expected:#x}')
        struct.pack_into('<I', data, offset, replacement)
    return bytes(data), instructions


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    if args.output.exists():
        parser.error('Output already exists; choose a distinct experiment path')
    try:
        data, instructions = patch(args.source.read_bytes())
    except ValueError as error:
        parser.error(str(error))
    args.output.write_bytes(data)
    print(json.dumps({'source': str(args.source), 'output': str(args.output),
                      'sha256': hashlib.sha256(data).hexdigest(),
                      'patches': {hex(key): [hex(value) for value in words]
                                  for key, words in instructions.items()}}, indent=2))

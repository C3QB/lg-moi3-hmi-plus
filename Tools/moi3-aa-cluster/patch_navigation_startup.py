#!/usr/bin/env python3
"""Repair Simplenav initialization on the exact MOI3 executable's warm start.

Only the existing-marker startup call is redirected. The cold-start path and
readiness marker remain intact. Output is a separate file; never patch in place.
"""
import argparse
import hashlib
import json
import struct
from pathlib import Path
from typing import NamedTuple

STOCK_SHA = 'c39c81dc48c70d064e1597c09a4646e12847863716fc37e4dbfc0bbc034a8bec'
STOCK_0870_SHA = 'c017939a43c909fe1ce82ee31848d9b8357c19470e3d4128f1f308e731cb0cde'
STOCK_0888_SHA = '358d754cb60e19dd6634bcd9937957a577d3ec4f171c942b21135d83d08af499'  # MU0889 with another version number
STOCK_0889_SHA = 'b7c3bdcda725e8ef65243a1b3b13386df49ca1b4f7f66e6f90b2238d8bd910cb'
STOCK_1899_SHA = '53454c323792673806bdf08380e39b8adffea30100ce79ae4794556b087a2d7c'
STOCK_1940_SHA = 'aba35a6c55ebb901af4d84993a2ae9bec722fe706ff28ea883dddc156749b78a'
STOCK_1969_SHA = 'f0a14537d90f9393e6d9dd02968bdaaf94bace86e4031e22d6a5bfdc4e8b60a0'
EXECUTABLE_SEGMENT_ENDS = {
    STOCK_SHA: 0x12230E,
    STOCK_0870_SHA: 0x121F9E,
    STOCK_0888_SHA: 0x122019,
    STOCK_0889_SHA: 0x122019,
    STOCK_1899_SHA: 0x121FA8,
    STOCK_1940_SHA: 0x12206A,
    STOCK_1969_SHA: 0x122246,
}
SITE = 0x54084
CAVE = 0x122310
SINGLETON = 0x137E28
ALIVE = 0x89DD8
NEW = 0x52B60
CTOR = 0x89258
INIT = 0x89340


class StartupLayout(NamedTuple):
    site: int
    singleton: int
    alive: int
    allocator: int
    constructor: int
    init: int


DEFAULT_LAYOUT = StartupLayout(SITE, SINGLETON, ALIVE, NEW, CTOR, INIT)
STARTUP_LAYOUTS = {
    STOCK_0870_SHA: StartupLayout(0x54004, 0x137E28, 0x89B98, 0x52AE0, 0x89018, 0x89100),
    STOCK_0888_SHA: StartupLayout(0x54004, 0x137C50, 0x85218, 0x52AE0, 0x84698, 0x84780),
    STOCK_0889_SHA: StartupLayout(0x54004, 0x137C50, 0x85218, 0x52AE0, 0x84698, 0x84780),
    STOCK_1899_SHA: StartupLayout(0x54094, 0x137BE0, 0x8E430, 0x52B70, 0x83AF0, 0x83BD8),
}


def branch(pc, target, link=True):
    delta = target - pc
    assert delta % 4 == 0 and -(1 << 27) <= delta < (1 << 27)
    return (0x94000000 if link else 0x14000000) | ((delta // 4) & 0x3FFFFFF)


def payload(layout=DEFAULT_LAYOUT):
    words = []

    def emit(word):
        words.append(word)

    def call(target):
        emit(branch(CAVE + len(words) * 4, target))

    emit(0xA9BE7BFD)  # stp x29,x30,[sp,#-32]!
    emit(0xA90153F3)  # stp x19,x20,[sp,#16]
    emit(0x910003FD)  # mov x29,sp
    call(layout.alive)  # preserve the replaced call and its original argument
    pc = CAVE + len(words) * 4
    pages = ((layout.singleton & ~4095) - (pc & ~4095)) // 4096
    emit(0x90000013 | ((pages & 3) << 29) | (((pages >> 2) & 0x7FFFF) << 5))
    emit(0x91000273 | ((layout.singleton & 4095) << 10))  # add x19,x19,#lo12
    emit(0xF9400260)  # ldr x0,[x19]
    skip = len(words)
    emit(0)           # cbnz x0,init
    emit(0xD2800000 | (0x10C8 << 5))  # mov x0,#sizeof(CSimplenav)
    call(layout.allocator)
    emit(0xAA0003F4)  # mov x20,x0
    call(layout.constructor)
    emit(0xF9000274)  # str x20,[x19]
    emit(0xAA1403E0)  # mov x0,x20
    words[skip] = 0xB5000000 | ((len(words) - skip) << 5)
    call(layout.init)
    emit(0xA94153F3)  # ldp x19,x20,[sp,#16]
    emit(0xA8C27BFD)  # ldp x29,x30,[sp],#32
    emit(0xD65F03C0)  # ret
    return struct.pack('<' + 'I' * len(words), *words)


def patch(data):
    digest = hashlib.sha256(data).hexdigest()
    stock_end = EXECUTABLE_SEGMENT_ENDS.get(digest)
    if stock_end is None:
        raise ValueError('Unsupported executable: exact stock SHA256 required')
    layout = STARTUP_LAYOUTS.get(digest, DEFAULT_LAYOUT)
    blob = payload(layout)
    if data[layout.site:layout.site+4] != struct.pack('<I', branch(layout.site, layout.alive)) or any(data[CAVE:0x122668]):
        raise ValueError('Unexpected startup call or executable segment padding')
    result = bytearray(data)
    phoff = struct.unpack_from('<Q', data, 32)[0]
    phsize, phcount = struct.unpack_from('<HH', data, 54)
    found = False
    for n in range(phcount):
        off = phoff + n * phsize
        kind, flags, fileoff, va, pa, filesz, memsz, align = struct.unpack_from('<II6Q', data, off)
        if kind == 1 and flags == 5 and fileoff == va == 0:
            if filesz != stock_end or memsz != stock_end:
                raise ValueError('Unexpected executable segment size')
            struct.pack_into('<QQ', result, off + 32, CAVE + len(blob), CAVE + len(blob))
            found = True
    if not found:
        raise ValueError('Missing executable segment')
    result[layout.site:layout.site+4] = struct.pack('<I', branch(layout.site, CAVE))
    result[CAVE:CAVE+len(blob)] = blob
    assert len(result) == len(data)
    return bytes(result)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stock', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    if args.stock.resolve() == args.output.resolve() or args.output.exists():
        parser.error('Output must be a new separate file')
    stock = args.stock.read_bytes()
    output = patch(stock)
    args.output.write_bytes(output)
    digest = hashlib.sha256(stock).hexdigest()
    layout = STARTUP_LAYOUTS.get(digest, DEFAULT_LAYOUT)
    print(json.dumps({'stock_sha256': digest, 'patched_sha256': hashlib.sha256(output).hexdigest(),
                      'site': hex(layout.site), 'payload_address': hex(CAVE), 'payload_bytes': len(payload(layout))}))


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Inject the aacluster payload into libreceiver-lib.so.

Mechanism (all offline, output is a standalone .so to bind-mount from tmpfs):

  1. append payload.bin in a new PT_LOAD segment, reusing the disposable
     PT_NOTE program header slot (there are no spare phdr entries);
  2. patch the payload's SEG_VADDR sentinel to the segment's chosen vaddr, so
     its position-independent base computation resolves correctly;
  3. repoint the library's DT_INIT at the payload entry (offset 0 of the blob);
     the payload chains back to the original DT_INIT, so nothing is lost;
  4. optionally apply the AAP 1.7 version bump in the same pass.

Why DT_INIT and not INIT_ARRAY: INIT_ARRAY is 4 fixed slots inside full RELRO
with BIND_NOW, so it cannot be grown in place. DT_INIT is a single pointer in
the dynamic section and runs before INIT_ARRAY - the clean lever.

The result keeps every original byte of code and data; only the PT_NOTE phdr,
one DT_INIT value (and optionally two AAP bytes) change, plus appended bytes
past the section headers that the loader maps but that nothing else references.

    python inject.py <stock libreceiver-lib.so> <payload.bin> <out.so> [--aap17]

Keep <out.so> in /tmp and bind-mount it; a power cycle then restores stock by
itself (androidauto.service is FailureAction=reboot-immediate).
"""
import hashlib
import struct
import sys

from receiver_abi import MU1899_AAP_SITES, REFERENCE_MD5 as STOCK_MD5, stock_abi

# payload.c sentinel (little-endian in the file)
SEG_SENTINEL = 0xA11CEB10B10B10A1

# AAP 1.7 bump, identical to Scripts/patch_aap_version_minor.py
AAP_SITES = {0xEB9B4: (0x528000A2, 0x528000E2), 0xEB9E0: (0x528000A2, 0x528000E2)}

# MessageRouter::sendUnexpectedMessage @0x104d60: replace the first instruction
# with RET so advertising an unserviced cluster channel does not reset the AA
# session. Patched statically in the file because the text segment is a
# read-only file-backed mapping that runtime mprotect cannot make writable.
SUPPRESS_OFF = 0x104D60
AARCH64_RET = 0xD65F03C0

PT_LOAD, PT_NOTE = 1, 4
PT_GNU_STACK = 0x6474E551
PF_R, PF_W, PF_X = 4, 2, 1
DT_NULL, DT_INIT = 0, 12
SEG_ALIGN = 0x1000

# payload.c .data.rw sentinel (RW_MARK) - locates the writable region's offset
# so it can be mapped in a second PT_LOAD with RW (not X).
RW_SENTINEL = 0xD474B10B10B1D474


def roundup(x, a):
    return (x + a - 1) & ~(a - 1)


class ELF:
    def __init__(self, raw):
        self.raw = bytearray(raw)
        assert raw[:4] == b"\x7fELF", "not an ELF"
        assert raw[4] == 2 and raw[5] == 1, "not ELF64 little-endian"
        (self.e_phoff,) = struct.unpack_from("<Q", raw, 0x20)
        self.e_phentsize, self.e_phnum = struct.unpack_from("<HH", raw, 0x36)
        (self.e_shoff,) = struct.unpack_from("<Q", raw, 0x28)

    def phdr(self, i):
        o = self.e_phoff + i * self.e_phentsize
        return list(struct.unpack_from("<IIQQQQQQ", self.raw, o)) + [o]

    def set_phdr(self, i, typ, flags, off, vaddr, paddr, filesz, memsz, align):
        o = self.e_phoff + i * self.e_phentsize
        struct.pack_into("<IIQQQQQQ", self.raw, o, typ, flags, off, vaddr,
                         paddr, filesz, memsz, align)

    def find_phdr(self, typ):
        for i in range(self.e_phnum):
            if self.phdr(i)[0] == typ:
                return i
        return -1

    def max_vaddr_end(self):
        hi = 0
        for i in range(self.e_phnum):
            t, fl, off, va, pa, fs, ms, al, _ = self.phdr(i)
            if t == PT_LOAD:
                hi = max(hi, va + ms)
        return hi

    def dyn_span(self):
        i = self.find_phdr(2)  # PT_DYNAMIC
        assert i >= 0, "no PT_DYNAMIC"
        _, _, off, _, _, fs, _, _, _ = self.phdr(i)
        return off, fs

    def set_dynamic(self, tag, value):
        off, fs = self.dyn_span()
        n = fs // 16
        for k in range(n):
            t, v = struct.unpack_from("<qQ", self.raw, off + k * 16)
            if t == tag:
                struct.pack_into("<Q", self.raw, off + k * 16 + 8, value)
                return v
            if t == DT_NULL:
                break
        raise SystemExit("DT tag %d not found" % tag)


def main():
    if len(sys.argv) < 4:
        sys.exit(__doc__)
    src, blobf, dst = sys.argv[1], sys.argv[2], sys.argv[3]
    do_aap = "--aap17" in sys.argv[4:]

    raw = open(src, "rb").read()
    md5 = hashlib.md5(raw).hexdigest()
    abi = stock_abi(raw)
    if abi is None:
        print("warning: md5 %s != known stock %s; RVAs may not apply"
              % (md5, STOCK_MD5))
    blob = bytearray(open(blobf, "rb").read())

    # The sentinel must occur exactly once.
    sentinel = struct.pack("<Q", SEG_SENTINEL)
    hits = [i for i in range(len(blob) - 7) if blob[i:i + 8] == sentinel]
    if len(hits) != 1:
        sys.exit("sentinel found %d times, expected 1" % len(hits))
    sent_off = hits[0]

    # The writable region marker must also occur exactly once; its offset is
    # the page-aligned start of .data.rw (payload.ld ALIGNs it).
    rw_sentinel = struct.pack("<Q", RW_SENTINEL)
    rw_hits = [i for i in range(len(blob) - 7) if blob[i:i + 8] == rw_sentinel]
    if len(rw_hits) != 1:
        sys.exit("RW_MARK found %d times, expected 1" % len(rw_hits))
    # The marker sits somewhere inside .data.rw (the linker may order the
    # section's symbols), so the page-aligned region start is the marker offset
    # rounded DOWN - payload.ld ALIGNs .data.rw to a page, and the section is
    # far smaller than a page, so this equals __rw_start.
    rw_off = rw_hits[0] & ~(SEG_ALIGN - 1)

    elf = ELF(raw)

    note_i = elf.find_phdr(PT_NOTE)
    if note_i < 0:
        sys.exit("no PT_NOTE phdr to repurpose; need another free slot")
    stack_i = elf.find_phdr(PT_GNU_STACK)
    if stack_i < 0:
        sys.exit("no PT_GNU_STACK phdr to repurpose for the RW segment")

    # Place the blob past EOF, page-aligned in file and vaddr so that
    # (vaddr - off) % align == 0 holds for the loader.
    blob_off = roundup(len(elf.raw), SEG_ALIGN)
    blob_va = roundup(elf.max_vaddr_end() + SEG_ALIGN, SEG_ALIGN)
    assert (blob_va - blob_off) % SEG_ALIGN == 0

    # Patch the sentinel to the real segment vaddr before appending.
    struct.pack_into("<Q", blob, sent_off, blob_va)

    # Pad file to blob_off, then append the blob.
    if len(elf.raw) < blob_off:
        elf.raw.extend(b"\x00" * (blob_off - len(elf.raw)))
    elf.raw.extend(blob)

    # PT_NOTE -> PT_LOAD mapping the blob's text+rodata (up to the page-aligned
    # .data.rw start), read + execute.
    elf.set_phdr(note_i, PT_LOAD, PF_R | PF_X, blob_off, blob_va, blob_va,
                 rw_off, rw_off, SEG_ALIGN)
    # PT_GNU_STACK -> second PT_LOAD mapping .data.rw onward, read + write. The
    # two blob segments are contiguous in file and vaddr, so PC-relative access
    # from the code to the writable globals needs no relocation. Dropping
    # GNU_STACK leaves the stack at the arch default (non-executable on arm64).
    rw_filesz = len(blob) - rw_off
    elf.set_phdr(stack_i, PT_LOAD, PF_R | PF_W, blob_off + rw_off,
                 blob_va + rw_off, blob_va + rw_off,
                 rw_filesz, rw_filesz, SEG_ALIGN)
    print("RW segment: off 0x%x va 0x%x size %d (from PT_GNU_STACK)"
          % (blob_off + rw_off, blob_va + rw_off, rw_filesz))

    # DT_INIT -> blob entry (aacl_init at blob offset 0).
    old_init = elf.set_dynamic(DT_INIT, blob_va)
    print("DT_INIT 0x%x -> 0x%x (blob @ off 0x%x va 0x%x, %d bytes)"
          % (old_init, blob_va, blob_off, blob_va, len(blob)))
    if old_init != 0xD7380:
        print("warning: original DT_INIT was 0x%x, payload expects 0xd7380"
              % old_init)

    if do_aap:
        sites = AAP_SITES if abi != '1899' else dict.fromkeys(MU1899_AAP_SITES, (0x528000A2, 0x528000E2))
        for off, (want, new) in sorted(sites.items()):
            cur = struct.unpack_from("<I", elf.raw, off)[0]
            if cur != want:
                sys.exit("AAP site 0x%x: expected 0x%08x found 0x%08x"
                         % (off, want, cur))
            struct.pack_into("<I", elf.raw, off, new)
        print("AAP: announced version bumped to 1.7")

    # The suppress offset is stock-specific; only patch the real library (this
    # also lets the mock regression harness, which injects into a tiny mock.so,
    # run inject.py without --no-suppress).
    if "--no-suppress" not in sys.argv[4:]:
        if md5 != STOCK_MD5:
            print("suppress: skipped (not stock md5)")
        elif len(elf.raw) < SUPPRESS_OFF + 4:
            print("suppress: skipped (file too short)")
        else:
            cur = struct.unpack_from("<I", elf.raw, SUPPRESS_OFF)[0]
            struct.pack_into("<I", elf.raw, SUPPRESS_OFF, AARCH64_RET)
            print("suppress: sendUnexpectedMessage@0x%x %08x -> RET"
                  % (SUPPRESS_OFF, cur))

    open(dst, "wb").write(elf.raw)
    print("wrote %s  md5 %s  (%d bytes)"
          % (dst, hashlib.md5(elf.raw).hexdigest(), len(elf.raw)))


if __name__ == "__main__":
    main()

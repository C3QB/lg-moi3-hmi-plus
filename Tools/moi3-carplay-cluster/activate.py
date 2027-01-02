#!/usr/bin/env python
"""Load the cluster receiver into the running CarPlay service with dlopen.

Validate the firmware and the three display relocation slots before routing
calls to the receiver. Verify each write and roll back partial updates.
The display profile gates secondary display negotiation between sessions.
"""
from __future__ import print_function

import ctypes
import hashlib
import os
import signal
import struct
import subprocess
import sys
import tempfile
import time

APP = '/lge/app_rw'
PACKAGE = os.path.join(os.path.dirname(os.path.realpath(__file__)), 'carplay-receiver.so')
RECEIVER = '/run/hmiplus-carplay-receiver.so'
OVERRIDE = '/run/systemd/system/carplay.service.d/80-hmiplus-carplay.conf'
STOCK = (
    ('smartlink/carplay/carplay.sh',
     'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
     'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
     'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
     'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325'),
    ('smartlink/carplay/carplay',
     '796a7f7e4461010c2ff347838686af11c78132d24707d92515d321e1c9e5e37c',
     'a72282b3c7bd9330b9496871aacb51667ecb1d4a2cf086fc46fb838cefdb4b72',
     '415911e408de71d388e7fac65d7cb409cff991de574c2bbf8d9be89aaa2e4181',
     'ee8113e636e4465aabb482606ae2470d6746de6e73c1ca3e65d065a8e3cdfc0d'),
    ('lib64/libAirPlay.so',
     '809588fd64dfba8007e67e0f4cc03cc4b47e8872f98579aa198faacc6bfa9b7c',
     '8e9486624d2e9ec5673dc737969a6aa46eef4b5a6900b061100a05e6330eec70',
     '5904c942de1164f82d679b2353a3cd0f2e2e12d5fd408287a25a17233ac4dadc',
     '838030ca6de4b7a857a31aaa01cd192080e90ebf67445168b3bf750fdaa3e025'),
    ('lib64/libCarPlayAppFramework.so',
     'f657a16d0f42c0f80f3bb184a46746542181c22485f31f1de29bd8f32bb7494a',
     '6a49d8a45d40e110e40a826e77d719d944f18adb74042470db9edea30b66b606',
     '003a838881fce2c8fe29a4c0bf08f28131b61c4889fd744512c6a3db9367e87d',
     '01da7128e3fe5d8aed673edc4a4134479ef904335277db5ff8454c26ade31c72'),
)


def display_bindings(version):
    # Same jump slots; only two libAirPlay targets moved on MU1989. MU0889 has them at the same place.
    shift = 0x58 if version in ('0889', '1989') else 0
    return (
        ('AirPlayInfoArrayAddScreenDisplay', 3, 0x49cd0, 0x1f670 + shift),
        ('AirPlayReceiverSessionSetup', 2, 0x3e440, 0x1a418 + shift),
        ('AirPlayCopyServerInfo', 2, 0x3ec40, 0xe20c),
    )


ALTITUDE_PATCHED = {
    '1940': 'ab4dd4190f548005b2382ca47eab6a9d9bd345b0fcf31b86bed96c1adc70db8d',
    '1969': '82f6b0b8ca45ae8a0ddc8ee7c9301775cec28e347075cea11c926e8638824839',
    '1988': '46ebdf23d913c43fce91ae8599963b1c3eb709be391a4c47d857862b20252bf3',
    '1989': '9ea68324bebb7fd4e98b95e9a94fb6aa07b1539c0cabcee0ca7ab48c41cff7ab',
}



STOCK_1899 = (
    'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
    '69f47ffc6a0ba1952530138791282e5bdbeacf2bfb56176dc71a14cfee9588a6',
    '936a8342a2de50be35e9281d8c446fbbf40c7ea40780eeb200d464adb670897f',
    '9335344f494d60c89e338d7283b70dcc256fe0cbc7cfdee163be13ca18624f40',
)


STOCK_0841 = (
    'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
    '6d32486f5ec302c55ccf73b9884e20b1cf6d2773174abfe56245b2d3c7f4ce16',
    '1b4f62895abde292074748e621ee8e83c9deeda3e602d59543fa5edd1dce13cb',
    '457818dec93c499838c9db4b41630891e3b2f0a8a75d91a872d2260a39778e87',
)


STOCK_0870 = (
    'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
    'ff28e5f2d8f9092e5a753a6951ae85271e41b0b0238e190ab95bf41840068bf6',
    '77ae0fa1ca4d800d23182df34a9c25dbc39d6878e7f83efd73961a18754e9c5b',
    '4f371ddee3552ec805179dbeb30a0ca3defb09517fcdc3fe5ff643ff1ecd350d',
)


STOCK_0888 = (
    'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
    'f920efa68b658ff4fb74cc492445b633669f690c12e49cca18c4242dd0f8b3fb',
    '1361ed015b50110cd831e504c3899c5bf505b7e50239689ad02c90a48493cdf5',
    'd24eb1fb3b402ab8f62e5797b14258449905524e13cf872f894d1af7548041b6',
)


STOCK_0889 = (
    'aca72269589a14c38ceef28bd8d1a316964b7baf3490365ea2b85ea2528c7325',
    '75cc0172da694fcfd54efa3915e55ed96c9b72817055c471c78d84d942fd5bec',
    'e25a85e3eb2510056b8117b9ca95ebe053ed7f8584a3625ef37b8d16246fb380',
    'a661ad3346253d13de02c5f93ee77a7e427fc210247a6eb3c10e121b377f9d21',
)


def firmware(root):
    hashes = []
    for entry in STOCK:
        h = hashlib.sha256()
        with open(os.path.join(root, entry[0]), 'rb') as f:
            for chunk in iter(lambda: f.read(131072), b''):
                h.update(chunk)
        hashes.append(h.hexdigest())
    if tuple(hashes) == STOCK_1899:
        return '1899'
    if tuple(hashes) == STOCK_0841:
        return '0841'
    if tuple(hashes) == STOCK_0870:
        return '0870'
    if tuple(hashes) == STOCK_0888:
        return '0888'
    if tuple(hashes) == STOCK_0889:
        return '0889'
    for column, version in enumerate(('1940', '1969', '1988', '1989'), 1):
        stock = [entry[column] for entry in STOCK]
        if hashes == stock:
            return version
        stock[1] = ALTITUDE_PATCHED[version]
        if hashes == stock:
            return version
    raise ValueError('unsupported CarPlay firmware')



def elf_dynsym(path):
    f = open(path, "rb").read()
    e_shoff     = struct.unpack_from("<Q", f, 0x28)[0]
    e_shentsize = struct.unpack_from("<H", f, 0x3a)[0]
    e_shnum     = struct.unpack_from("<H", f, 0x3c)[0]
    e_shstrndx  = struct.unpack_from("<H", f, 0x3e)[0]
    sh = [struct.unpack_from("<IIQQQQIIQQ", f, e_shoff + i * e_shentsize)
          for i in range(e_shnum)]
    def sname(i):
        o = sh[e_shstrndx][4] + sh[i][0]
        return f[o:f.index(b"\0", o)].decode("latin1")
    syms = {}
    for i, s in enumerate(sh):
        if sname(i) != ".dynsym":
            continue
        symoff, symsize, link = s[4], s[5], s[6]
        stroff = sh[link][4]
        for k in range(symsize // 24):
            o = symoff + k * 24
            nameoff, info, other, shndx, val, size = struct.unpack_from("<IBBHQQ", f, o)
            if nameoff:
                n = f[stroff + nameoff:f.index(b"\0", stroff + nameoff)].decode("latin1")
                syms[n] = val
    return syms


def protect_service():
    # systemd applies this to a running service at daemon-reload. Keep it
    # for this boot: the library outlives the cluster supervisor. Neither
    # BindsTo helper is modified and the factory service is never restarted.
    unit = 'carplay.service'
    query = ['systemctl', 'show', '-p', 'FailureAction', unit]
    if subprocess.check_output(query).strip() == b'FailureAction=none':
        return
    directory = os.path.dirname(OVERRIDE)
    if not os.path.isdir(directory):
        os.mkdir(directory, 0o755)
    with open(OVERRIDE + '.tmp', 'w') as f:
        f.write('[Service]\nFailureAction=none\n')
    os.rename(OVERRIDE + '.tmp', OVERRIDE)
    subprocess.check_call(['systemctl', 'daemon-reload'])
    if subprocess.check_output(query).strip() != b'FailureAction=none':
        raise RuntimeError('carplay.service reboot policy still active')


def base(pid, path):
    st = os.stat(path)
    with open('/proc/%d/maps' % pid) as f:
        for line in f:
            row = line.split()
            if len(row) == 6 and int(row[2], 16) == 0 and int(row[4]) == st.st_ino:
                major, minor = (int(n, 16) for n in row[3].split(':'))
                if os.makedev(major, minor) == st.st_dev:
                    return int(row[0].split('-')[0], 16)
    return None


libc = ctypes.CDLL('libc.so.6', use_errno=True)
libc.ptrace.restype = ctypes.c_long
libc.ptrace.argtypes = [ctypes.c_ulong, ctypes.c_ulong, ctypes.c_void_p, ctypes.c_void_p]
ATTACH, DETACH, CONT = 16, 17, 7
GETREGSET, SETREGSET = 0x4204, 0x4205


def trace(pid, op, addr=0, data=0):
    if libc.ptrace(op, pid, addr, data) == -1:
        raise OSError(os.strerror(ctypes.get_errno()))


def registers(pid, bank, size, data=None):
    buf = ctypes.create_string_buffer(size)
    if data is not None:
        buf.raw = data
    vec = (ctypes.c_ulong * 2)(ctypes.addressof(buf), size)
    trace(pid, GETREGSET if data is None else SETREGSET, bank, ctypes.addressof(vec))
    if vec[1] != size:
        raise RuntimeError('unexpected register layout')
    return buf.raw


def stopped(pid):
    until = time.time() + 3
    while time.time() < until:
        child, status = os.waitpid(pid, os.WNOHANG | 0x40000000)
        if child:
            if os.WIFSTOPPED(status):
                return os.WSTOPSIG(status)
            raise RuntimeError('carplay exited')
        time.sleep(.005)
    raise RuntimeError('carplay did not stop')


def read_at(mem, offset, size):
    mem.seek(offset)
    data = mem.read(size)
    if len(data) != size:
        raise IOError('short process read')
    return data


def write_at(mem, offset, data):
    mem.seek(offset)
    mem.write(data)
    if read_at(mem, offset, len(data)) != data:
        raise IOError('process write verification failed')


def load_receiver(pid, mem):
    # Only the service main thread is stopped: other threads can release the
    # loader lock. Use the unit's libdl, not the loader's own ASLR addresses.
    dl = '/lib64/libdl.so.2'
    address = base(pid, dl) + elf_dynsym(dl)['dlopen']
    saved = registers(pid, 1, 272)
    fp = registers(pid, 2, 528)
    regs = list(struct.unpack('<34Q', saved))
    with open('/proc/%d/maps' % pid) as maps:
        low = next(int(line.split('-')[0], 16) for line in maps if line.rstrip().endswith('[stack]'))
    path = RECEIVER.encode('ascii') + b'\0'
    scratch = low + 512
    if scratch + len(path) > regs[31] - 32768:
        raise RuntimeError('insufficient main stack')
    original = read_at(mem, scratch, len(path))
    try:
        write_at(mem, scratch, path)
        # dlopen(path, RTLD_NOW | RTLD_LOCAL), stop at the null return PC.
        regs[0], regs[1], regs[30], regs[32] = scratch, 2, 0, address
        registers(pid, 1, 272, struct.pack('<34Q', *regs))
        trace(pid, CONT)
        try:
            sig = stopped(pid)
        except RuntimeError:
            os.kill(pid, signal.SIGSTOP)
            stopped(pid)
            raise
        result = struct.unpack('<34Q', registers(pid, 1, 272))
        if sig != signal.SIGSEGV or result[32] or not result[0]:
            raise RuntimeError('receiver load failed')
    finally:
        try:
            registers(pid, 1, 272, saved)
            registers(pid, 2, 528, fp)
        finally:
            write_at(mem, scratch, original)


def switch(mem, slots):
    for addr, old, new in slots:
        if read_at(mem, addr, 8) != old:
            raise ValueError('foreign display handler')
    changed = []
    try:
        for addr, old, new in slots:
            changed.append((addr, old))
            write_at(mem, addr, new)
    except Exception:
        for addr, old in reversed(changed):
            write_at(mem, addr, old)
        raise


def stage_receiver():
    # The factory process cannot traverse a private release. Keep a stable
    # inode across worker restarts and never truncate a mapped library.
    with open(PACKAGE, 'rb') as src:
        image = src.read()
    if os.path.exists(RECEIVER):
        with open(RECEIVER, 'rb') as current:
            if current.read() == image:
                return
    with tempfile.NamedTemporaryFile(dir=os.path.dirname(RECEIVER), delete=False) as tmp:
        try:
            tmp.write(image)
            tmp.flush()
            os.fchmod(tmp.fileno(), 0o755)
            subprocess.check_call(['chsmack', '-a', 'common::lib', tmp.name])
            os.rename(tmp.name, RECEIVER)
        except (IOError, OSError, subprocess.CalledProcessError):
            os.unlink(tmp.name)
            raise


def activate():
    output = subprocess.check_output(['systemctl', 'show', '-p', 'MainPID', 'carplay.service'])
    key, _, raw = output.strip().partition(b'=')
    if key != b'MainPID' or not raw.isdigit() or int(raw) <= 1:
        raise RuntimeError('waiting for carplay.service')
    pid = int(raw)
    if not os.path.samefile('/proc/%d/exe' % pid, os.path.join(APP, STOCK[1][0])):
        raise ValueError('factory CarPlay process unavailable')
    bindings = display_bindings(firmware(APP))
    libs = {i: base(pid, os.path.join(APP, STOCK[i][0])) for i in (2, 3)}
    stage_receiver()
    symbols = elf_dynsym(RECEIVER)
    if not all(libs.values()) or not all(symbols.get(item[0]) for item in bindings):
        raise ValueError('missing display interfaces')
    # Never gate on a partially installed receiver. Leave all slots original
    # if another in-memory implementation or an unresolved PLT is present.
    word = lambda x: struct.pack('<Q', x)
    with open('/proc/%d/mem' % pid, 'r+b', 0) as mem:
        resident = base(pid, RECEIVER)
        if not resident:
            for _, index, off, real in bindings:
                if read_at(mem, libs[index] + off, 8) != word(libs[2] + real):
                    raise ValueError('non-stock display binding')
            protect_service()
            trace(pid, ATTACH)
            try:
                if stopped(pid) != signal.SIGSTOP:
                    raise RuntimeError('unexpected stop')
                load_receiver(pid, mem)
            finally:
                trace(pid, DETACH)
        start = base(pid, RECEIVER)
        if not start:
            raise RuntimeError('receiver not mapped')
        if resident:
            protect_service()
        slots = [(libs[i] + off, word(libs[2] + real), word(start + symbols[name]))
                 for name, i, off, real in bindings]
        if not all(read_at(mem, addr, 8) == new for addr, _, new in slots):
            switch(mem, slots)
    return pid


if __name__ == '__main__':
    try:
        if sys.argv[1:] == ['--check']:
            print('CarPlay firmware MU' + firmware(APP))
        elif not sys.argv[1:]:
            signal.signal(signal.SIGTERM, signal.SIG_IGN)
            print(activate())
        else:
            sys.exit(2)
    except (IOError, OSError, RuntimeError, ValueError, subprocess.CalledProcessError) as error:
        sys.exit('CarPlay: %s' % error)

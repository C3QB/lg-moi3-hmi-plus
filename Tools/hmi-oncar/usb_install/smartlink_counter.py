"""Provision the optional upstream Simplenav timestamp counter."""
from __future__ import print_function

import errno
import os
import stat
import subprocess
import sys

COUNTER = '/data/simplenav-fix.count'
OWNER = (933, 44)
LABEL = 'simplenav::app'


def verify(path):
    info = os.lstat(path)
    if (not stat.S_ISREG(info.st_mode) or info.st_nlink != 1 or
            (info.st_uid, info.st_gid) != OWNER or stat.S_IMODE(info.st_mode) != 0o644):
        raise ValueError('Unexpected counter metadata')
    label = subprocess.check_output(['chsmack', path])
    if 'access="%s"' % LABEL not in label.decode('ascii'):
        raise ValueError('Unexpected counter access label')


def provision():
    try:
        fd = os.open(COUNTER, os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW | os.O_WRONLY, 0o600)
    except OSError as error:
        if error.errno != errno.EEXIST:
            raise
        verify(COUNTER)
        return
    identity = os.fstat(fd)
    try:
        subprocess.check_call(['chsmack', '-a', LABEL, COUNTER])
        os.fchown(fd, *OWNER)
        os.fchmod(fd, 0o644)
        os.fsync(fd)
        verify(COUNTER)
    except (IOError, OSError, ValueError, subprocess.CalledProcessError):
        current = os.lstat(COUNTER)
        if (current.st_dev, current.st_ino) == (identity.st_dev, identity.st_ino):
            os.unlink(COUNTER)
        raise
    finally:
        os.close(fd)


if __name__ == '__main__':
    try:
        provision()
    except (IOError, OSError, ValueError, subprocess.CalledProcessError) as error:
        print('Simplenav counter: %s' % error, file=sys.stderr)
        sys.exit(1)

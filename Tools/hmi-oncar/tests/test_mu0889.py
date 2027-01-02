"""Install a package with MU0841, MU0870, MU0888 or MU0889 with the real engine on a copy of the stock files, boot it, change it and remove it.

MOI3_DUMP_0889 is the stock dump of that firmware and HMIPLUS_0889 the ZIP from build_mu0889.py. Needs a JDK for the module
validation that the engine runs on the unit. SMACK, systemd and mounts are stand-ins.
"""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile

USB_INSTALL = Path(__file__).resolve().parents[1] / 'usb_install'
sys.path.insert(0, str(USB_INSTALL))
import engine  # noqa: E402
from mu0889_native import NO_REPAIR, WARM_START  # noqa: E402
from patch_navigation_startup import patch as patch_startup  # noqa: E402

DUMP = Path(os.environ.get('MOI3_DUMP_0889', '/dump0889'))
PACKAGE = Path(os.environ.get('HMIPLUS_0889', '/HMIPlus-0889.zip'))
FIRMWARE = next((path.name[len('MIBHMI-STD-'):-len('-bin.jar')] for path in (DUMP / 'vw/hmi/jar').glob('MIBHMI-STD-*-bin.jar')), '')
APP = 'lge/app_rw/smartlink/androidauto/androidauto'
REPAIR = FIRMWARE != 'H40.272.254'  # MU0841 keeps the factory program
LIBRARY = 'lge/app_rw/lib64/libreceiver-lib.so'
STOCK_FILES = ('vw/hmi/runHMI.sh', 'vw/hmi/Resources/skin2/viewhandler.jar', 'lib/systemd/system/vw-hmi.service', APP, LIBRARY)
HOOK = '#!/bin/sh\n# stand-in for the factory script\n/vw/hmi/runHMI.sh\n'


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


@unittest.skipUnless(DUMP.is_dir() and PACKAGE.is_file(), 'needs a stock dump and its package')
class InstallTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, str(self.root))
        for name in STOCK_FILES:
            target = self.root / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(DUMP / name, target)
        for folder in ('jar', 'lib'):
            (self.root / 'vw/hmi' / folder).mkdir(exist_ok=True)
            for path in (DUMP / 'vw/hmi' / folder).glob('*.jar'):
                os.link(path, self.root / 'vw/hmi' / folder / path.name) if path.stat().st_dev == self.root.stat().st_dev \
                    else shutil.copyfile(path, self.root / 'vw/hmi' / folder / path.name)
        (self.root / 'vw/hmiroot.sh').write_text(HOOK)
        for folder in ('proc/sys/kernel/random', 'etc/gem/esd', 'run', 'tmp/USB/PORT1/PART1', 'data/lge/audiomgnt',
                       'lge/app_ro/audiomgnt/audiotable'):
            (self.root / folder).mkdir(parents=True)
        (self.root / 'lge/app_ro/audiomgnt/audiotable/MIB3_Audiotable_MQB37w.xml').write_text('<audiotable/>')
        (self.root / 'proc/sys/kernel/random/boot_id').write_text('boot-1\n')
        self.mounts('ro')
        self.usb = self.root / 'tmp/USB/PORT1/PART1'
        with zipfile.ZipFile(PACKAGE) as archive:
            archive.extractall(self.usb)
        self.commands = []
        self.labels = {}
        self.device = self.unit()

    def unit(self):
        # The USB copy of the engine is what runs in the car.
        source = self.usb / 'HMI+/installer/engine.py'
        self.assertEqual(sha(source), hashlib.sha256((USB_INSTALL / 'engine.py').read_bytes().replace(b'\r\n', b'\n')).hexdigest())
        return engine.Device(str(self.root), self.run_command)

    def mounts(self, mode):
        (self.root / 'proc/mounts').write_text(f'/dev/mmcblk0p55 /vw ext4 {mode},noatime 0 0\n')

    def run_command(self, command, timeout=60):
        self.commands.append(command)
        if command[0] == 'chsmack':
            self.labels[os.path.relpath(command[-1], self.root)] = command[1:-1]
            return ''
        if command[0] == 'xmllint':
            raise engine.Stop('no schema on this unit')
        if command[:2] == ['sh', '-c'] and 'remount,rw' in command[2]:
            self.mounts('rw')
            return ''
        if command[:2] == ['sh', '-c'] and command[2].startswith('command -v'):
            return ''
        if command[0] in ('sync', 'systemctl'):
            return ''
        if command[0].endswith('validate.sh'):
            return self.validate(command[0])
        return subprocess.run(command, check=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, encoding='utf-8').stdout

    def validate(self, script):
        """Run the generated on-unit validation with this computer's JVM and without the flags only J9 knows."""
        text = Path(script).read_text()
        java = self.root / 'java.sh'
        java.write_text('#!/bin/bash\na=()\nfor x; do case "$x" in -Xverify:all|-Xshare:off|-Xbootclasspath/a:*|-Dmoi3*) '
                        'a+=("$x");; -X*|-D*|-verbose*) ;; *) a+=("$x");; esac; done\n'
                        'unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS\nexec java "${a[@]}"\n')
        java.chmod(0o755)
        text = re.sub(r'(?<![\w@.])/vw/hmi/', str(self.root / 'vw/hmi') + '/', text)
        text = re.sub(r'\$JVM (?=\$VMOPTIONS)', str(java) + ' ', text)
        text = re.sub(r'(?m)^BASE_DIR=.*$', 'BASE_DIR=' + str(self.root / 'vw'), text)
        runnable = self.root / 'validate-here.sh'
        runnable.write_text(text)
        result = subprocess.run(['sh', str(runnable)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, encoding='utf-8')
        self.report = result.stdout
        if result.returncode:
            raise engine.Stop('Command failed: validate\n' + result.stdout[-3000:])
        return result.stdout

    def install(self):
        return self.device.run('install', str(self.usb / 'HMI+'))

    def release(self):
        return self.root / 'vw/hmiplus/releases' / (self.root / 'vw/hmiplus/current').read_text().strip()

    def test_install_boot_and_uninstall(self):
        stock = {name: sha(self.root / name) for name in STOCK_FILES}
        result = self.install()
        self.assertEqual(result['message_id'], 'installed')
        self.assertIn(FIRMWARE + ' (supported)', result['message'])
        self.assertTrue(result['audio'].startswith('skipped:'), result['audio'])
        self.assertEqual(result['cluster'], 'enabled')
        release = self.release()
        self.assertEqual(sorted(path.name for path in (release / 'hmi/modules').iterdir()),
                         ['aa-area.jar', 'hmi-i18n.jar', 'hmi-settings.jar'])
        self.assertIn('ACCEPTED aa-area', self.report)
        self.assertIn('[ONCAR SELFTEST]', self.report)
        self.assertEqual((release / 'cluster/androidauto-nav-startup').read_bytes(),
                         patch_startup((DUMP / APP).read_bytes()) if REPAIR else NO_REPAIR)
        boot = (release / 'cluster/boot-runtime.sh').read_text()
        self.assertEqual(WARM_START in boot, REPAIR)
        for value in (stock[APP], stock[LIBRARY], sha(release / 'cluster/cluster-control.so')):
            self.assertIn(value, boot)
        self.assertNotIn('chown 939', boot)
        selector = (release / 'cluster/activate.py').read_text()
        self.assertIn("return '0889'", selector)
        self.assertIn("if version in ('0889', '1989') else 0", selector)
        subprocess.run(['sha256sum', '--quiet', '-c', 'SHA256SUMS'], cwd=release / 'cluster', check=True)
        launcher = (release / 'hmi/runHMI.modules.sh').read_text()
        self.assertIn('MIBHMI-STD-' + FIRMWARE + '-bin.jar', launcher)
        self.assertNotIn('H42.325.153', launcher)
        for script in list(release.rglob('*.sh')) + [self.root / 'vw/hmiroot.sh']:
            subprocess.run(['sh', '-n', str(script)], check=True)
        self.assertEqual({name: sha(self.root / name) for name in STOCK_FILES if name != 'vw/hmi/runHMI.sh'},
                         {name: value for name, value in stock.items() if name != 'vw/hmi/runHMI.sh'})
        self.device.boot_select()
        self.assertEqual((self.root / 'run/hmiplus/release').read_text().strip(), str(release))
        self.assertEqual(self.install()['message_id'], 'upToDate')
        (self.root / 'vw/moi3-hmi-trial/hmiplus.log').write_text('1 [HOME PAGE] test\n')
        self.assertEqual(self.device.run('diagnostics', str(self.usb / 'HMI+'))['message_id'], 'diagnostics')
        self.assertEqual(len(list((self.usb / 'HMI+/logs').glob('*/hmiplus.log'))), 1)
        self.assertEqual(self.device.run('uninstall')['message_id'], 'uninstallReboot')
        self.assertEqual({name: sha(self.root / name) for name in STOCK_FILES}, stock)
        self.assertEqual((self.root / 'vw/hmiroot.sh').read_text(), HOOK)
        (self.root / 'proc/sys/kernel/random/boot_id').write_text('boot-2\n')
        shutil.rmtree(self.root / 'run/hmiplus')
        self.assertEqual(self.device.run('uninstall')['message_id'], 'uninstalled')
        self.assertEqual(sorted(path.name for path in (self.root / 'vw').iterdir()), ['hmi', 'hmiroot.sh'])

    @unittest.skipUnless(REPAIR, 'this version has no repair')
    def test_only_a_later_start_gets_the_repaired_program(self):
        """Run the block of boot-runtime.sh with a marker, a mount and a label command of this test."""
        folder = self.root / 'start'
        folder.mkdir()
        marker, app, repaired = folder / 'marker', folder / 'app', folder / 'androidauto-nav-startup'
        script = ('set -eu\nhash(){ sha256sum "$1" | cut -d " " -f1; }\nlog(){ echo "$*"; }\n'
                  'chsmack(){ echo "label $2"; }\nmount(){ cat "$2" >"$3"; }\n'
                  'release=$1 base=$1/base app=$1/app stock_app=$2 patched_app=$3 mounted_lib=$4 mounted_app=0\nmkdir -p "$base"\n'
                  + WARM_START.replace('/tmp/checkReadyAA.conf', str(marker)) + 'echo "mounted=$mounted_app"\n')
        stock = sha(DUMP / APP)
        patched = hashlib.sha256(patch_startup((DUMP / APP).read_bytes())).hexdigest()

        def start(lib='0', expected=patched):
            return subprocess.run(['sh', '-c', script, 'sh', str(folder), stock, expected, lib], check=True,
                                  stdout=subprocess.PIPE, encoding='utf-8').stdout.split('\n')[:-1]
        shutil.copyfile(DUMP / APP, app)
        repaired.write_bytes(patch_startup((DUMP / APP).read_bytes()))
        self.assertEqual(start(), ['mounted=0'])
        self.assertEqual(sha(app), stock)
        marker.touch()
        self.assertEqual(start(expected='0' * 64), ['label *', 'NAVIGATION_REPAIR_SKIPPED factory program stays', 'mounted=0'])
        self.assertEqual(sha(app), stock)
        self.assertEqual(start(lib='1'), ['label *', 'NAVIGATION_REPAIRED', 'mounted=1'])
        self.assertEqual(sha(app), patched)
        self.assertEqual(start(), ['mounted=0'])

    def test_changed_stock_file_is_refused(self):
        with open(self.root / LIBRARY, 'ab') as stream:
            stream.write(b'x')
        with self.assertRaises(engine.Stop):
            self.install()
        self.assertEqual(sha(self.root / 'vw/hmi/runHMI.sh'), sha(DUMP / 'vw/hmi/runHMI.sh'))
        self.assertFalse((self.root / 'vw/hmiplus/current').exists())

    def test_other_screen_is_refused(self):
        skin = self.root / 'vw/hmi/Resources/skin2'
        with open(skin / 'viewhandler.jar', 'ab') as stream:
            stream.write(b'x')
        for name, message in (('SEAT_OI80_Skin_SPORT', 'another screen'), ('SEAT_OI92_Skin_SPORT', 'This unit differs')):
            (skin / 'info.txt').write_text('DisplaySize=0\nskin.modname=' + name + '\n')
            with self.assertRaisesRegex(engine.Stop, message):
                self.install()
        self.assertEqual(sorted(path.name for path in (self.root / 'vw').iterdir()), ['hmi', 'hmiroot.sh'])
        self.assertEqual((self.root / 'vw/hmiroot.sh').read_text(), HOOK)

    def test_damaged_module_is_refused(self):
        package = json.loads((self.usb / 'HMI+/package.json').read_text())
        name = package['hmi_variants'][FIRMWARE]['modules'] + 'modules/aa-area.jar'
        with open(self.usb / 'HMI+' / name, 'ab') as stream:
            stream.write(b'x')
        with self.assertRaises(engine.Stop):
            self.install()
        self.assertEqual((self.root / 'vw/hmiroot.sh').read_text(), HOOK)


if __name__ == '__main__':
    unittest.main()

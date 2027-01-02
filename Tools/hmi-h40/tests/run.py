#!/usr/bin/env python3
"""Check a built H40 module set: the module loader accepts it, the settings pages work in the factory screens, and the
home screen gets the right pictures and values.

Needs a stock MU0841, MU0870, MU0888 or MU0889 dump that also has vw/hmi/res/appdata.mcf and vw/hmi/Resources/skin*/view/skindata.mcf.
"""
import argparse
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parents[1]
sys.path.insert(0, str(TOOLS / 'hmi-oncar'))
from module_tools import validate_release  # noqa: E402

RUNS = (('1', 'en_GB'), ('2', 'en_GB'), ('3', 'en_GB'), ('1', 'nl_NL'), ('1', 'de_DE'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--dump', required=True, type=Path)
    parser.add_argument('--modules', required=True, type=Path, help='Output of build_modules.py')
    parser.add_argument('--draw', type=Path, help='Write a plain drawing of every page to this folder (needs font.ttf there)')
    parser.add_argument('--verbose', action='store_true')
    options = parser.parse_args()
    release = validate_release(options.modules)
    hmi = options.dump.resolve() / 'vw/hmi'
    main_jar = hmi / f'jar/MIBHMI-STD-{release["firmware"]}-bin.jar'
    factory = [main_jar, *sorted((hmi / 'lib').glob('*.jar'))]
    env = {name: value for name, value in os.environ.items() if name not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
    java = ['java', '-Xverify:all', '-Xshare:off', '-Dmain.jar=' + str(main_jar)]

    def path(*jars):
        return '-Xbootclasspath/a:' + os.pathsep.join(str(jar) for group in jars for jar in group)

    failed = 0
    with TemporaryDirectory() as directory:
        work = Path(directory)
        session, loader = work / 'session', [options.modules.resolve() / 'loader.jar']
        subprocess.run([*java, path(loader, factory), 'moi3.oncar.OnCarMain', '--discover',
                        str(options.modules.resolve() / 'modules'), str(session), str(main_jar)], check=True, env=env,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        report = (session / 'discovery-report.txt').read_text()
        accepted = [line.split()[1] for line in report.splitlines() if line.startswith('ACCEPTED ')]
        if sorted(accepted) != sorted(module['id'] for module in release['modules']):
            raise SystemExit('The module loader rejected the set:\n' + report)
        print('module loader accepts', ', '.join(accepted))
        modules = [Path(jar) for jar in (session / 'classpath').read_text().strip().split(':')]
        subprocess.run([*java, '-Dmoi3.oncar.modules=' + str(session / 'modules.properties'),
                        '-Dmoi3.oncar.modulesSha256=' + (session / 'config.sha256').read_text().strip(),
                        path(loader, modules, factory), 'moi3.oncar.OnCarMain', '--self-test'], check=True, env=env,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        print('module loader self-test passed')
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [*modules, *factory])), '-d', str(work),
                        str(HERE / 'SettingsPageTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        for skin, language in RUNS:
            result = subprocess.run(
                [*java, '-Dstdout.encoding=UTF-8', '-Djava.awt.headless=true',
                 '-Dcluster.ini=' + str(TOOLS / 'moi3-aa-cluster/cluster.ini'), '-Dsaved=' + str(work / 'saved.ini'),
                 '-Dmoi3.homepage.settings.file=' + str(work / 'home-page.off'),
                 *(['-Ddraw=' + str(options.draw)] if options.draw else []), path(loader, modules, factory),
                 '--add-opens', 'java.base/java.lang=ALL-UNNAMED', '--add-opens', 'java.base/java.lang.invoke=ALL-UNNAMED',
                 '-cp', str(work), 'SettingsPageTest', str(hmi), skin, language],
                env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, encoding='utf-8')
            lines = result.stdout.splitlines()
            wanted = lines if options.verbose or 'RESULT' not in result.stdout else [
                line for line in lines if 'FAIL' in line or 'TOO WIDE' in line or 'RESULT' in line]
            print('\n'.join(wanted))
            failed |= result.returncode
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [*modules, *factory])), '-d', str(work),
                        str(HERE / 'DrivingProfileTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        print('driving profile', flush=True)
        failed |= subprocess.run([*java, path(loader, modules, factory), '-cp', str(work), 'DrivingProfileTest'], env=env).returncode
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [work, *modules, *factory])), '-d', str(work / 'map'),
                        str(HERE / 'MapTileTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        print('home screen map tile', flush=True)
        # The test is in the package of the class that it drives, so it goes on the boot class path with the modules.
        failed |= subprocess.run([*java, path(loader, modules, factory, [work, work / 'map']), '-Djava.awt.headless=true',
                                  '--add-opens', 'java.base/java.lang=ALL-UNNAMED', 'moi3.performance.MapTileTest', str(hmi)], env=env).returncode
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [work, *modules, *factory])), '-d', str(work / 'home'),
                        str(HERE / 'HomePageTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        print('home screen pages', flush=True)
        failed |= subprocess.run([*java, path(loader, modules, factory, [work, work / 'home']), '-Djava.awt.headless=true',
                                  '-Dmoi3.homepage.settings.file=' + str(work / 'pages.off'),
                                  '-Dmoi3.tile.theme.file=' + str(work / 'theme'), '-Dmoi3.shiftlight.settings.file=' + str(work / 'shift'),
                                  *(['-Dshapes=1'] if options.verbose else []),
                                  '--add-opens', 'java.base/java.lang=ALL-UNNAMED', 'moi3.performance.HomePageTest', str(hmi)], env=env).returncode
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [work, *modules, *factory])), '-d', str(work / 'shortcut'),
                        str(HERE / 'HomeShortcutTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        print('HMI+ button in the bar', flush=True)
        failed |= subprocess.run([*java, path(loader, modules, factory, [work, work / 'shortcut']), '-Djava.awt.headless=true',
                                  '-Dmoi3.homepage.settings.file=' + str(work / 'bar.off'),
                                  '--add-opens', 'java.base/java.lang=ALL-UNNAMED', 'moi3.performance.HomeShortcutTest', str(hmi)], env=env).returncode
        subprocess.run(['javac', '-nowarn', '-cp', os.pathsep.join(map(str, [*modules, *factory])), '-d', str(work),
                        str(HERE / 'HomeValuesTest.java')], check=True, env=env, stderr=subprocess.DEVNULL)
        print('car values of the HMI+ page', flush=True)
        failed |= subprocess.run([*java, path(loader, modules, factory), '-cp', str(work), 'HomeValuesTest'], env=env).returncode
    return failed


if __name__ == '__main__':
    sys.exit(main())

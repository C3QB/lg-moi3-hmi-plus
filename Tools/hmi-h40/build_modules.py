#!/usr/bin/env python3
"""Build the HMI+ module set for the H40 HMI (MU0841, MU0870, MU0888 and MU0889) from source and the user's own firmware dump.

The H40 home screen is another app than on H42. This set has the settings page, vehicle preferences, the Android Auto
area and a home screen page, and leaves out the H42 tile modules. Output has the layout of HMI+/system/hmi: loader.jar, modules, configuration.
"""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import json
import re
import zipfile

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parent
sys.path[:0] = [str(TOOLS / 'hmi-oncar'), str(TOOLS / 'hmi-local/overlay/performance')]
from module_tools import add, manifest, sha  # noqa: E402
from theme_files import LABELS as THEMES  # noqa: E402

MAIN_JARS = {
    'H40.272.254': '793b818271172c3aee056fe466df668a35b847e5268695d317dad88aab0bd8f0',  # MU0841
    'H40.272.284': '03e632d842e290378b6d779f20c79b1725bdaf61e85cda2705001aab18d8333e',  # MU0870
    'H40.272.324': 'f814050f1f53fe37e0fe375027d1d2e42ebc2a19cdd4f765b8aaaecead026ee9',  # MU0889
}
PERFORMANCE = TOOLS / 'hmi-local/overlay/performance'
LANGUAGES = 'moi3/tile-runtime/i18n/'
# The widget library publishes the same OSGi bundle context that H42 has in the DSI supplier library.
SERVICES = ('com.lge.mib3oi.dsi.base.ServiceManager', 'de.vw.mib.widgets.internal.ServiceManager')
MODULES = (
    ('hmi-i18n', 'moi3.i18n.HmiLanguage', ()),
    ('hmi-settings', 'moi3.features.SettingsRuntime', ('hmi-i18n',)),
    ('aa-area', 'moi3.aaarea.AndroidAutoArea', ()),
)
ASM = 'java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED'
SUPPLIER = ('de/vw/', 'org/dsi/', 'com/lge/')  # Namespaces that the module loader wants declared.
CLASS_NAME = re.compile(rb'moi3/[A-Za-z0-9_/$]+')


def run(*command):
    env = {name: value for name, value in os.environ.items() if name not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
    subprocess.run([str(part) for part in command], check=True, env=env)


def stage_sources(target):
    """Copy the shared sources; files under hmi-h40/src replace the file with the same name."""
    for root in (TOOLS / 'hmi-oncar/src', TOOLS / 'hmi-i18n/src', PERFORMANCE / 'src', TOOLS / 'hmi-aa-area/src',
                 HERE / 'src'):
        for source in sorted(root.rglob('*.java')):
            staged = target / source.relative_to(root)
            staged.parent.mkdir(parents=True, exist_ok=True)
            staged.write_text(source.read_text(encoding='utf-8').replace(*SERVICES), encoding='utf-8')
    return sorted(target.rglob('*.java'))


def reachable(classes, entries):
    """Only package the classes that the entry points can reach; the tile pages stay out."""
    names = {path.relative_to(classes).as_posix()[:-6] for path in classes.rglob('*.class')}
    pending, found = list(entries), set()
    while pending:
        name = pending.pop()
        if name in found or name not in names:
            continue
        found.add(name)
        for value in CLASS_NAME.findall((classes / (name + '.class')).read_bytes()):
            pending.append(value.decode('ascii'))
    return found


def package(path, main_sha, identity, entry, requires, classes, resources=()):
    overrides = sorted(name + '.class' for name in classes if name.startswith(SUPPLIER))
    values = {'Manifest-Version': '1.0', 'Moi3-Module-Id': identity, 'Moi3-Module-Api': '1',
              'Moi3-Module-Class': entry, 'Moi3-Target-Main-SHA256': main_sha}
    if overrides:
        values['Moi3-Module-Overrides'] = ','.join(overrides)
    if requires:
        values['Moi3-Module-Requires'] = ','.join(requires)
    with zipfile.ZipFile(path, 'w') as archive:
        add(archive, 'META-INF/MANIFEST.MF', manifest(values))
        for name in sorted(classes):
            add(archive, name + '.class', classes[name])
        for name, data in sorted(resources):
            add(archive, name, data)
    return overrides


def pictures(runtime, work, classpath):
    """Icons, and with the tile runtime of an HMI+ package also dial faces and tile pictures in the sizes of this home screen."""
    (work / 'pictures').mkdir()
    if runtime:
        (work / 'tile-runtime.jar').write_bytes(runtime)
    run('javac', '-nowarn', '-cp', classpath, '-d', work / 'picture-tool', HERE / 'tools/HomePictureFiles.java')
    run('java', '-Djava.awt.headless=true', '-cp', os.pathsep.join([str(work / 'picture-tool'), classpath]),
        'moi3.performance.HomePictureFiles', work / 'pictures', *([work / 'tile-runtime.jar'] if runtime else []))
    return [('moi3/performance/home/' + path.name, path.read_bytes()) for path in (work / 'pictures').glob('*.png')]


def build(dump, out, package_zip=None):
    found = {name: dump / f'vw/hmi/jar/MIBHMI-STD-{name}-bin.jar' for name in MAIN_JARS}
    firmware = next((name for name, path in found.items() if path.is_file()), None)
    if firmware is None or sha(found[firmware]) != MAIN_JARS[firmware]:
        raise ValueError(f'Expected the stock main JAR of one of {", ".join(MAIN_JARS)} in {dump / "vw/hmi/jar"}')
    main, main_sha, osgi = found[firmware], MAIN_JARS[firmware], dump / 'vw/hmi/lib/osgi.jar'
    libraries = sorted((dump / 'vw/hmi/lib').glob('*.jar')) + [dump / 'vw/hmi/jar/GEM.jar']
    if not osgi.is_file():
        raise ValueError(f'Missing library: {osgi}')
    if out.exists():
        raise ValueError(f'Choose a new output directory: {out}')
    with TemporaryDirectory() as directory:
        work = Path(directory)
        classes, patched, area = (work / name for name in ('classes', 'patched', 'area'))
        for folder in (classes, patched, area, work / 'tools'):
            folder.mkdir()
        run('javac', '--add-exports', ASM, '-d', work / 'tools', HERE / 'tools/PatchFactoryClasses.java')
        run('java', '--add-exports', ASM, '-cp', work / 'tools', 'PatchFactoryClasses', main, patched, area)
        sources = work / 'sources.txt'
        sources.write_text('\n'.join(f'"{path.as_posix()}"' for path in stage_sources(work / 'src')), encoding='utf-8')
        run('javac', '--release', '8', '-nowarn', '-Xlint:-options', '-encoding', 'UTF-8', '-proc:none',
            '-g:source,lines', '-cp', os.pathsep.join(map(str, [main, *(path for path in libraries if path.is_file())])),
            '-d', classes, f'@{sources}')

        def read(root, names):
            return {name: (root / (name + '.class')).read_bytes() for name in names}

        def overrides(root):
            return read(root, [path.relative_to(root).as_posix()[:-6] for path in root.rglob('*.class')])

        parts = {
            'hmi-i18n': read(classes, reachable(classes, ['moi3/i18n/HmiLanguage'])),
            'aa-area': {**read(classes, reachable(classes, ['moi3/aaarea/AndroidAutoArea'])), **overrides(area)},
        }
        settings = reachable(classes, ['moi3/features/SettingsRuntime', 'moi3/performance/SettingsHook'])
        taken = set(parts['hmi-i18n']) | set(parts['aa-area'])
        parts['hmi-settings'] = {**read(classes, {name for name in settings - taken
                                                 if not name.startswith('moi3/oncar/')}), **overrides(patched)}
        texts = [(LANGUAGES + path.name, path.read_bytes().replace(b'\r\n', b'\n'))
                 for path in (PERFORMANCE / 'resources' / LANGUAGES).glob('*.properties')]
        themes = PERFORMANCE / 'themes'
        texts += [('moi3/performance/themes/' + path.relative_to(themes).as_posix(), path.read_bytes().replace(b'\r\n', b'\n'))
                  for path in themes.rglob('*.properties')]
        texts.append(('moi3/performance/themes/index.txt', b''.join(
            f'{path.name}\t{THEMES[path.name]}\n'.encode('ascii') for path in sorted(themes.iterdir()))))
        runtime = None
        if package_zip:
            with zipfile.ZipFile(package_zip) as archive:
                runtime = archive.read('HMI+/system/hmi/modules/tile-runtime.jar')
        texts += pictures(runtime, work, os.pathsep.join(map(str, [classes, main, *libraries])))
        data = {'hmi-settings': texts}
        staged = work / 'hmi'
        (staged / 'modules').mkdir(parents=True)
        with zipfile.ZipFile(staged / 'loader.jar', 'w') as archive:
            add(archive, 'META-INF/MANIFEST.MF', manifest({'Manifest-Version': '1.0'}))
            for path in sorted((classes / 'moi3/oncar').rglob('*.class')):
                add(archive, path.relative_to(classes).as_posix(), path.read_bytes())
        modules = []
        for identity, entry, requires in MODULES:
            path = staged / 'modules' / (identity + '.jar')
            changed = package(path, main_sha, identity, entry, requires, parts[identity], data.get(identity, ()))
            modules.append(dict(id=identity, entry=entry, jar='modules/' + path.name, sha256=sha(path),
                                overrides=changed, requires=list(requires)))
        lines = ['format=1', 'modules=' + ','.join(module['id'] for module in modules)]
        for module in modules:
            lines += [module['id'] + '.jar=' + module['jar'], module['id'] + '.sha256=' + module['sha256']]
        (staged / 'modules.properties').write_bytes(('\n'.join(lines) + '\n').encode('ascii'))
        (staged / 'manifest.json').write_bytes((json.dumps(dict(
            bootstrap='moi3.oncar.OnCarMain', config_sha256=sha(staged / 'modules.properties'), firmware=firmware,
            java_class_version=52, live_vehicle_data=False, loader_sha256=sha(staged / 'loader.jar'),
            main_jar_sha256=main_sha, modules=modules), indent=2, sort_keys=True) + '\n').encode())
        out.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(staged, out)
    return out


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--dump', required=True, type=Path, help='Stock MU0841, MU0870, MU0888 or MU0889 dump root')
    parser.add_argument('--out', required=True, type=Path)
    parser.add_argument('--package', type=Path, help='HMI+ USB package with the dial faces and tile pictures; without it there are only the icons')
    options = parser.parse_args()
    print(build(options.dump, options.out, options.package))

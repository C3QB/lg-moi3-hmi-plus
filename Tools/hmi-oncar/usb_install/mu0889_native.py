"""Build the MU0870 and MU0889 Android Auto cluster payloads from pinned inputs."""

import ast
from pathlib import Path
import struct

from mu1969_native import native_members
from patch_protocol43 import patch as patch_protocol
from prepare_mu1940 import APP, RECEIVER, pinned, replace_once, stock_native_path

STOCK_NATIVE = {
    APP: 'b7c3bdcda725e8ef65243a1b3b13386df49ca1b4f7f66e6f90b2238d8bd910cb',
    RECEIVER: 'dec88e9d82fb4c9d0c593628927221a934d73fd80a0848035ead372f99389ddf',
}
CARPLAY_FIRMWARE_H40 = ''.join(
    f"    if tuple(hashes) == STOCK_{version}:\n        return '{version}'\n" for version in ('0870', '0889'))
ACTIVATION = 'HMI+/system/cluster/activate.py'
VERSION_SITE = 0xe2c4c        # Controller::sendVersionRequest
NAVIGATION_STATUS = 0x100cc8  # NavigationStatusEndpoint::routeMessage + 0x1c0

# MU0870 and MU0889 differ from the later firmware in some ways: Android Auto has another user and no SMACK label of its own,
# and their executable always starts Simplenav itself. It needs no startup patch, so it is not mounted over.
BOOT_CHANGES = (
    ('case "$name" in \'\'|*[!A-Za-z0-9-]*) exit 0;; esac\n',
     'case "$name" in \'\'|*[!A-Za-z0-9-]*) exit 0;; esac\n'
     'aa_user=sint_sec_androidauto_display\n'
     'aa_uid=$(id -u "$aa_user" 2>/dev/null) && aa_gid=$(id -g "$aa_user" 2>/dev/null) || '
     '{ echo "CLUSTER_SKIPPED no Android Auto user";exit 0; }\n'
     'aa_owner=$aa_uid:$aa_gid\n'),
    ('chmod 644 "$base/cluster.ini";chsmack -a androidauto::app "$base/cluster.ini"',
     'chmod 644 "$base/cluster.ini";chsmack -a \'*\' "$base/cluster.ini"'),
    ('chown 939:44 "$file";chsmack -a androidauto::app "$file"',
     'chown "$aa_owner" "$file";chsmack -a \'*\' "$file"'),
    (' mount --bind "$release/androidauto-nav-startup" "$app"\n mounted_app=1\n', ''),
    ('CLUSTER_ROUTE_CONTRACT=1\\nCLUSTER_ENCODER_30FPS=1\\nCLUSTER_QUALITY_PROFILE=1\\nCLUSTER_BAP_PUBLISHER=%s\\n\' '
     '"$base" "$uuid" "$boot" "$control" "$release/cluster-bap-publish.py"',
     'CLUSTER_ROUTE_CONTRACT=1\\nCLUSTER_ENCODER_30FPS=1\\nCLUSTER_QUALITY_PROFILE=1\\n'
     'CLUSTER_AA_OWNER=%s\\nCLUSTER_AA_LABEL=*\\n\' "$base" "$uuid" "$boot" "$control" "$aa_owner"'),
)


def finish_receiver(source, version_site, navigation_status):
    receiver, _ = patch_protocol(source, version_site=version_site)
    result = bytearray(receiver)
    if struct.unpack_from('<I', result, navigation_status)[0] != 0x12801f93:
        raise ValueError('Unexpected NavigationStatus return word')
    struct.pack_into('<I', result, navigation_status, 0x52800013)
    return bytes(result)


def native_payload(archive, dump, compiled_receiver, native=STOCK_NATIVE, sites=(VERSION_SITE, NAVIGATION_STATUS)):
    app = pinned(stock_native_path(dump, APP), native[APP])
    stock = pinned(stock_native_path(dump, RECEIVER), native[RECEIVER])
    compiled = compiled_receiver.read_bytes()
    # The injected build keeps every factory byte except two program headers, DT_INIT and the version sites.
    if len(compiled) <= len(stock) or sum(a != b for a, b in zip(stock, compiled)) > 160:
        raise ValueError('The compiled receiver was not built from this library')
    members = native_members(archive, native, app, finish_receiver(compiled, *sites))
    boot = members['boot-runtime.sh'].decode()
    for before, after in BOOT_CHANGES:
        boot = replace_once(boot, before, after)
    members['boot-runtime.sh'] = boot.encode()
    return members


def carplay_changes(archive):
    """Add MU0870 and MU0889 to the CarPlay selector of the base package."""
    source = (Path(__file__).resolve().parents[2] / 'moi3-carplay-cluster/activate.py').read_text(encoding='utf-8')
    if CARPLAY_FIRMWARE_H40 not in source:
        raise ValueError('The maintained MU0870 and MU0889 CarPlay selector is missing')
    pins = [ast.get_source_segment(source, node) for node in ast.parse(source).body if isinstance(node, ast.Assign)
            and any(isinstance(target, ast.Name) and target.id in ('STOCK_0870', 'STOCK_0889') for target in node.targets)]
    selector = replace_once(archive.read(ACTIVATION).decode('utf-8'), 'def firmware(root):',
                            '\n\n\n'.join(pins + ['def firmware(root):']))
    versions = '    for column, version in enumerate('
    selector = replace_once(selector, versions, CARPLAY_FIRMWARE_H40 + versions)
    # The display interfaces of MU0889 are where MU1989 has them, those of MU0870 where the other firmware has them.
    selector = replace_once(selector, "if version == '1989' else 0", "if version in ('0889', '1989') else 0")
    return {ACTIVATION: selector.encode('utf-8')}

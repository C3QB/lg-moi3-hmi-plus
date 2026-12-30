"""Build the MU0889 Android Auto cluster payload from pinned inputs."""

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
CARPLAY_FIRMWARE_0889 = "    if tuple(hashes) == STOCK_0889:\n        return '0889'\n"
ACTIVATION = 'HMI+/system/cluster/activate.py'
VERSION_SITE = 0xe2c4c        # Controller::sendVersionRequest
NAVIGATION_STATUS = 0x100cc8  # NavigationStatusEndpoint::routeMessage + 0x1c0

# MU0889 differs from the later firmware in some ways: Android Auto has another user and no SMACK label of its own,
# and its executable needs no startup patch, so it is not mounted over.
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


def finish_receiver(source):
    receiver, _ = patch_protocol(source, version_site=VERSION_SITE)
    result = bytearray(receiver)
    if struct.unpack_from('<I', result, NAVIGATION_STATUS)[0] != 0x12801f93:
        raise ValueError('Unexpected MU0889 NavigationStatus return word')
    struct.pack_into('<I', result, NAVIGATION_STATUS, 0x52800013)
    return bytes(result)


def native_payload(archive, dump, compiled_receiver):
    app = pinned(stock_native_path(dump, APP), STOCK_NATIVE[APP])
    stock = pinned(stock_native_path(dump, RECEIVER), STOCK_NATIVE[RECEIVER])
    compiled = compiled_receiver.read_bytes()
    # The injected build keeps every factory byte except two program headers, DT_INIT and the version sites.
    if len(compiled) <= len(stock) or sum(a != b for a, b in zip(stock, compiled)) > 160:
        raise ValueError('The compiled receiver was not built from the MU0889 library')
    members = native_members(archive, STOCK_NATIVE, app, finish_receiver(compiled))
    boot = members['boot-runtime.sh'].decode()
    for before, after in BOOT_CHANGES:
        boot = replace_once(boot, before, after)
    members['boot-runtime.sh'] = boot.encode()
    return members


def carplay_changes(archive):
    """Add MU0889 to the CarPlay selector of the base package. Its display interfaces are where MU1989 has them."""
    source = (Path(__file__).resolve().parents[2] / 'moi3-carplay-cluster/activate.py').read_text(encoding='utf-8')
    if CARPLAY_FIRMWARE_0889 not in source:
        raise ValueError('The maintained MU0889 CarPlay selector is missing')
    pins = next(node for node in ast.parse(source).body if isinstance(node, ast.Assign)
                and any(isinstance(target, ast.Name) and target.id == 'STOCK_0889' for target in node.targets))
    selector = replace_once(archive.read(ACTIVATION).decode('utf-8'), 'def firmware(root):',
                            ast.get_source_segment(source, pins) + '\n\n\ndef firmware(root):')
    versions = '    for column, version in enumerate('
    selector = replace_once(selector, versions, CARPLAY_FIRMWARE_0889 + versions)
    selector = replace_once(selector, "if version == '1989' else 0", "if version in ('0889', '1989') else 0")
    return {ACTIVATION: selector.encode('utf-8')}

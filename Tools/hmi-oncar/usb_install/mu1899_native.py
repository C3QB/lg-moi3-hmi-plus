"""Build the MU1899 Android Auto and CarPlay payloads from pinned inputs."""

import ast
from pathlib import Path
import struct

from mu1969_native import native_members
from prepare_mu1940 import APP, RECEIVER, pinned, stock_native_path
from patch_navigation_startup import STOCK_1899_SHA, patch as patch_startup
from patch_protocol43 import patch as patch_protocol
from prepare_mu1940 import replace_once

CLUSTER = 'HMI+/system/cluster/'
CARPLAY_FIRMWARE_1899 = "    if tuple(hashes) == STOCK_1899:\n        return '1899'\n"
STOCK_NATIVE = {
    APP: STOCK_1899_SHA,
    RECEIVER: '1e457b37747d8387be4219780377d8e199f2ef1f492f3f88c6663e066e2ad95c',
}
RECEIVER_17_SHA = '4eda22ec9070d52819689915852b974100b395d84c7c1467ebb3ac4dbeb4500b'


def finish_receiver(source):
    receiver, _ = patch_protocol(pinned(source, RECEIVER_17_SHA), version_site=0xf7e5c)
    result = bytearray(receiver)
    status_offset = 0x102778
    if struct.unpack_from('<I', result, status_offset)[0] != 0x12801f93:
        raise ValueError('Unexpected MU1899 NavigationStatus return word')
    struct.pack_into('<I', result, status_offset, 0x52800013)
    return bytes(result)


def native_payload(archive, dump, compiled_receiver):
    app = patch_startup(pinned(stock_native_path(dump, APP), STOCK_NATIVE[APP]))
    pinned(stock_native_path(dump, RECEIVER), STOCK_NATIVE[RECEIVER])
    return native_members(archive, STOCK_NATIVE, app, finish_receiver(compiled_receiver))


def carplay_changes(archive):
    activation = CLUSTER + 'activate.py'
    source = (Path(__file__).resolve().parents[2] / 'moi3-carplay-cluster/activate.py').read_text(encoding='utf-8')
    pins = next(node for node in ast.parse(source).body if isinstance(node, ast.Assign)
                and any(isinstance(target, ast.Name) and target.id == 'STOCK_1899' for target in node.targets))
    if CARPLAY_FIRMWARE_1899 not in source:
        raise ValueError('The maintained MU1899 CarPlay selector is missing')
    selector = replace_once(archive.read(activation).decode('utf-8'), 'def firmware(root):',
                            ast.get_source_segment(source, pins) + '\n\n\ndef firmware(root):')
    earlier_versions = "    for column, version in enumerate(('1940', '1969', '1988', '1989'), 1):"
    selector = replace_once(selector, earlier_versions, CARPLAY_FIRMWARE_1899 + earlier_versions)
    return {activation: selector.encode('utf-8')}

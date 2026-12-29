"""Build the exact MU1969 Android Auto cluster payload from stock inputs."""
import json

from prepare_mu1940 import APP, CLUSTER, RECEIVER, pinned, receiver_port, sha, stock_native_path
from patch_navigation_startup import STOCK_1969_SHA, patch
from prepare_mu1940 import replace_once

STOCK_NATIVE = {
    APP: STOCK_1969_SHA,
    RECEIVER: '706238c90540ef14a90615fe3027f0ae0b88d820ddfe09b16a15d46e5ea8103b',
}


def native_payload(archive, dump, reference):
    package = json.loads(archive.read('HMI+/package.json'))
    stock = package['stock']
    patched = package['native_hashes']
    app = pinned(stock_native_path(dump, APP), STOCK_NATIVE[APP])
    receiver = pinned(stock_native_path(dump, RECEIVER), STOCK_NATIVE[RECEIVER])
    reference_receiver = pinned(stock_native_path(reference, RECEIVER), stock[RECEIVER])
    reference_patch = archive.read(CLUSTER + 'cluster-control.so')
    if sha(reference_patch) != patched[RECEIVER]:
        raise ValueError('Reference Android Auto receiver does not match the package')

    app = patch(app)
    receiver = receiver_port(reference_receiver, receiver, reference_patch)
    return native_members(archive, STOCK_NATIVE, app, receiver)


def native_members(archive, stock_native, app, receiver):
    package = json.loads(archive.read('HMI+/package.json'))
    stock, patched = package['stock'], package['native_hashes']
    boot = archive.read(CLUSTER + 'boot-runtime.sh').decode()
    for key, old, new in (
            ('stock_app', stock[APP], stock_native[APP]),
            ('stock_lib', stock[RECEIVER], stock_native[RECEIVER]),
            ('patched_app', patched[APP], sha(app)),
            ('control', patched[RECEIVER], sha(receiver))):
        boot = replace_once(boot, f'{key}={old}\n', f'{key}={new}\n')
    return {'androidauto-nav-startup': app, 'cluster-control.so': receiver,
            'boot-runtime.sh': boot.encode()}

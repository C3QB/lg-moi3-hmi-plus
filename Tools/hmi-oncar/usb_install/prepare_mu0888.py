"""The MU0888 firmware profile. It has the same HMI as MU0889. Build it with build_mu0889.py."""

from dataclasses import replace
from functools import partial

from mu0889_native import APP, RECEIVER, native_payload
from patch_navigation_startup import STOCK_0888_SHA
from prepare_mu0889 import FEATURES, NEWEST, PROFILE as MU0889

STOCK_NATIVE = {
    APP: STOCK_0888_SHA,
    RECEIVER: '35e83df8223f6e14873fc127e3d25315164f89014cbbb0acfc20cc55b4a0bd1b',
}
PROFILE = replace(
    MU0889, software='0888', native_stock=STOCK_NATIVE, native_payload=partial(native_payload, native=STOCK_NATIVE),
    guide=(NEWEST, NEWEST + FEATURES.replace('MU0889', 'MU0888')),
    title='HMI+ 1.3 MU0888 partial port (experimental)',
    notes='- Add MU0888 (H40.272.324) with the features of the MU0889 port.',
)

"""The MU0841 firmware profile. It has the same H40 HMI as MU0870 in an older version. Build it with build_mu0889.py."""

from dataclasses import replace
from functools import partial

from mu0889_native import APP, RECEIVER, native_payload
from prepare_mu0889 import FEATURES, NEWEST, PROFILE as MU0889

STOCK_NATIVE = {
    APP: '6ed68389de38c66ec3e33e71526689c5326856465f9908f8ce939fadda41d3cf',
    RECEIVER: 'f681bacb94a4556bd147dec2a0148775fe0a81cb0b7280db9e2654449c607fdd',
}
PROFILE = replace(
    MU0889, software='0841', firmware='H40.272.254', native_stock=STOCK_NATIVE,
    stock_hmi={
        '/vw/hmi/jar/MIBHMI-STD-H40.272.254-bin.jar': '793b818271172c3aee056fe466df668a35b847e5268695d317dad88aab0bd8f0',
        '/vw/hmi/Resources/skin2/viewhandler.jar': 'af3bec397d0729e0d016355f221087e4e086d28c03ef1c649d7d04ca7f4255ba',
        '/vw/hmi/runHMI.sh': '3aa1bc5aeafefb126ad9c07b05f3ce82ced2eff84cc57d12f22223a043a48349',
        '/lib/systemd/system/vw-hmi.service': 'ddc0887bf3623654e06ef644b8339a0267f0d262f3fff0906962fcb86ed49b57',
    },
    native_payload=partial(native_payload, native=STOCK_NATIVE, sites=(0xeb9b4, 0xfcfe0), repair=False),
    guide=(NEWEST, NEWEST + FEATURES.replace('MU0889 (H40.272.324)', 'MU0841 (H40.272.254)')), minimum_sequence=2027010211,
    title='HMI+ 1.3 MU0841 partial port (experimental)',
    notes='- Add MU0841 (H40.272.254).',
)

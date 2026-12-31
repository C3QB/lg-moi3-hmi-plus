"""The MU0870 firmware profile. It has the same H40 HMI as MU0889 in an older version. Build it with build_mu0889.py."""

from dataclasses import replace
from functools import partial

from mu0889_native import APP, RECEIVER, native_payload
from prepare_mu0889 import FEATURES, NEWEST, PROFILE as MU0889

RELEASE = '20261231-v131-mu0870'
STOCK_NATIVE = {
    APP: 'c017939a43c909fe1ce82ee31848d9b8357c19470e3d4128f1f308e731cb0cde',
    RECEIVER: '7986a550d289c763ef99a7240e07536d58abc5ada4c4a9171e0b545fc0d3ba09',
}
PROFILE = replace(
    MU0889, software='0870', firmware='H40.272.284', native_stock=STOCK_NATIVE,
    stock_hmi={
        '/vw/hmi/jar/MIBHMI-STD-H40.272.284-bin.jar': '03e632d842e290378b6d779f20c79b1725bdaf61e85cda2705001aab18d8333e',
        '/vw/hmi/Resources/skin2/viewhandler.jar': '8e648edb15944606cd970733dc35f7ff94279217f05680319ace3425c3f9505c',
        '/vw/hmi/runHMI.sh': '4a0a7b7b3dfabaab48f22e2ecaf1638cd40bf44fee34a4eaefd20c471a37af33',
        '/lib/systemd/system/vw-hmi.service': 'ddc0887bf3623654e06ef644b8339a0267f0d262f3fff0906962fcb86ed49b57',
    },
    # Its Android Auto library has the addresses of the reference build.
    native_payload=partial(native_payload, native=STOCK_NATIVE, sites=(0xeb9b4, 0xfcfe0)),
    guide=(NEWEST, NEWEST + FEATURES.replace('MU0889 (H40.272.324)', 'MU0870 (H40.272.284)')), minimum_sequence=2026123101,
    title='HMI+ 1.3 MU0870 partial port (experimental)',
    notes='- Add MU0870 (H40.272.284) with the features of the MU0889 port. Only for the 9.2 inch screen.'
)

"""Build the MU1899 firmware profile with the shared HMI+ USB builder."""

from mu1899_native import STOCK_NATIVE, carplay_changes, native_payload
from prepare_firmware_update import FirmwareUpdate, run
from prepare_mu1969 import GUIDE as PREVIOUS_GUIDE
from prepare_smartlink_update import BUILD

BASE = BUILD / 'mu1969-release/HMIPlus-v1.3-MOI3-1940-1969-1988-1989.zip'
BASE_SHA = 'e1e8f6d507641bdd74437b6602c41a6a6d7ed9ae8742df3192657824a8a863af'
RELEASE = '20261228-v13-mu1899-aa'
SOFTWARE = '1899'
FIRMWARE = 'H42.271.302'
STOCK_HMI = {
    '/vw/hmi/jar/MIBHMI-STD-H42.271.302-bin.jar': '5efe63b71af2a73456e3dd9d14ef57cbcab2d1b5f49123cdef4cb49a2b90b5e1',
    '/vw/hmi/Resources/skin2/viewhandler.jar': 'a433719ae59ce48db4c694579f0f3a38c1c4a4573db5c45d9d0723821d2f0e79',
    '/vw/hmi/runHMI.sh': 'ac3f0b198205f392e56e73bc3d17f820671d60a409eeee7ca841aac726c2e2a4',
    '/lib/systemd/system/vw-hmi.service': 'd14b81cee97bae17df1324bab7b577bcd53a5ca1312b30a4302457697b0fd5f3',
}
STOCK_SKINS = {
    1: '011dbc54f7d3a289e2815d39b1976798cdfd9dc04f165ef0605e6291631e497a',
    2: 'a433719ae59ce48db4c694579f0f3a38c1c4a4573db5c45d9d0723821d2f0e79',
    3: 'eedbefcde6f98fb2ed90c3dd960614b07c3478c0702935e00ca4a0efebdaa70e',
    4: '3cc50e832984ad98faf5de3dc0032dfac9531379fbb2816a781a1b40d9482963',
}
GUIDE = (
    'MU1899 (H42.271.302), MU1940 (H42.325.78), MU1969 (H42.325.89), MU1988 and MU1989 (H42.325.153). '
    'MU1899 includes HMI+ skin bindings and Android Auto and CarPlay cluster support. The Simplenav empty-route guard '
    'and CarPlay altitude correction are available on MU1940, MU1969, MU1988 and MU1989.'
)
PROFILE = FirmwareUpdate(
    software=SOFTWARE, firmware=FIRMWARE, stock_hmi=STOCK_HMI, stock_skins=STOCK_SKINS,
    native_stock=STOCK_NATIVE, native_payload=native_payload, carplay_changes=carplay_changes,
    guide=(PREVIOUS_GUIDE, GUIDE), minimum_sequence=2026122809,
    notes=('- Add verified HMI skin bindings and Android Auto and CarPlay cluster support for MU1899 (H42.271.302).\n'
           '- Use the shared firmware profile builder and verify each firmware’s exact feature set.'),
)

if __name__ == '__main__':
    run(PROFILE, RELEASE, BASE, BASE_SHA)

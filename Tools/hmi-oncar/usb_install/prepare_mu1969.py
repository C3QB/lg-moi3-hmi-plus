"""Build the MU1969 firmware profile with the shared HMI+ USB builder."""

from mu1969_hmi import FIRMWARE, STOCK_SKINS
from mu1969_native import STOCK_NATIVE, native_payload
from prepare_firmware_update import FirmwareUpdate, run
from prepare_smartlink_update import BUILD

BASE = BUILD / 'smartlink-all-supported-v13/HMIPlus-v1.3-MOI3-1940-1988-1989-smartlink-fixes.zip'
BASE_SHA = '6b77b5bc130200f50d99c96cdf60dc19cc46fa437e208dcb8a3984f4874ce859'
RELEASE = '20261228-v13-mu1969'
SOFTWARE = '1969'
STOCK_HMI = {
    '/vw/hmi/jar/MIBHMI-STD-H42.325.89-bin.jar': '403d182bddcb8aea5bea832c6c69026cdcfea1acd23d76e29f3f3d1d86e52a18',
    '/vw/hmi/Resources/skin2/viewhandler.jar': '1ac32f207f266f7babe2e01bf2cd82ca2da8e36c72e5be43c1950876078ee5e5',
    '/vw/hmi/runHMI.sh': '0ff1574b5cc98e8b8272f010c0e34cd5e94310aa99f9a57c8a6ef98579d7f7b7',
    '/lib/systemd/system/vw-hmi.service': 'd14b81cee97bae17df1324bab7b577bcd53a5ca1312b30a4302457697b0fd5f3',
}
STOCK_SMARTLINK = {
    'simplenav': '85d6aa341e11cca449d7d2582d228f8a25ce476627117d7b0ea388533b85150e',
    'carplay': 'a72282b3c7bd9330b9496871aacb51667ecb1d4a2cf086fc46fb838cefdb4b72',
}
ORIGINAL_GUIDE = (
    'MU1940 (H42.325.78), MU1988 and MU1989 (H42.325.153). MU1940 adds HMI skin bindings and Android Auto cluster support. '
    'MU1940, MU1988 and MU1989 include the Simplenav empty-route guard and CarPlay altitude correction.'
)
GUIDE = (
    'MU1940 (H42.325.78), MU1969 (H42.325.89), MU1988 and MU1989 (H42.325.153). '
    'All four releases support HMI+ and Android Auto cluster and include the Simplenav empty-route guard and CarPlay altitude correction.'
)
PROFILE = FirmwareUpdate(
    software=SOFTWARE, firmware=FIRMWARE, stock_hmi=STOCK_HMI, stock_skins=STOCK_SKINS,
    native_stock=STOCK_NATIVE, native_payload=native_payload, smartlink_stock=STOCK_SMARTLINK,
    guide=(ORIGINAL_GUIDE, GUIDE),
    notes=('- Add verified HMI skin bindings and Android Auto and CarPlay cluster support for MU1969 (H42.325.89).\n'
           '- Include the upstream MU1969 Simplenav empty-route fix and CarPlay altitude correction.'),
)

if __name__ == '__main__':
    run(PROFILE, RELEASE, BASE, BASE_SHA)

"""The MU0889 firmware profile (H40 HMI) for the shared HMI+ USB builder. Build it with build_mu0889.py."""

from mu0889_native import APP, STOCK_NATIVE, carplay_changes, native_payload
from prepare_firmware_update import FirmwareUpdate

RELEASE = '20270102-v131-h40'  # Also of MU0841, MU0870 and MU0888
SOFTWARE = '0889'
FIRMWARE = 'H40.272.324'
STOCK_HMI = {
    '/vw/hmi/jar/MIBHMI-STD-H40.272.324-bin.jar': 'f814050f1f53fe37e0fe375027d1d2e42ebc2a19cdd4f765b8aaaecead026ee9',
    '/vw/hmi/Resources/skin2/viewhandler.jar': '9cc5a5a56cc064cc51c4791ba185b34538fc597d3c113655244f14ab42f1b3e2',
    '/vw/hmi/runHMI.sh': '480360cd222be4e45e74b3f4dc2bc7bc19e425865287cef46b5f91247085487e',
    '/lib/systemd/system/vw-hmi.service': 'ddc0887bf3623654e06ef644b8339a0267f0d262f3fff0906962fcb86ed49b57',
}
NEWEST = 'MU1988 and MU1989 (H42.325.153). '  # In the start page of both v1.3 and v1.31
FEATURES = ('MU0889 (H40.272.324) has no SEAT tile home screen. It gets the Android Auto and CarPlay cluster maps, full-screen '
            'Android Auto, the HMI+ settings and vehicle preferences. ')
PROFILE = FirmwareUpdate(
    software=SOFTWARE, firmware=FIRMWARE, stock_hmi=STOCK_HMI, stock_skins={},
    native_stock=STOCK_NATIVE, native_payload=native_payload,
    guide=(NEWEST, NEWEST + FEATURES), carplay_changes=carplay_changes, minimum_sequence=2027010211,
    title='HMI+ 1.3 MU0889 partial port (experimental)',
    notes=('- Add MU0889 (H40.272.324): Android Auto cluster map and HMI+ settings. Only for the 9.2 inch screen.\n'
           '- Add full-screen Android Auto for the 1280x640 display of MU0889, with a switch and a DPI setting in Android Auto settings.\n'
           '- Add an experimental CarPlay cluster map for MU0889. Tried in one car.\n'
           '- Add up to three extra home screen pages on MU0889 with nine tiles. Choose them from 22 kinds in Display & tiles,\n'
           '  including the drive battery and electric consumption of a hybrid. Not tested in a hybrid yet.\n'
           '- New kinds: clock, three launch timers, signal scope, compass, altitude, steering angle, and photos from the folder\n'
           '  HMI+/Pictures on a USB stick. Not tested in a car yet.\n'
           '- Show these tiles as bars, rings or round dials with 19 dial faces, each with its own colour and background. Also tick density,\n'
           '  switches for min/max and scale numbers, and a shift light with its RPM settings.\n'
           '- Add Navigation tile source for the large map tile of MU0889.\n'
           '- Add HMI+ to the main menu, and to the choices of the + buttons in the bar at the bottom.\n'
           '- Start Simplenav again when Android Auto restarts without a reboot.\n'
           '- Not tested in a car yet on MU0889: start-stop, driving profile and Lane Assist settings, and rollback.\n'
           '- The configurable Home tiles and lifecycle sounds are not available on MU0889.'),
    own_modules=True, supervisor=True, optional_audio=True,
    screen={'name': '9.2 inch (1280x640)', 'skin': 'OI92'},  # The same software exists for a smaller screen
)

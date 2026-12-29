"""Add exact factory skin bindings to the shared tile runtime."""
from copy import copy
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

FIRMWARE = 'H42.325.89'
PERFORMANCE = Path(__file__).resolve().parents[2] / 'hmi-local/overlay/performance'
STOCK_SKINS = {
    1: '5cd5554ae54ae5fd63b85ddb483d8f8b88c493af7c2c1ef92dd262751025fe17',
    2: '1ac32f207f266f7babe2e01bf2cd82ca2da8e36c72e5be43c1950876078ee5e5',
    3: 'ae923efa5b36635eafef1685fa4c3c8fa2ee2d54b1c82bc4cd19d6b58247a993',
    4: '5c46842a5acdfc0a55d84727993c76f0151213121e4def843049188c38c162b7',
}


def build_tile_runtime(raw, dump, firmware=FIRMWARE, stock_skins=STOCK_SKINS):
    """Keep the shared runtime code and add stock-verified profiles."""
    profiles = {}
    for skin, expected in stock_skins.items():
        donor = dump / 'vw/hmi/Resources' / f'skin{skin}/viewhandler.jar'
        if sha256(donor.read_bytes()).hexdigest() != expected:
            raise ValueError(f'Unexpected {firmware} resource fingerprint for skin {skin}: {donor}')
        resource = f'moi3/performance/factory/{firmware}/skin-{skin}.properties'
        profiles[resource] = (PERFORMANCE / 'resources' / resource).read_bytes().replace(b'\r\n', b'\n')

    data = BytesIO()
    with ZipFile(BytesIO(raw)) as original, ZipFile(data, 'w') as updated:
        names = set(original.namelist())
        if profiles.keys() & names:
            raise ValueError(f'The baseline tile runtime already contains a {firmware} skin profile')
        if 'moi3/performance/HostedTileSkin.class' not in names:
            raise ValueError('The baseline tile runtime lacks firmware-specific skin selection')
        for item in original.infolist():
            updated.writestr(copy(item), original.read(item))
        for name, profile in sorted(profiles.items()):
            updated.writestr(ZipInfo(name), profile, compress_type=ZIP_DEFLATED)
    return data.getvalue()

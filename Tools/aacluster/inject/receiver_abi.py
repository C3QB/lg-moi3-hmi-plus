"""Exact stock ABI profiles for building the Android Auto receiver extension."""

import hashlib
import re

REFERENCE_MD5 = '75f7cc58afcef35670dcfbd148f23618'
# Other builds of the reference library. Every function and vptr that the receiver uses is at the same address.
MU0841_SHA256 = 'f681bacb94a4556bd147dec2a0148775fe0a81cb0b7280db9e2654449c607fdd'
MU0870_SHA256 = '7986a550d289c763ef99a7240e07536d58abc5ada4c4a9171e0b545fc0d3ba09'
MU1899_SHA256 = '1e457b37747d8387be4219780377d8e199f2ef1f492f3f88c6663e066e2ad95c'
MU1899_AAP_SITES = (0xf7e5c, 0xf7e88)
MU0889_SHA256 = 'dec88e9d82fb4c9d0c593628927221a934d73fd80a0848035ead372f99389ddf'
MU0889_AAP_SITES = (0xe2c4c, 0xe2c78)
# The same code as MU0889 at the same addresses.
MU0888_SHA256 = '35e83df8223f6e14873fc127e3d25315164f89014cbbb0acfc20cc55b4a0bd1b'

# The stock exports and vtable symbols identify these addresses. The eight
# hooked GOT relocations, five pthread PLT entries and DT_INIT are shared.
MU1899_ADDRESSES = {
    0xeba70: 0xf7f18,   # Controller::handleVersionResponse
    0xf6390: 0xe50f8,   # VideoSink::addDiscoveryInfo
    0xf6778: 0xe54e0,   # VideoSink::addSupportedConfiguration
    0xf69d0: 0xe5738,   # VideoSink::setVideoFocus
    0xf6b00: 0xe5868,   # VideoSink::handleSetup
    0xf7100: 0xee338,   # ProtocolEndpointBase::onChannelOpened
    0xf7188: 0xee3c0,   # ProtocolEndpointBase::onChannelClosed
    0xfa6f0: 0x101c98,  # MediaSinkBase::ackFrames
    0xfcc70: 0x102408,  # NavigationStatusEndpoint::handleNavigationNextTurnEvent
    0xfcda8: 0x102540,  # NavigationStatusEndpoint::handleNavigationDistanceEvent
    0xfce20: 0x1025b8,  # NavigationStatusEndpoint::routeMessage
    0x103328: 0xf7808,  # GalReceiver::prepareShutdown
    0x104ac8: 0x100918, # MessageRouter::shutdown
    0x104b48: 0x100998, # MessageRouter::handleChannelOpenReq
    0x104d60: 0x100bb0, # MessageRouter::sendUnexpectedMessage
    0x104e28: 0x100c78, # MessageRouter::routeMessage
    0x105038: 0x100e88, # MessageRouter::queueOutgoing
    0x1050d8: 0x100f28, # MessageRouter::populateServiceDiscoveryResponse
    0x12a838: 0x12a8c0, # ServiceDiscoveryResponse constructor
    0x12ab38: 0x12abc0, # ServiceDiscoveryResponse destructor
    0x12c3c8: 0x12c450, # MediaSinkService constructor
    0x12c508: 0x12c590, # MediaSinkService destructor
    0x12c940: 0x12c9c8, # VideoConfiguration constructor
    0x12cb00: 0x12cb88, # VideoConfiguration destructor
    0x12e9f8: 0x12ea80, # InputSourceService constructor
    0x12eb88: 0x12ec10, # InputSourceService destructor
    0x14b768: 0x14b7f0, # KeyBindingRequest constructor
    0x14b8a8: 0x14b930, # KeyBindingRequest destructor
    0x166d00: 0x166d88, # NavigationNextTurnEvent constructor
    0x166e70: 0x166ef8, # NavigationNextTurnEvent destructor
    0x167188: 0x167210, # NavigationNextTurnDistanceEvent constructor
    0x167290: 0x167318, # NavigationNextTurnDistanceEvent destructor
    0x169e18: 0x169ea0, # VideoConfiguration::MergeFrom
    0x18c8d0: 0x18c958, # MediaSinkService::MergeFrom
    0x18ce90: 0x18cf18, # InputSourceService::MergeFrom
    0x18e4e0: 0x18e568, # ServiceDiscoveryResponse::MergeFrom
    0x1ec6e8: 0x1ec770, # MessageLite::ParseFromArray
    0x279658: 0x279ab0, # InputSource vptr
    0x279808: 0x2796c0, # VideoSink vptr
    0x2798a8: 0x2797c8, # ProtocolEndpointBase vptr
}

MU0889_ADDRESSES = {
    0xeba70: 0xe2d08,  # Controller::handleVersionResponse
    0xf6390: 0xf08e0,  # VideoSink::addDiscoveryInfo
    0xf6778: 0xf0cc8,  # VideoSink::addSupportedConfiguration
    0xf69d0: 0xf0f20,  # VideoSink::setVideoFocus
    0xf6b00: 0xf1050,  # VideoSink::handleSetup
    0xf7100: 0x100480, # ProtocolEndpointBase::onChannelOpened
    0xf7188: 0x100508, # ProtocolEndpointBase::onChannelClosed
    0xfa6f0: 0xe0f10,  # MediaSinkBase::ackFrames
    0xfcc70: 0x100958, # NavigationStatusEndpoint::handleNavigationNextTurnEvent
    0xfcda8: 0x100a90, # NavigationStatusEndpoint::handleNavigationDistanceEvent
    0xfce20: 0x100b08, # NavigationStatusEndpoint::routeMessage
    0x103328: 0xefec0,  # GalReceiver::prepareShutdown
    0x104ac8: 0xf16f8,  # MessageRouter::shutdown
    0x104b48: 0xf1778,  # MessageRouter::handleChannelOpenReq
    0x104d60: 0xf1990,  # MessageRouter::sendUnexpectedMessage
    0x104e28: 0xf1a58,  # MessageRouter::routeMessage
    0x105038: 0xf1c68,  # MessageRouter::queueOutgoing
    0x1050d8: 0xf1d08,  # MessageRouter::populateServiceDiscoveryResponse
    0x12a838: 0x12a8c8, # ServiceDiscoveryResponse constructor
    0x12ab38: 0x12abc8, # ServiceDiscoveryResponse destructor
    0x12c3c8: 0x12c458, # MediaSinkService constructor
    0x12c508: 0x12c598, # MediaSinkService destructor
    0x12c940: 0x12c9d0, # VideoConfiguration constructor
    0x12cb00: 0x12cb90, # VideoConfiguration destructor
    0x12e9f8: 0x12ea88, # InputSourceService constructor
    0x12eb88: 0x12ec18, # InputSourceService destructor
    0x14b768: 0x14b7f8, # KeyBindingRequest constructor
    0x14b8a8: 0x14b938, # KeyBindingRequest destructor
    0x166d00: 0x166d90, # NavigationNextTurnEvent constructor
    0x166e70: 0x166f00, # NavigationNextTurnEvent destructor
    0x167188: 0x167218, # NavigationNextTurnDistanceEvent constructor
    0x167290: 0x167320, # NavigationNextTurnDistanceEvent destructor
    0x169e18: 0x169ea8, # VideoConfiguration::MergeFrom
    0x18c8d0: 0x18c960, # MediaSinkService::MergeFrom
    0x18ce90: 0x18cf20, # InputSourceService::MergeFrom
    0x18e4e0: 0x18e570, # ServiceDiscoveryResponse::MergeFrom
    0x1ec6e8: 0x1ec778, # MessageLite::ParseFromArray
    0x279658: 0x279918, # InputSource vptr
    0x279808: 0x279980, # VideoSink vptr
    0x2798a8: 0x279b98, # ProtocolEndpointBase vptr
}

# Firmware whose factory addresses differ from the reference build.
REBASED = {
    '1899': (MU1899_SHA256, MU1899_ADDRESSES, MU1899_AAP_SITES),
    '0888': (MU0888_SHA256, MU0889_ADDRESSES, MU0889_AAP_SITES),
    '0889': (MU0889_SHA256, MU0889_ADDRESSES, MU0889_AAP_SITES),
}


def stock_abi(raw):
    digest = hashlib.sha256(raw).hexdigest()
    for version, (expected, _, _) in REBASED.items():
        if digest == expected:
            return version
    if digest in (MU0841_SHA256, MU0870_SHA256) or hashlib.md5(raw).hexdigest() == REFERENCE_MD5:
        return 'reference'
    return None


def stage_receiver_source(here, output, abi='1899'):
    """Rebase the factory address literals in the two receiver source files."""
    files = ('moi3-aa-cluster/receiver.c', 'aacluster/diagnostics/protocol_trace.c')
    addresses = REBASED[abi][1]
    used = set()

    def replace(match):
        address = int(match[0], 16)
        if address not in addresses:
            return match[0]
        used.add(address)
        return hex(addresses[address])

    for relative in files:
        target = output / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        source = (here.parent / relative).read_text(encoding='utf-8')
        target.write_text(re.sub(r'\b0x[0-9a-fA-F]+\b', replace, source), encoding='utf-8')
    if used != addresses.keys():
        missing = ', '.join(hex(address) for address in sorted(addresses.keys() - used))
        raise ValueError(f'MU{abi} factory address profile is out of sync: {missing}')
    return output / files[0]

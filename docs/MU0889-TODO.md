# MU0889: still to do

What HMI+ has on the newer firmware and MU0889 (H40.272.324) does not have yet. What works now is in [MU0889.md](MU0889.md).


- [ ] Disable start-stop
- [ ] Remember driving profile
- [ ] Remember Lane Assist
- [ ] Roll back to the previous release
- [ ] Turn arrows from Android Auto in the cockpit
- [ ] **Reconnect CarPlay button.** H40 has no `reconnectService`. Try `AppConnectAPI.requests().reconnectAppConnectDevice` in `Tools/hmi-h40/src/moi3/performance/CarplayReconnect.java`.
- [ ] Arrival time and remaining distance in the cockpit.
- [ ] Welcome and goodbye sounds
- [ ] Hide factory navigation overlays, from [PR #117](https://github.com/jilleb/lg-moi3-hmi-plus/pull/117).
- [ ] **More tiles for the extra home screen pages:** off-road, car status, clock, visualizer, launch timer, Signal Scope and Picture Frame.
- [ ] Round dials with dial faces and tick density, background pictures, and the Ambient and Drive profile colours.
- [ ] **Turn information in the navigation tile.** `NavTileGuidance` uses the newer Home tile, so H40 needs its own version.
- [ ] **Start screen and custom skins.** Not looked into yet.
## Not planned

The Home tiles with the factory tile picker. They depend on the SEAT tile home screen, which H40 does not have.

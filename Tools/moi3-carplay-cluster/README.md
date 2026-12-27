# Apple CarPlay cluster maps

Imported from [HMI+ PR #92 by keepdying](https://github.com/jilleb/lg-moi3-hmi-plus/pull/92) at [commit dd5abd8](https://github.com/keepdying/lg-moi3-hmi-plus/commit/dd5abd89fc08306808d2d1313a446758d86ed01c). The upstream PR credits [aslaniar/mib3-carplay-cluster](https://github.com/aslaniar/mib3-carplay-cluster) for the secondary display receiver and RTP sender, steering wheel input and renderer polling.

Open **System settings → HMI+ → Navigation & maps** and choose Apple CarPlay for **Cluster map source**, **Navigation tile source**, or both before connecting the iPhone. The Apple CarPlay settings page provides cluster safe-area presets, custom insets, maneuver-card preferences and **Reconnect CarPlay**.

The worker exposes Apple CarPlay after USB recovery preflight succeeds, the cluster payload verifies, and the factory receiver files match a supported firmware profile. The cluster uses the factory transport when selected. The Home tile decodes a bounded local copy of the CarPlay secondary map stream on IVI displayable 7006. When both destinations use CarPlay, they show the same phone-generated layout. Missing or stale presentations restore the native map Canvas.

The Home CarPlay choice is stored separately so USB94 rollback can read its existing map preferences.

USB96 checks for native MPEG-TS video on the cluster multicast route when the HTTP trace check is unavailable. The factory PC trace service on MU1989 can provide a raw TCP stream on port 54321. The supervisor uses the native encoder's local address and source port to corroborate route ownership before takeover and to confirm video after handback.

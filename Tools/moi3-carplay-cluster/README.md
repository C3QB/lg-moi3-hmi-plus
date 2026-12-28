# Apple CarPlay cluster maps

Integrated from [HMI+ PR #92 by keepdying](https://github.com/jilleb/lg-moi3-hmi-plus/pull/92) through [commit 794fb67](https://github.com/keepdying/lg-moi3-hmi-plus/commit/794fb67539ddb3917b5e9b3a89e229461a9c846e). The upstream PR credits [aslaniar/mib3-carplay-cluster](https://github.com/aslaniar/mib3-carplay-cluster) for the secondary display receiver and RTP sender, steering wheel input and renderer polling.

Open **System settings → HMI+ → Navigation & maps** and choose Apple CarPlay for **Cluster map source**, **Navigation tile source**, or both before connecting the iPhone. The Apple CarPlay settings page provides cluster safe-area presets, custom insets, maneuver-card preferences and **Reconnect CarPlay**.

The worker exposes Apple CarPlay after USB recovery preflight succeeds, the cluster payload verifies, and the factory receiver files match a supported firmware profile. The cluster uses the factory transport when selected. The Home tile decodes a bounded local copy of the CarPlay secondary map stream on IVI displayable 7006. When both destinations use CarPlay, they show the same phone-generated layout. Missing or stale presentations restore the native map Canvas.

The Home CarPlay choice is stored separately so USB94 rollback can read its existing map preferences.

The supervisor verifies the native map route and the factory encoder's UDP socket ownership before takeover and after handback. If the factory encoder restarts on a new port, restoration requires a newer factory process, the same UDP peer and a free original port. The handoff does not depend on the trace listener on port 54321.

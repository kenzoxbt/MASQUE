# Third-party notices

| Component | License | Source |
| --- | --- | --- |
| Aether core 2.5.4, pinned commit `84b2eb3c1a7d8f6135c5b1d40bb71baa0ecfaa6c`, Tor feature enabled | AGPL-3.0 | https://github.com/patterniha/Aether |
| Psiphon Tunnel Core client, built through the pinned Aether source tree | GPL-3.0 | https://github.com/Psiphon-Labs/psiphon-tunnel-core |
| Lyrebird pluggable transports, built through the pinned Aether source tree | BSD-3-Clause and component licenses | https://gitlab.torproject.org/tpo/anti-censorship/pluggable-transports/lyrebird |
| Xray core through AndroidLibXrayLite, pinned commit `f81c7f006959b1f4c5e7745d9b1fffe82ef5a099` | MPL-2.0 | https://github.com/patterniha/AndroidLibXrayLite and https://github.com/XTLS/Xray-core |
| hev-socks5-tunnel 2.9.3 | MIT | https://github.com/heiher/hev-socks5-tunnel |
| AndroidX, Jetpack Compose, Kotlin, kotlinx.coroutines | Apache-2.0 | https://developer.android.com and https://kotlinlang.org |

`native/build-aether.sh`, the ClientHello fingerprints, the address and range parsing, the setting checks and the way the core is given its options and its WARP keys are adapted from PattNG (GPL-3.0, https://github.com/patterniha/PattNG).

Transitive Rust, Go, BoringSSL, gomobile, and native dependencies retain their own licenses. Release builds must keep the pinned upstream commits and build scripts available with the corresponding source.

The names and logos of the components above belong to their projects. MASQUE is an independent client and is not an official product of any of them.

# MASQUE

A small Android client that builds Aether tunnel configurations and connects with a single tap.

- One Start / Stop button on the main screen.
- A hamburger menu with **Protocol Settings**, **WARP Keys** and **About**.
- Per-config settings, as in PattNG: remarks; protocol (MASQUE, WireGuard, WARP-in-WARP, MASQUE-in-MASQUE, WireGuard over MASQUE / Gool); a fixed gateway address and port, or an outer and inner hop for the two-hop protocols; MASQUE transport (HTTP/3 or HTTP/2), MASQUE SNI, Fragment ClientHello (HTTP/2), Encrypted ClientHello (DNS and domain) and TLS fingerprint (Chrome, Chrome 120, Firefox, Python, Go); scan mode, obfuscation, IP version, DNS, upstream SOCKS5/HTTP proxy, Tor exit, block/direct routing rules (domains, IP/CIDR, ports and keywords), and an exit-country rule with the **Foreign Country IP** switch (`!IR`).
- **Scan** button in the editor: runs the core's scan for up to ten minutes and writes the gateway it found into the address fields. Leave them empty to scan on every connect instead.
- **WARP Keys** page: registers new WARP keys with the calls to the WARP API sent to another address, given another server name, fragmented, or hidden with Encrypted ClientHello.
- An orange protocol tag under each config name and a Test button that reports whether the config works and its ping.

## How it works

The Aether core runs as a child process and serves a local SOCKS5 listener on `127.0.0.1:10819`. When Tor exit is enabled, the app forwards device traffic to the separate Tor SOCKS5 listener on `127.0.0.1:10820`. Tor carries TCP only; UDP/QUIC and UDP-based DNS may not work in this mode:

```
aether --bind 127.0.0.1:10819 --protocol wg --scan balanced --ip v4 --quick-reconnect
```

hev-socks5-tunnel moves the packets of the Android VPN interface to that listener. The app is excluded from the VPN, so the core's own connections leave directly.

## Build

The manually dispatched workflow in `.github/workflows/build.yml` builds Aether 2.5.4 from the pinned patterniha/Aether commit with the Tor feature enabled, plus Psiphon, Lyrebird, Xray/AndroidLibXrayLite, and hev-socks5-tunnel 2.9.3. It builds and signs exactly four ABI-specific APKs (`armeabi-v7a`, `arm64-v8a`, `x86`, and `x86_64`) and publishes only those APKs to a GitHub Release. No universal APK is generated and no Actions artifacts are used.

The Android application ID is `kenzo.xbt.masque`. It is a clean identity and does not upgrade or inherit data from builds that used another application ID.

Repository secrets required for the signed release:

| Secret | Content |
| --- | --- |
| `KEYSTORE_BASE64` | the keystore file, base64 encoded |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

Run it manually from **Actions → Build and release → Run workflow** on `main`. The release tag is `v` plus `versionName` from `app/build.gradle.kts`.

## License

AGPL-3.0, see `LICENSE`. Third-party components are listed in `THIRD_PARTY_NOTICES.md`.

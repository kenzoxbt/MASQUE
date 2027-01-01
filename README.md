# MASQUE

MASQUE is an Android VPN client built on the [Aether](https://github.com/patterniha/Aether) core. It is designed for restricted networks and connects with one tap, while keeping the important connection settings available when you need them.

**Download:** [Latest release](https://github.com/kenzoxbt/MASQUE/releases/latest)  
**Telegram:** [Release by KΞNZO](https://t.me/ReleasebyKENZO)

<p align="center">
  <img src="docs/screenshots/connecting.jpg" alt="MASQUE connecting" width="260">
  <img src="docs/screenshots/connected.jpg" alt="MASQUE connected" width="260">
</p>

## Editions

- **Normal** (`MASQUE_<version>_<abi>.apk`): only the MASQUE protocol (Automatic HTTP/2-first fallback, or forced HTTP/3 / HTTP/2), through Aether or Xray Core.
- **Full** (`MASQUE_<version>_Full_<abi>.apk`): all available Aether protocols — MASQUE HTTP/3 and HTTP/2, WireGuard/WARP, Gool (WireGuard over MASQUE), classic WARP-in-WARP, MASQUE-in-MASQUE, Handshake Via, Tor chain/reverse/only, Psiphon chain/reverse/only, and Cloudflare Zero Trust, with the related advanced options.

Both editions share the same application ID and signing key; install one or the other for your device ABI. The in-app updater always downloads the latest release in the same edition and ABI.

## Features

- MASQUE over HTTP/2 or HTTP/3 with configurable SNI and TLS fingerprint; Automatic transport tries HTTP/2, then HTTP/2 with Fragment+Fingerprint, then HTTP/3 (Full also falls back to WireGuard IPv6, Gool over HTTP/2 and a Psiphon chain), and only shows Connected after real download and upload pass, so a handshake that carries no traffic moves to the next mode instead of looking connected
- Full edition: WireGuard, WARP-in-WARP, MASQUE-in-MASQUE, and WireGuard over MASQUE
- Automatic gateway discovery or a fixed gateway address
- Scan modes, traffic obfuscation, IPv4/IPv6 selection, and custom DNS
- Routing rules by domain, IP/CIDR, port, and keyword
- Full edition: optional Tor and Psiphon exits and Cloudflare Zero Trust
- Upstream SOCKS5/HTTP proxy support
- WARP key registration and management
- Automatic recovery after network changes
- Local SOCKS5 proxy

## How it works

The Aether core runs as a child process and exposes a local SOCKS5 listener on `127.0.0.1:10819`. Android VPN traffic is forwarded to that listener with hev-socks5-tunnel. MASQUE excludes itself from the VPN so the core can reach the selected gateway directly.

Tor exit mode uses a separate local SOCKS5 listener on `127.0.0.1:10820`. Tor carries TCP only, so UDP/QUIC and UDP-based DNS may not work in that mode.

## Privacy and security

- No analytics, advertising, or tracking SDKs
- No account is required
- Configurations and WARP keys stay in the app's private storage
- Android backup is disabled for the app
- Traffic leaves through the gateway and optional exit services you select

Read [PRIVACY.md](PRIVACY.md) for the full privacy notes. Please review the configuration before connecting, especially when using third-party gateways, upstream proxies, Tor, or Psiphon.

## Build

The manually dispatched workflow in `.github/workflows/build.yml` builds the pinned Aether core and the required native components, then signs and publishes eight ABI-specific APKs (four Normal and four Full):

- `armeabi-v7a`
- `arm64-v8a`
- `x86`
- `x86_64`

No universal APK and no GitHub Actions artifacts are produced.

The Android application ID is `kenzo.xbt.masque`. It does not upgrade or inherit data from builds that used another application ID.

Signed releases require these repository secrets:

| Secret | Content |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

Run the workflow manually from **Actions → Build and release → Run workflow** on `main`. The release tag is `v` plus `versionName` from `app/build.gradle.kts`.

## Credits

- [Aether](https://github.com/patterniha/Aether) — tunnel core
- [PattNG](https://github.com/patterniha/PattNG) — configuration and integration reference
- Psiphon, Lyrebird, Xray/AndroidLibXrayLite, and hev-socks5-tunnel

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for component versions, licenses, and source links.

## License

MASQUE is free software under the [AGPL-3.0](LICENSE). It is an independent project and is not an official product of Aether, PattNG, Cloudflare, Psiphon, Tor, or Xray.

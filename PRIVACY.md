# MASQUE privacy policy

MASQUE is a local Android VPN client. It does not include analytics, advertising, or tracking SDKs.

Configurations, WARP identity files, and app settings are stored in the app's private Android storage. They are not uploaded by MASQUE to a developer-operated server. Android backup is disabled for the app.

When connected, device traffic selected by Android VPN rules is sent through the protocol and exit path chosen in the active configuration. Depending on that configuration, traffic may pass through Cloudflare WARP/MASQUE, WireGuard, Tor, Psiphon, Xray, an upstream proxy, or a combination of those services. Those network operators can observe connection metadata required to provide their service. Review their policies before use.

The app uses local loopback SOCKS5 listeners for its tunnel components. Other apps on the same device may be able to reach loopback ports while MASQUE is running.

DNS behavior depends on the active configuration and tunnel mode. The Android VPN interface supplies Cloudflare DNS addresses unless a future version exposes a separate VPN DNS setting.

Core status lines may be shown in the app for diagnostics. Do not share screenshots or logs that contain endpoints, proxy credentials, identity material, or other private configuration details.

MASQUE is free software under AGPL-3.0. Third-party components are listed in `THIRD_PARTY_NOTICES.md`.

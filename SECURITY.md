# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `2.1.x` (latest release) | Yes |
| `2.0.x` | Security fixes via upgrade to `2.1.x` |
| `< 2.0` | Unsupported |

## Reporting a Vulnerability

If you discover a security issue (especially involving USB accessory handling, TLS/certificate verification, OTA SHA-256 verification, or app window access):

1. Please report privately via GitHub Security Advisories on `Amnibro/Amni-Drive` or contact Amni-Scient directly rather than opening a public issue with exploit details.
2. Include device model, Android version, Amni-Drive version, and reproduction steps.
3. Allow reasonable time for a fix and coordinated release before public disclosure.

## Security & Privacy Notes

- **OTA Integrity:** Every APK update downloaded from `amni-scient.com` is verified against its published SHA-256 checksum before launching the Android package installer.
- **Log Scrubbing:** Crash and bug reports pass through the native Gold + Helium log scrubber (`helium/scrub.gold`) to redact emails, tokens, phone numbers, and IPs before leaving the device.
- The [USB-started window helper](docs/usb-app-windows.md) runs under Android shell. It listens on loopback and requires a token from the Drive content provider. The provider limits access to Drive itself, shell and root.
- Protected video plays only where its service allows it. The web player uses the standard Android WebView with its own identity and grants web pages protected playback only. Camera and microphone requests are refused. Drive respects `FLAG_SECURE` and Widevine. Web sign-ins stay on the phone and out of cloud backups.

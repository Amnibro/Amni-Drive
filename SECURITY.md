# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `2.1.x` (latest release) | Yes |
| `2.0.x` | Security fixes via upgrade to `2.1.x` |
| `< 2.0` | Unsupported |

## Reporting a Vulnerability

If you discover a security issue (especially involving USB accessory handling, TLS/certificate verification, OTA SHA-256 verification, or local network Amni Link / Dev Bridge ports):

1. Please report privately via GitHub Security Advisories on `Amnibro/Amni-Drive` or contact Amni-Scient directly rather than opening a public issue with exploit details.
2. Include device model, Android version, Amni-Drive version, and reproduction steps.
3. Allow reasonable time for a fix and coordinated release before public disclosure.

## Security & Privacy Notes

- **OTA Integrity:** Every APK update downloaded from `amni-scient.com` is verified against its published SHA-256 checksum before launching the Android package installer.
- **Log Scrubbing:** Crash and bug reports pass through the native Gold + Helium log scrubber (`helium/scrub.gold`) to redact emails, tokens, phone numbers, and IPs before leaving the device.
- **Local Network Services:** Amni Link (`17321`/`17322`) and the opt-in Dev Bridge (`7931`, bearer-token authenticated) are intended strictly for local networks; never expose them to the public internet.
- **DRM Compliance:** Amni-Drive does not bypass `FLAG_SECURE` or Widevine DRM. Streaming web playback uses standard Android WebView W3C EME (`RESOURCE_PROTECTED_MEDIA_ID`).

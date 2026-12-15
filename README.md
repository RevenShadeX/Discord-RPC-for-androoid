# RVNX RPC for Android

An Android Discord Rich Presence controller for the RVNX project.

## Project status

**Foundation / CI scaffold. The Discord RPC transport is not integrated yet.** The current APK is a buildable UI prototype, not a working Rich Presence client.

The intended integration is Discord Social SDK **1.10 or newer**, using its documented unauthenticated Android RPC transport. Discord's documentation says the Discord Android app must be installed and signed in, and the developer application must have a valid Application ID.

Official documentation:
- [Rich Presence without authentication](https://discord.com/developers/docs/social-sdk/development-guides/setting-rich-presence)
- [Social SDK release notes](https://discord.com/developers/docs/social-sdk/release_notes.html)

## Planned features

- Playing and Streaming activity types, where supported by the official SDK.
- Activity name, details, state, and supported artwork assets.
- Required start timestamp and optional end timestamp.
- Start / Stop controls.
- Foreground-service lifecycle and reconnect handling, subject to Android and Discord client limits.
- Local preset storage.
- Black and crimson RVNX interface.
- GitHub Actions debug APK builds.

## Requirements for the real RPC integration

1. A Discord application created in the [Discord Developer Portal](https://discord.com/developers/applications).
2. Its Application ID (not a bot token or user token).
3. The official Social SDK Android package/binaries for version 1.10 or newer, obtained through the Developer Portal where available.
4. The SDK's applicable license/terms and Android integration requirements.

Do **not** put Discord passwords, user tokens, OAuth client secrets, or private signing keys in this repository. The unauthenticated Rich Presence RPC path does not require an OAuth login or a user token. OAuth account linking is a separate feature and does not keep a Discord presence connection alive.

## Build an APK

Every push to `main`, pull request, or manual workflow run triggers the **Android APK** GitHub Actions workflow. It builds a debug APK and uploads it as an artifact named `rvnx-rpc-debug-apk`.

Open the repository's **Actions** tab, select a successful run, and download the artifact.

## Device target

Initial target: Android 12+ (including Samsung Galaxy M21). Android may still stop background work, and Discord may disconnect its RPC endpoint; the final app must report connection state honestly and attempt supported reconnection rather than promise permanent uptime.

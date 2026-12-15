# RVNX RPC for Android

An Android Discord Rich Presence configuration app for the RVNX project.

## Current status

The repository currently contains a **buildable UI prototype**. It saves separate Playing and Streaming presets locally. It does **not yet connect to Discord or publish an activity**.

The editor currently includes:
- Separate Application ID and title fields for Playing and Streaming profiles.
- Details, state, and supported clickable text URLs.
- Required start date/time and optional end date/time selectors.
- Large and small image asset keys/URLs, tooltips, and image click URLs.
- Up to two button labels and URLs per profile.
- Optional party ID and party size fields for Playing.
- Separate stream URL, platform, and channel fields for the Streaming profile.
- Local preset persistence.

## Discord protocol compatibility

The official Discord Social SDK supports unauthenticated Rich Presence RPC on Android starting with Social SDK 1.10, when the Discord Android app is installed and signed in and the developer application has a valid Application ID.

Official references:
- [Setting Rich Presence with the Social SDK](https://discord.com/developers/docs/social-sdk/development-guides/setting-rich-presence)
- [Social SDK Activity class](https://discord.com/developers/docs/social-sdk/classdiscordpp_1_1Activity.html)
- [Discord RPC SET_ACTIVITY](https://discord.com/developers/docs/topics/rpc#rpc-events-set-activity)

**Streaming is not guaranteed to be publishable through standard RPC.** The SDK exposes activity type enums, but Discord's RPC SET_ACTIVITY documentation lists Playing, Listening, Watching, and Competing as supported types, not Streaming. RVNX keeps Streaming as a separate configuration profile and must show a compatibility warning rather than falsely report success.

## Planned integration

1. Integrate the official Discord Social SDK Android package and documented unauthenticated RPC connection.
2. Validate the Application ID and map supported fields to SDK methods.
3. Add honest connection state, start/update/stop controls, and SDK error reporting.
4. Add Android foreground service and reconnection handling within Android and Discord lifecycle limits.
5. Verify actual display on Discord Android and other clients before claiming each field works.

No Discord password, user token, bot token, or OAuth client secret is required for the documented unauthenticated Rich Presence RPC path. OAuth account linking is separate and does not keep a Rich Presence connection alive.

## Build an APK

Every push to `main`, pull request, or manual workflow run triggers the **Android APK** GitHub Actions workflow. It builds a debug APK and uploads it as an artifact named `rvnx-rpc-debug-apk`.

Open the repository's **Actions** tab, select a successful run, and download the artifact.

## Device target

Initial target: Android 12+ (including Samsung Galaxy M21). Android may stop background work, and Discord may disconnect the RPC endpoint. The final app should attempt supported reconnection and display the real connection state, not promise permanent uptime.

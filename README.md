# RVNX RPC for Android

Android-only Discord Rich Presence controller for the RVNX project.

## What it does

- Publishes a **Playing** activity to the signed-in Discord Android app through Discord's official Social SDK Android RPC transport.
- Lets you set the Discord Application ID, activity name, details, state, timestamps, and image fields.
- Runs the RPC controller in a foreground service after you tap **Start Playing RPC**. Use **Stop RPC** to clear the activity and stop the service.
- Saves Playing and Streaming editor presets locally.
- Does not ask for Discord passwords, passkeys, user tokens, or bot tokens.

The Streaming editor is retained as a separate preset, but the current Android publisher only sends the supported **Playing** activity type. It will not falsely publish Streaming as Playing.

## Required official SDK

Discord added unauthenticated Android Rich Presence RPC in Social SDK 1.10. The Discord Android app must be installed and signed in on the same phone, and the activity must use a valid Application ID.

The SDK is proprietary and must be downloaded from your own Discord Developer Portal application. It is not included in this repository. The required file inside the C++ SDK archive is:

```
discord_social_sdk/lib/release/discord_partner_sdk.aar
```

The repository includes a range-download extractor so CI can retrieve only that AAR instead of downloading the entire SDK archive. This works only if Discord's temporary download URL supports HTTP byte-range requests.

### Configure the download secret once

1. In the Discord Developer Portal, open your application and go to **Discord Social SDK → Downloads**. Choose the C++ SDK package (version 1.10 or newer).
2. Start the download and obtain its final temporary direct download URL. If the button does not expose it, inspect the download request in your browser's Network panel and copy the final URL. Treat it as a temporary secret.
3. In this GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret**.
4. Set the secret name to `DISCORD_SDK_DOWNLOAD_URL` and paste the temporary URL as its value. Do not put the URL in source code, issues, or chat.
5. Open **Actions → Android APK → Run workflow**.

The workflow sends HTTP Range requests and extracts only the AAR member. It deliberately fails if the server does not support partial downloads; it will not silently download the full archive. If Discord's temporary URL expires, replace the secret with a fresh URL and run the workflow again.

The extracted AAR is kept out of Git and is not published separately. It is bundled only into the resulting app build.

## In-app Discord website

The RPC screen includes **Open Discord Web Session**, which opens the official Discord website in an Android WebView. The browser keeps ordinary website cookies and DOM storage so a user can stay signed in between visits. Navigation is restricted to HTTPS Discord domains; local file/content access and mixed content are disabled.

This browser uses the normal Android WebView user agent. It does not impersonate a PC client, extract account credentials, or create a Discord gateway connection. The WebView and the Social SDK RPC transport are separate: Android may suspend background web content, so this feature cannot guarantee that the Discord website stays connected or that the account remains Online after Discord's official app is closed. The Android Social SDK still publishes Rich Presence to the signed-in official Discord Android app.

## Build output

A successful manual workflow run creates a GitHub pre-release containing a direct `.apk` asset:

- Open the repository's **Releases** page.
- Select the newest **RVNX RPC APK build**.
- Download `app-debug.apk` directly. No artifact ZIP is required.

The APK is a debug-signed sideload build.

## Implementation notes

- Kotlin foreground service owns the RPC lifecycle and keeps the controller active when the app screen is closed.
- Native SDK calls and `discordpp::RunCallbacks()` are serialized on the service's worker thread.
- A hidden application-scoped host Activity registers with `DiscordSocialSdkInit.setEngineActivity`, so the RPC binding is not tied to the editor screen.
- If the official AAR is absent, the app reports that RPC is unavailable; it does not simulate a successful connection.
- Android can still terminate a foreground service under exceptional system conditions. Discord presence may also take time to disappear after a process or device shutdown.

## Official documentation

- [Discord Social SDK — Setting Rich Presence](https://discord.com/developers/docs/social-sdk/development-guides/setting-rich-presence)
- [Discord Social SDK — Android setup](https://discord.com/developers/docs/social-sdk/development-guides/account-linking-on-mobile#android-setup)
- [Discord Social SDK release notes](https://discord.com/developers/docs/social-sdk/release_notes.html)


<!-- CI trigger: build the latest Discord SDK APK. -->

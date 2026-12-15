# Discord Social SDK (Android RPC)

RVNX RPC uses Discord's official Android RPC transport through the Discord Social SDK.
The integration is deliberately optional so the app can still build while the SDK package
is not present.

## Add the SDK

1. Open the Discord Developer Portal and download the Social SDK for your registered application.
2. Obtain the Android SDK package from Discord.
3. Place the supplied AAR at:

   `app/libs/discord_partner_sdk.aar`

4. Build the app again. Gradle detects the AAR, enables Prefab/CMake, and compiles
   `app/src/main/cpp/discordrpc/discord_bridge.cpp`.

The AAR is distributed by Discord for application developers. This repository does not
contain or redistribute Discord's proprietary SDK binaries.

## Runtime requirements

- Install the official Discord Android app and sign in normally.
- Use the Application ID registered for your Discord application.
- The Android RPC path does not ask this app to collect a Discord password, passkey,
  browser token, or user token.

## Current implementation scope

The native bridge currently implements initialization, Playing presence updates,
timestamps, image fields, clearing presence, and SDK callback delivery. Buttons,
click-through URLs, party secrets, and other advanced activity fields are not yet wired
to the Android SDK bridge. Streaming is kept as a separate editor profile and is not
silently published as Playing.

Without the AAR, the app builds as an editor/prototype and reports that the SDK bridge
is unavailable. It must not report a successful Discord connection.

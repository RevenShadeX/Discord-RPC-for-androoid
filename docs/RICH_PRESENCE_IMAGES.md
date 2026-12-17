# Rich Presence image troubleshooting

RVNX RPC uses Discord's official Android Social SDK RPC transport. The Discord account remains signed in to the official Discord Android app; RVNX RPC does not need a Discord password, user token, or OAuth login to publish Rich Presence.

## Use the correct application

The **Application ID entered in RVNX RPC must be the same Discord Developer Portal application that owns the Rich Presence art assets**.

For example, if the activity uses Application ID `123456789012345678`, upload both images under that exact application:

1. Open the Discord Developer Portal.
2. Select the application whose ID is entered in RVNX RPC.
3. Open **Rich Presence → Art Assets**.
4. Upload the large and small images.
5. Give each image a short asset key and save it.
6. In RVNX RPC, enter the Application ID first, then tap **SELECT LARGE IMAGE ASSET** or **SELECT SMALL IMAGE ASSET**.
7. Select the exact key returned by Discord. Asset keys are normalized to lowercase.

The large and small image fields must contain the **asset key**, not the image's filename, a Discord message URL, or a Developer Portal URL.

## External image URLs

The image fields can also accept a publicly reachable direct HTTPS image URL when supported by Discord's Social SDK. Use the image URL in the large/small image field. The separate `Large image click URL` and `Small image click URL` fields are destinations opened when someone clicks the artwork; they are not image sources.

Prefer uploaded Art Assets for predictable results. A normal web page, Google Images result page, Discord message link, or private Drive link is not a direct image URL.

## If an image is still missing

- Confirm the RPC Application ID exactly matches the application where the image was uploaded.
- Re-open **Rich Presence → Art Assets** and confirm the upload was saved.
- Refresh the asset picker after entering the Application ID and choose the key again.
- Check spelling and capitalization; use the key shown by Discord (the picker displays lowercase keys).
- Allow time for Discord's asset cache to update after a new upload.
- Test with one large image first, then add the small image.
- Keep the official Discord Android app installed and signed in on the same device.

## Why an OAuth login is not the image fix

OAuth login identifies or authorizes a Discord user; it does not change which Developer Portal application owns an image key. The Android Social SDK's unauthenticated RPC transport is designed to publish presence to the signed-in Discord Android client. Adding a separate OAuth login screen will not repair an incorrect Application ID or missing asset key.

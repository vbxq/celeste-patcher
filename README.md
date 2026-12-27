# Celeste Patcher

Patches the Discord Android app to connect to [Celeste](https://celeste.gg) instead of Discord servers

## How it works

CelesteManager downloads the official Discord APK, embeds the CelesteXposed module via [LSPatch](https://github.com/LSPosed/LSPatch), and installs the patched app

At runtime, CelesteXposed hooks `okhttp3.HttpUrl`

| Original | Redirected to |
|----------|---------------|
| `discord.com` | `alpha.celeste.gg` |
| `gateway.discord.gg` | `alpha-gateway.celeste.gg` |
| `cdn.discordapp.com` | `cdn.celeste.gg` |
| `media.discordapp.net` | `media.celeste.gg` |
| `latency.discord.gg` | `latency.celeste.gg` |

The key file is [`NetworkRedirectModule.kt`](CelesteXposed/app/src/main/kotlin/gg/celeste/xposed/modules/NetworkRedirectModule.kt). It contains the `HttpUrl` constructor hook and the host mapping table.

## Install (prebuilt)

1. Download [CelesteManager.apk](https://github.com/vbxq/celeste-patcher/releases/latest/download/CelesteManager.apk)
2. Install and open CelesteManager
3. Tap **Install**
4. Open the newly installed app (requires two launches on first run)
5. Log in with your Celeste credentials

## Build from source

### Prerequisites

- JDK 21+
- Android SDK with `compileSdk 36` and `build-tools 36.0.0`
- A signing keystore (or create one, see below)

### 1. Clone

```bash
git clone https://github.com/vbxq/celeste-patcher.git
cd celeste-patcher
```

### 2. Create a signing keystore (first time only)

```bash
keytool -genkey -v -keystore celeste.jks -alias celeste \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass changeme -keypass changeme \
  -dname "CN=Celeste"
```

### 3. Build CelesteXposed

```bash
cd CelesteXposed
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleRelease
```

The APK is at `app/build/outputs/apk/release/app-release.apk`.

Sign it if your `build.gradle.kts` doesn't have a signing config:

```bash
$ANDROID_HOME/build-tools/36.0.0/zipalign -f 4 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
$ANDROID_HOME/build-tools/36.0.0/apksigner sign --ks ../celeste.jks --ks-pass pass:changeme --key-pass pass:changeme --ks-key-alias celeste aligned.apk
```

### 4. Host CelesteXposed.apk

CelesteManager downloads CelesteXposed at install time. Host the signed APK somewhere accessible and update the URL in:

- `CelesteManager/app/src/main/java/gg/celeste/manager/installer/step/download/DownloadVendettaStep.kt`
- `CelesteManager/app/src/main/java/gg/celeste/manager/domain/manager/DownloadManager.kt`

### 5. Build CelesteManager

```bash
cd CelesteManager
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleRelease
```

The signed APK is at `app/build/outputs/apk/release/app-release.apk`. Install it on your phone.

## Changing the target instance

Edit the `HOST_MAP` in `NetworkRedirectModule.kt`:

```kotlin
private val HOST_MAP = mapOf(
    "discord.com" to "your-instance.example.com",
    "gateway.discord.gg" to "gateway.your-instance.example.com",
    "cdn.discordapp.com" to "cdn.your-instance.example.com",
    "media.discordapp.net" to "media.your-instance.example.com",
)
```

Rebuild CelesteXposed and redeploy.

## Notifications

The app asks Google for this phone's address in the project its resources name. CelesteManager writes Celeste's project there when it is built with `CelesteManager/app/google-services.json`; without that file it builds as before and the app gets no notifications. The file is never committed. Only the installer holds it: `celeste.js` and `CelesteXposed.apk` do not change, so people need the new CelesteManager and one press on Reinstall.

After writing them the installer reads the six words again and stops if one is not ours. To try that on Discord's own file, for a new Discord version too:

```bash
curl -L -o base.apk https://tracker.vendetta.rocks/tracker/download/354012/base
cd CelesteManager && DISCORD_BASE_APK=$PWD/../base.apk ./gradlew testReleaseUnitTest
```

A phone without Google's services gets no address, so no notifications: the app works as before.

Making the project, once, in a browser:

1. Open https://console.firebase.google.com and sign in with the Google account that shall own it (not a personal one: whoever has it can write to every phone).
2. "Create a project", name it `celeste`, say no to Google Analytics, "Create". It is free, no card is asked.
3. On the project's page press the Android icon ("Add app").
4. "Android package name": `gg.celeste.app` exactly. Leave the other two fields empty. "Register app".
5. "Download google-services.json": **this is the first file to give us.** Then "Next" until the end; nothing else there is needed.
6. The gear beside "Project overview", "Project settings", tab "Cloud Messaging": "Firebase Cloud Messaging API (V1)" must say "Enabled". If not, the three dots beside it open the page with the "Enable" button.
7. Tab "Service accounts", button "Generate new private key", "Generate key".
8. The file that downloads (`celeste-...-firebase-adminsdk-....json`) is **the second file, and a secret**: with it anybody can send notifications to every phone. Hand it over as you do the other keys, never by chat or mail, then delete it from the downloads.
9. Before the public opening: https://console.cloud.google.com, "IAM & Admin", "Quotas", "Send requests per minute": 600 000 a minute is the start, a raise is asked there and takes days.

Somebody who changed the package name in CelesteManager's settings gets notifications all the same: Google checks the project, not the name (to be tried on a phone).

## When Discord updates

Discord 352+ ships R8-obfuscated (no `okhttp3.HttpUrl`, no `ReactActivity`, no named bundle loader class). CelesteXposed finds the launcher activity, the bundle loader and the HttpUrl constructor by shape instead of by name, and each module fails on its own without taking the others down.

CelesteManager only offers the newest Discord stable it was validated against (`DiscordVersion.Type.STABLE.maxValidatedVersionCode`, currently 354.12). After checking a newer build on a device, bump that value and `supportedVersionsAndroid` in `rain-src/scripts/build.mjs`.

To test against a local stack, root a test device and drop `files/pyoncord/celeste_target_override.json` in the app data dir, e.g. `{"alpha.celeste.gg": "http://10.0.2.2:5002", "alpha-gateway.celeste.gg": "http://10.0.2.2:5001"}`. Without that file nothing changes.

To confirm a build still redirects, watch logcat:

```bash
adb logcat -s Celeste
```

or just try logging in to your celeste account

## Credits

Fork of [KettuManager](https://github.com/C0C0B01/KettuManager) and [KettuXposed](https://codeberg.org/cocobo1/KettuXposed) by cocobo1.
Built on the work of [Vendetta](https://github.com/vendetta-mod) by maisymoe and [Bunny](https://github.com/pyoncord/Bunny) by pylixonly.

# CarLife Protocol SDK

[![CI](https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/hp8crn9vmd-code/CarLifeProtocolSDK)](https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK/releases/latest)
[![JitPack](https://jitpack.io/v/hp8crn9vmd-code/CarLifeProtocolSDK.svg)](https://jitpack.io/#hp8crn9vmd-code/CarLifeProtocolSDK)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)

Project an Android app's screen, audio and touch input to a CarLife head unit. The SDK is the phone side of the protocol, written in Kotlin from scratch. It needs no other projection app and no vendor SDK.

| Module | Artifact | What it is |
| --- | --- | --- |
| [`CarLife-Phone-Lib`](CarLife-Phone-Lib) | `carlife-engine` | Protocol engine for the JVM and Android: framing, handshake, authentication, encryption, video pacing, transports. |
| [`sdk`](sdk) | `carlife-sdk` | Android library (`carlife.phone.sdk`): discovery, routes, screen capture, session lifecycle with retries. Brings `carlife-engine`. |
| [`example`](example) | not published | A complete host app: consent, foreground service, capture, build-time key injection. |

## Features

- **Four routes:** USB accessory, USB debugging, wireless debugging (both through `adb reverse`) and native Wi-Fi with discovery.
- **Screen capture in one call:** `ScreenCapture` drives the platform AVC encoder from a `MediaProjection`, with optional playback audio. Apps that own their encoder use `ProjectionSession` instead.
- **Follows the head unit:** negotiated resolution and frame rate, bitrate ceilings, bandwidth-adaptive bitrate, key-frame requests, pause and resume.
- **Survives a drive:** link loss and timeouts are retried with capped exponential backoff (250 ms to 8 s). Every attempt opens fresh resources.
- **Touch and keys:** head-unit touches are mapped to your content with `touch.fit(...)`. A finger still down when the video stops gets a CANCEL.
- **Clear outcomes:** typed phases and reasons (`LOST`, `TIMEOUT`, `DENIED`, `REJECTED` and more), plus `diagnostics()` for support logs.
- **Quiet by default:** nothing is logged unless you pass a logger. Audio, video and position payloads are never logged.
- **R8-safe:** the minified example app passes the same emulator tests as the debug build, with no extra keep rules.

## Requirements

| | |
| --- | --- |
| Android | `minSdk 29` (Android 10), `compileSdk 35` |
| Toolchain | JDK 17+, Kotlin 2.1.x, JVM target 17 |
| Host app | A foreground service of type `mediaProjection` for screen capture, and the permissions of the routes it uses (see [Integration](docs/INTEGRATION.md#2-declare-what-the-host-app-needs)) |

## Installation

**JitPack** (no token needed):

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories { google(); mavenCentral(); maven("https://jitpack.io") }
}

// app/build.gradle.kts
dependencies {
    implementation("com.github.hp8crn9vmd-code.CarLifeProtocolSDK:carlife-sdk:v1.0.0")
}
```

**GitHub Packages:** `implementation("carlife.phone:carlife-sdk:1.0.0")`. GitHub requires a token with `read:packages`, even for public packages. See the [repository setup](docs/INTEGRATION.md#1-add-the-library).

**Manual:** each [release](https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK/releases/latest) attaches `carlife-sdk-<version>.aar`, `carlife-engine-<version>.jar` and `SHA256SUMS`. Put both files in `app/libs/` and add `org.jetbrains.kotlin:kotlin-stdlib:2.1.20`.

## Quick start

```kotlin
import carlife.phone.protocol.DeviceInfo
import carlife.phone.session.SessionConfig
import carlife.phone.sdk.*

val routes = Routes(SessionConfig(DeviceInfo(brand = "Acme", model = "Phone")))

// 1. Find head units and let the user pick one.
val discovery = AutoDiscovery(context, object : DiscoveryListener {
    override fun onUsb(accessory: UsbAccessory, permitted: Boolean) { offer(accessory, permitted) }
    override fun onWireless(target: WirelessTarget) { offer(target) }
}).start(wireless = true)

// 2. After Android granted access and the user consented to screen capture,
//    inside your foreground service of type mediaProjection:
val session = ScreenCapture(projection, densityDpi, playback = true)
    .start(routes.usb(usbManager, accessory), object : Listener {
        override fun onEvent(event: Event) { /* CONNECTING … PLAYING … CLOSED(reason) */ }
        override fun onTouch(touch: Touch) { touch.fit(contentWidth, contentHeight)?.let(::dispatch) }
    }, retries = 2)

// 3. Tear down.
discovery.close()
session.close()   // idempotent
```

Callbacks arrive on I/O threads: return quickly and post UI work to the main thread. The [example app](example) is a working version of these steps.

## Head-unit authentication

CarLife 2.0 head units (`2.0;<random>` challenge) need no key. Head units that use the RSA challenge need **your own authorized** RSA private key. No key ships with the SDK. Install it before the session starts:

```kotlin
HuAuth.configure(HuAuth.parsePrivateKey(pemOrBase64))   // PKCS#8 or PKCS#1, PEM or bare Base64
```

On a desktop JVM the key can also come from `CARLIFE_HU_AUTH_KEY` or the system property `carlife.huAuthKey`. The example app injects it at build time from `CARLIFE_HU_AUTH_KEY`, which CI fills from the repository secret `MY`. Anyone holding an APK can extract a bundled key, so fetch it from your own server when that matters. Never commit a key or log it. Without a key the RSA challenge goes unanswered and the head unit decides whether to continue.

## Documentation

- [Integration guide](docs/INTEGRATION.md): the steps from an empty app to a running projection.
- [SDK guide](sdk/README.md): routes, lifecycle, threading, retries and the full API contract.
- [Example app](example): consent, foreground service, capture and key injection.

## Quality

Every pull request and every push to `main` runs:

| Check | What it covers |
| --- | --- |
| Script build | Hash-locked dependencies, engine tests, Robolectric SDK tests, Python head-unit emulator tests |
| Gradle build | Engine tests, the AAR, the debug and R8-minified example APKs, and the published POMs (`tools/check-build.sh`) |
| Emulator, Android 10 (debug) and 15 (release, R8) | The example app driven by a head unit on the host: launch, touches, link loss, background, rotation, force stop, and screen capture with consent denied and granted |

Dependencies are fetched from a Maven Central mirror first, with retries, so a rate-limited Maven Central does not fail the build.

## Build from source

```sh
./gradlew :engine:test :sdk:assembleRelease :example:assembleDebug   # JDK 17+, Android SDK 35
./gradlew publishToMavenLocal
```

The hash-locked script build (Linux, JDK 21, Kotlin CLI 2.1.20, Python 3.10+):

```sh
python3 tools/dependency_cache.py
./sdk/build.sh && ./sdk/test.sh
(cd CarLife-Phone-Lib/tools/headunit-emulator && python3 -m pytest -q)
```

To run the emulator tests locally, start an emulator, then run `./gradlew :engine:jar :example:assembleDebug && tools/emulator/run.sh`.

## Releases

Raise `VERSION_NAME` in `gradle.properties` in a pull request. When it merges to `main` and `v<VERSION_NAME>` has no release yet, the publish workflow tests the code, publishes to GitHub Packages and creates the GitHub release, its tag and its assets. Pushing the tag `v<VERSION_NAME>` does the same.

## Limitations

- Android 10 (API 29) and later only.
- Physical head units, OEM authentication variants and vehicle displays still need a bench test before shipping.
- The debug routes rely on an `adb reverse` set up by an authorized host. The SDK never enables debugging or pairs ADB.

## License

[GPL-3.0](LICENSE). An app that ships this library must be distributed under GPL-3.0-compatible terms, including its source code. Attributions are in [sdk/NOTICE](sdk/NOTICE) and [sdk/licenses](sdk/licenses).

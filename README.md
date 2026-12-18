# CarLife Protocol SDK

A phone-side CarLife implementation for Android: a Kotlin/JVM protocol engine (`CarLife-Phone-Lib`, artifact `carlife-engine`) and an Android SDK (`sdk/`, package `carlife.phone.sdk`, artifact `carlife-sdk`) that projects an app's screen and audio to a CarLife head unit over USB, USB debugging, Wi-Fi debugging or native wireless.

* [Integration guide](docs/INTEGRATION.md): the order of steps from nothing to a running projection.
* [SDK guide](sdk/README.md): routes, authentication key, session lifecycle and the full API contract.
* [Example app](example): a complete integration with screen capture and build-time key injection.

## Use it

```kotlin
dependencies {
    implementation("carlife.phone:carlife-sdk:1.0.0")   // GitHub Packages; brings carlife-engine
}
```

JitPack needs no token: `maven("https://jitpack.io")` and `com.github.hp8crn9vmd-code.CarLifeProtocolSDK:carlife-sdk:v1.0.0`. Each release also attaches the AAR, the engine JAR and SHA256SUMS. See the [integration guide](docs/INTEGRATION.md#1-add-the-library).

## Build

```sh
./gradlew :engine:test :sdk:assembleRelease :example:assembleDebug   # JDK 17+, Android SDK 35
./gradlew publishToMavenLocal
```

The hash-locked script build runs the same engine tests plus the Robolectric SDK tests and the head-unit emulator tests (Linux, JDK 21, Kotlin CLI 2.1.20, Python 3.10+):

```sh
python3 tools/dependency_cache.py
./sdk/build.sh && ./sdk/test.sh
(cd CarLife-Phone-Lib/tools/headunit-emulator && python3 -m pytest -q)
```

CI runs both builds, checks the AAR, the POMs and the debug and R8-minified example APKs, and drives the example app on Android 10 and 15 emulators (`tools/emulator`): launch, touches, link loss, background, rotation, force stop, and screen capture with consent denied and granted.

## Authentication key

No key is bundled. Head units that use the RSA challenge need your own authorized RSA private key, supplied at run time with `HuAuth.configure(HuAuth.parsePrivateKey(text))`. The example app injects it at build time from the `CARLIFE_HU_AUTH_KEY` environment variable, which CI fills from the repository secret `MY`. Anyone holding such an APK can extract the key; fetch it from your own server if that matters. Never commit the key. See [the SDK guide](sdk/README.md#head-unit-authentication-key).

## Release

Raise `VERSION_NAME` in `gradle.properties` in a PR. When it is merged to main and `v<VERSION_NAME>` has no release yet, the publish workflow tests, publishes to GitHub Packages and creates the GitHub release and its tag. Pushing the tag `v<VERSION_NAME>` does the same.

## License

GPL-3.0, see [LICENSE](LICENSE). Attributions are in [sdk/NOTICE](sdk/NOTICE) and [sdk/licenses](sdk/licenses).

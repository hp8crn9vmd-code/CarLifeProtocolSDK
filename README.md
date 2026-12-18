# CarLife Protocol SDK

A phone-side CarLife implementation for Android: a Kotlin/JVM protocol engine (`CarLife-Phone-Lib`) and an Android SDK (`sdk/`, package `carlife.phone.sdk`) that projects an app's screen and audio to a CarLife head unit over USB, USB debugging, Wi-Fi debugging or native wireless.

* [Integration guide](docs/INTEGRATION.md): the order of steps from nothing to a running projection.
* [SDK guide](sdk/README.md): build, routes, authentication key, session lifecycle and the full API contract.

## Build

Linux, JDK 21, Kotlin CLI 2.1.20, Python 3.10+, curl and unzip.

```sh
python3 tools/dependency_cache.py   # hash-locked test and build dependencies
./sdk/build.sh                       # engine tests, then sdk/build/carlifepro.aar
./sdk/test.sh                        # SDK tests (Robolectric)
(cd CarLife-Phone-Lib/tools/headunit-emulator && python3 -m pytest -q)
```

## Authentication key

No key is bundled. Head units that use the RSA challenge need your own authorized RSA private key, supplied at run time with `HuAuth.configure(...)` or through the `CARLIFE_HU_AUTH_KEY` environment variable. CI reads it from the repository secret `My`. Never commit the key. See [the SDK guide](sdk/README.md#head-unit-authentication-key).

## License

GPL-3.0, see [LICENSE](LICENSE). Attributions are in [sdk/NOTICE](sdk/NOTICE) and [sdk/licenses](sdk/licenses).

# Personal complete build (local, not public CI)

The public repository contains no proprietary converter binary. The ordinary
GitHub Actions artifact is diagnostic. The personal build uses the original
Fere Fit 5.6.74 ZIP provided by the owner, as a local build input. No manual
library installation is needed on the Android phone.

Prerequisites: JDK 17, Gradle 8.9, Android SDK 35, build-tools 35.0.0,
NDK 27.2.12479018, Rust and cargo-ndk (`cargo install cargo-ndk --locked`).
Run from a trusted checkout of device/wat-101:

```sh
bash scripts/build_personal.sh /absolute/path/to/Fere_fit_V_5.6.74.apk_Decompiler.com.zip
```

Gradle reads only two entries from the original ZIP into a generated build
directory, verifies their SHA-256 against the original 5.6.74 files, and
restricts the personal APK to arm64-v8a and armeabi-v7a. The verification task
checks that both the Rust core and Jieli converter exist for each ABI, checks
the original converter bytes, and copies the signed debug APK to
dist/Fit-WAT101-personal.apk. Without an input ZIP the public diagnostic build
continues to work, but photo conversion is unavailable. Do not publish the
personal APK or ZIP to the public repository. This checks packaging, not
native runtime correctness or watch hardware behavior.

Direct HTTPS import remains supported; the automatic authenticated catalog
and ambiguous multi-session GPS association are still incomplete.

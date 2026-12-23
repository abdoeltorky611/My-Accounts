# My Accounts 2 (native)

Kotlin + Jetpack Compose. No WebView, no internet permission, data encrypted on the device.
Installs next to the old app (`com.abdo.myaccounts.app`).

Move data: old app > backup as file, new app > Settings > restore from file.

Build: push to the `native` branch; GitHub Actions builds, tests on an emulator and
publishes the `native-beta` release. Signing uses the `KEYSTORE_B64` / `KEYSTORE_PASSWORD` secrets.

## Not ported yet from the web app
Sounds, animated background icons, card designer and custom themes, fonts, stacked deck
layout, English UI, pattern/password lock.

# Contributing

[Overdub for Android](README.md)

You need JDK 21 and Android SDK 37.1, with its path in `ANDROID_HOME`. The component library must lie next to the project:

```sh
git clone https://github.com/0xDEADCA7/Bitrix-UI-Compose
```

```sh
./gradlew assembleDebug             # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest test    # checks without the network
./gradlew :app:testDebugUnitTest --tests '*LiveTest*' -Plive=<link>   # real YouTube and Yandex
```

A release is signed with a key from the variables `OVERDUB_KEY`, the path to it, and `OVERDUB_KEY_PASSWORD`. Without them `assembleRelease` makes an unsigned APK.

[ARCHITECTURE.md](ARCHITECTURE.md) explains how it all works, and [AGENTS.md](AGENTS.md) lists the rules of the project.

# Rules for AI agents

- [ARCHITECTURE.md](ARCHITECTURE.md) describes the modules. `translation` and `youtube` must stay free of Android classes, `playback` must not know about sites.
- The desktop version is the model for behavior and texts. Check it before inventing something.
- Texts in the code are in Russian and go through `tr("…")`, values take the places of `{}`. English ones are in `words/src/main/kotlin/English.kt`, and `WordsTest` fails if one is missing. Lists and enums are created once, so translate their texts where they are shown.
- Build screens from [Bitrix UI Compose](https://github.com/0xDEADCA7/Bitrix-UI-Compose). If a component is missing, add it there instead of drawing it here.
- Change `State` only in `Engine`, `Cinema` and `Updater`, on the main thread. Every network request goes through `Network.http`, otherwise it would bypass the proxy.
- `Yandex.kt` repeats `yandex.rs` of the desktop version. `YandexTest` compares the bytes of a request.
- YouTube is fast only when asked for parts (`PART` in `Download.kt`). Some of its addresses serve only the beginning and then answer 403, so `YouTube.open` checks them and takes new ones.
- Before a commit run `./gradlew testDebugUnitTest test assembleDebug lintDebug`, then look at the pictures in `app/build/screens`. After changes in `youtube` or `translation` also run `LiveTest`.
- A release: raise `versionName` in `app/build.gradle.kts`, describe it in `CHANGELOG.md`, push a tag like `v1.2.3`. GitHub builds and signs it. Push a tag only when the user asks.
- The signing key is not in the project and must never get here. With another key the installed apps could not update.
- Commits and docs are in English, Conventional Commits, one type per commit. Comments in the code are in Russian, short and about the reasons.
- Never print stream addresses of YouTube: they contain the IP address of the user. Never print the token.
- Do not play sound through the speaker of the user's phone. Turn the volume down before a check and return it afterwards.
- Keep file paths short: the limit on Windows is 260 characters.

# Overdub for Android

[На русском](README.ru.md)

[Overdub](https://github.com/0xDEADCA7/Overdub) on a phone. Paste a YouTube link or pick a file, Yandex dubs it, and you watch it right in the app.

**[Download the APK](https://github.com/0xDEADCA7/Overdub-Android/releases/latest/download/overdub.apk)** for Android 8 or newer. Android will ask you to allow installing apps from your browser, later versions install from the settings of the app.

## Features

- **YouTube and your files.** Single videos, playlists of up to 200 videos, links and files shared from other apps, video and audio stored on the phone.
- **A queue in the background.** The app keeps translating while it is minimized and notifies you when a video is ready. The queue survives a restart.
- **The original stays audible.** It gets quieter on its own while the translation speaks, and every volume has its own slider.
- **Works as a podcast.** Turn the screen off and keep listening, with controls on the lock screen and on headphones. Or watch in a small window over other apps.
- **A real player.** Translated subtitles, speed, full screen, double taps to seek, the place where you stopped and autoplay of the next video.
- **Downloads.** Saves the video with the mixed sound, subtitles are put next to it.
- **History, lively voices and a proxy**, the same as on a computer, and a hosting of your own.

## Privacy

When Yandex cannot open a video by its link, and always for your own files, the sound is uploaded to a temporary public hosting, usually for an hour. Anyone who has the link can listen to it during that time. **Do not send private recordings.** You can choose your own hosting instead: an address that takes a file from a form and answers with a direct link. Form fields go after it, for example `https://litterbox.catbox.moe/resources/internals/api.php reqtype=fileupload time=1h fileToUpload`.

Files shared from other apps are copied into the app until you remove them from the history. Once a day the app asks GitHub for a new version, this can be turned off.

The history, the settings and the Yandex sign-in stay on the phone. The sign-in and the proxy address are encrypted with a key from the Android keystore.

## Build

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

[ARCHITECTURE.md](ARCHITECTURE.md) explains how it all works.

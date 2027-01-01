# Architecture

Six Gradle modules, one per task. An arrow means "knows about".

```mermaid
flowchart TD
    app[app: screens, queue, background work] --> playback[playback: player, mixing, saving]
    app --> storage[storage: settings, queue, history, secrets]
    app --> translation[translation: Yandex, hostings, subtitles, sign-in]
    app --> youtube[youtube: videos, playlists, downloads]
    storage --> translation
    translation --> words[words: texts in two languages]
    youtube --> words
    playback --> words
```

| Module | Does | Does not know |
| --- | --- | --- |
| `app` | Decides what happens next and draws it with [Bitrix UI Compose](https://github.com/0xDEADCA7/Bitrix-UI-Compose) | The protocols of the sites |
| `translation` | The Yandex protocol, waiting, uploading the sound, subtitles, sign-in | Android, it is plain Kotlin |
| `words` | The language of the app and the English dictionary | Everything else, it is plain Kotlin |
| `youtube` | Titles, stream addresses, playlists, downloading in parts | Android and the translation |
| `playback` | Plays a video with a voice over it, extracts and mixes sound into files | Where the video and the voice came from |
| `storage` | Reads and writes JSON files, encrypts secrets | Screens and the network |

Sources lie right in `src/main/kotlin`, without folders for the common `app.overdub` package.

## Inside `app`

- `Engine` holds one `State` and changes it. It lives as long as the process, so the work goes on without a screen.
- `Work` does one job from start to end: translates a record or saves a finished one. It knows nothing about the queue.
- `Cinema` looks after the open player: the bookmark, fresh addresses and the next video.
- `Updater` looks for a new release on GitHub and hands it to Android.
- `Shared` keeps copies of files from other apps.
- `WorkService` keeps the process alive while `Engine` is busy, `PlayService` while a video plays. There is no logic in them.
- `Network` is the only HTTP client, so the proxy applies to every request, the player included.
- `ui` draws `State` and passes taps to `Engine`.

## From a link to a dubbed video

1. `YouTube.open` finds the video and takes the H.264 picture and the AAC sound.
2. `Translator.voice` asks Yandex to translate the page. If Yandex refuses, or there is only a file, the sound goes to a hosting and Yandex gets a link to it.
3. `VoiceTrack` unpacks the voice into a file. Listening can start before it is finished.
4. `DubPlayer` plays the video, and `MixingProcessor` adds the voice to its sound.
5. Saving uses the same `Mixer` inside Media3 Transformer. The picture is copied as it is.

## Decisions

**One player, not two.** Two players would have to be aligned all the time. Here the voice is taken by the position of the video, so seeking, pauses and speed cannot pull them apart.

**No picture in the background.** The player drops the video track when the app is out of sight: nothing is downloaded or decoded for it. The previous player stays until the next one is ready, because without a media session Android would stop the app between two videos.

**Shared files are copied.** Android gives access to them only for a while, and the queue and the history live longer.

**The signature protects updates.** Android installs an update only if it is signed with the same key, so the app does not check the file itself.

**Addresses are short-lived.** Yandex signs a voice for two hours, and YouTube ties its addresses to the current connection. An old record asks for the translation again, a changed network only needs new YouTube addresses.

**The history is a JSON file.** A few hundred records do not need a database.

**Subtitles lie in separate files**, so that the history stays small.

## What is different from the desktop version

- Only YouTube links open: yt-dlp does not run on Android.
- A file is watched at once and saved on request, like a link. The desktop version always makes a file.
- An update needs a tap: Android does not let an app replace itself silently.
- The list of hostings can be edited. It is kept in `Vault`, because a hosting may need a key. Everything else refers to a hosting by its `id`.
- The unpacked voice takes about 300 MB per hour of video while the player is open.
- The Yandex protocol exists here and in `yandex.rs`. When Yandex changes something, both need a fix.
- The interface is only in Russian. The texts lie in the code and have to move to resources before a second language.

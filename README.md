<div align="center">

<img alt="" src="docs/logo.png" width="88">

# Overdub for Android

**Watch any YouTube video with a voice-over in your language**

Paste a link or pick a file, and in a few minutes the video speaks a language you understand.

<a href="https://github.com/0xDEADCA7/Overdub-Android/releases/latest/download/overdub.apk"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/en-download-dark.png"><img alt="Download for Android" src="docs/en-download.png" height="48"></picture></a>
&nbsp;
<a href="https://github.com/0xDEADCA7/Overdub"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/en-windows-dark.png"><img alt="Windows version" src="docs/en-windows.png" height="48"></picture></a>

Free &nbsp;·&nbsp; Android 8 and newer &nbsp;·&nbsp; Interface in Russian

<strong>English</strong> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a>

</div>

<br>

<table>
  <tr>
    <td width="33%"><img alt="Main screen with a place for files, a link field and translation settings" src="docs/main.png"></td>
    <td width="33%"><img alt="Queue with two finished videos, a third one in progress and a fourth one waiting" src="docs/queue.png"></td>
    <td width="33%"><img alt="Player with subtitles and separate volume for the original and the translation" src="docs/player.png"></td>
  </tr>
  <tr>
    <td align="center"><strong>1. Add a video</strong><br>A link or a file on your phone</td>
    <td align="center"><strong>2. Wait a little</strong><br>Several can run at once</td>
    <td align="center"><strong>3. Watch</strong><br>Right here, or download it</td>
  </tr>
</table>

## What it does

- **Takes links and files.** YouTube videos, plus video and audio stored on the phone. You can also share them to Overdub from other apps.
- **Keeps the original voice.** It stays in the background and gets quieter by itself while the translation speaks. You choose how quiet.
- **Translates in bulk.** Paste a YouTube playlist, and Overdub queues up to 200 videos. They are translated while the app is minimized, and a notification tells you when one is ready.
- **Plays with the screen off.** Listen to a video like a podcast, with controls on the lock screen and on headphones.
- **Stays on top of other apps.** Minimize the app while watching, and the video goes on in a small window.
- **Remembers where you stopped.** A video continues from the same place, and the next one from the playlist plays after it.
- **Sounds natural.** Sign in to Yandex to get livelier voices for translation into Russian.
- **Saves videos.** The file already has the voice-over in it, and subtitles are put next to it.

It understands English, Russian, Chinese, Korean, Japanese, German, French, Spanish, Italian and Arabic. The voice-over is in Russian, English or Kazakh.

## Getting started

1. [Download the APK](https://github.com/0xDEADCA7/Overdub-Android/releases/latest/download/overdub.apk) on your phone and open it. Android will ask you to allow installing apps from your browser.
2. Paste a YouTube link or pick a file.
3. Press **Перевести** (Translate). The video appears in the queue, and you can minimize the app.

Later versions install from the settings of the app.

## A note on privacy

To translate a file from your phone, Overdub uploads its sound to a temporary public hosting, usually for an hour, and Yandex takes it from there. During that time anyone with the link can listen to it. The same happens to a YouTube video if Yandex cannot open it. **Do not use it for private recordings.**

Overdub collects no statistics. Your history and settings stay on your phone, and the Yandex sign-in is encrypted. Once a day the app asks GitHub for a new version, and you can turn this off.

## Questions

<details>
<summary><strong>The sound does not upload. What can I do?</strong></summary>

<br>

Some networks block or slow down file hostings. Open the settings, choose another one under **Хостинг** (Hosting) and retry the video. You can add your own hosting there too: paste a ready `curl` command or fill in the address, parameters, key and cookies.

</details>

<details>
<summary><strong>Yandex says there is no speech in the video</strong></summary>

<br>

This happens with music and very noisy recordings, and also when the wrong original language is chosen. Set **С языка** (From) to **Определить сам** (Detect), then add the video again.

</details>

<details>
<summary><strong>Why sign in to Yandex?</strong></summary>

<br>

Only for the lively voices. Everything else works without it. You enter the password on the Yandex website, and Overdub never sees it.

Overdub has no registration of its own at Yandex, so the sign-in page shows the name of another application. This is expected.

</details>

<details>
<summary><strong>Can it open other sites, like the Windows version?</strong></summary>

<br>

Not by link, only YouTube for now. If you have the video as a file, pick it or share it to Overdub.

</details>

<details>
<summary><strong>Translation has stopped working</strong></summary>

<br>

Yandex does the translation, and it offers no official way for other programs to use it. When it changes something, Overdub may break for a while. Check for a new version. If there is none, [report the problem](https://github.com/0xDEADCA7/Overdub-Android/issues/new).

</details>

<details>
<summary><strong>Are there any limits?</strong></summary>

<br>

One video can be up to 4 hours long. Up to five are translated at the same time.

</details>

## If you want more

- [How to build it](CONTRIBUTING.md)
- [How it works](ARCHITECTURE.md)
- [What is new](CHANGELOG.md)

The interface is built with [Bitrix UI Compose](https://github.com/0xDEADCA7/Bitrix-UI-Compose). The picture in the player is from [Tears of Steel](https://mango.blender.org) by the Blender Foundation, CC BY 3.0.

Overdub is an independent project and is not affiliated with Yandex. The code is under the [Apache 2.0 license](LICENSE). The ready-made APK includes NewPipeExtractor, so it is distributed under [GPLv3](licenses/GPL-3.0.txt). Third-party components are listed [separately](THIRD_PARTY_LICENSES.md).

[Română](README.md) · **English**

# Dinbox Reborn for Android phones

**Dinbox Reborn** is the **Dinbox** IPTV app for phones (version 5.1), fixed: an unofficial build that
uses the same account. The picture no longer stops at every interruption of the provider, favourites
stay on the phone, and the app updates itself.

It installs **next to** the official app, not over it. If you don't like it, uninstall it; the official app
stays as it was.

> **This is a beta.** It was tested on simulated phones (Android 11 and Android 16) with a simulated
> provider, and tried on a real phone. If something doesn't work on your phone, please open an
> [issue](https://github.com/tassadaru/Dinbox-Reborn-Android/issues) with the phone's model, its Android version and
> what you saw. Don't post account details there.

For a TV, Fire TV or Android TV there is [Dinbox Reborn for TV](https://github.com/tassadaru/Dinbox-Reborn).

<a name="install"></a>
## Install

1. Open this page **on the phone** and tap:
   [**⬇ Dinbox-Reborn-Android-5.1-fix13-beta2.apk**](https://github.com/tassadaru/Dinbox-Reborn-Android/releases/download/v5.1-fix13-beta2/Dinbox-Reborn-Android-5.1-fix13-beta2.apk) (52 MB)
2. Open the downloaded file. The first time, Android asks you to allow your browser to install apps:
   turn that on and go back.
3. Tap **Install**. Google Play Protect may ask whether you are sure, because the app doesn't come from Google Play.
4. Open **Dinbox Reborn** and log in with your Dinbox account.

**Updates:** when it starts, the app checks for a new version (betas too) and offers it. Login, settings and favourites
are kept. The first time, Android asks for permission to install updates.

**Uninstall:** like any app. The official app isn't affected.

<a name="what-it-adds"></a>
## What it adds

### Interruptions you don't see
* **The SD version stands in.** When the provider refuses an HD channel, the same channel in SD carries on at once, in the
  same picture. After 35 seconds Dinbox asks for HD again and goes back by itself.
* **Also when you open a channel during an interruption:** the SD version starts, with a short message.
* **Channels without an SD version collect a reserve** while you watch, by playing very slightly slower:

  | Channel | Reserve | How fast |
  |---|---|---|
  | HD with an SD version | about 20 s, from the start | normal speed |
  | 4K | 65 s, as far as memory allows | 3% slower |
  | Sport without an SD version | 32 s; 62 s when an interruption may be near | 3% slower |
  | Everything else | 65 s | 1% slower |

* **When the reserve runs out**, the last picture stays on screen with a message, and Dinbox asks for a fresh link every
  3 seconds for a minute.
* **A channel that isn't broadcasting:** a 10-second countdown, 6 times, then a clear message.
* **A picture that stands still** for 5 seconds although there is a reserve: the channel restarts by itself.

### Favourites and lists
* **Favourites stay on the phone**, even if the provider loses them or renumbers its channels. Those you set on the TV
  (through your account) appear here too.
* **Hold a channel** for the menu: play, add to or remove from favourites. In the favourites list you can also move channels and
  choose the order: as in the list, by name, newest first, or your own.
* **7 channels that were in no category** now have one: *AMC*, *Diva*, *Film Cafe*, *Film Cafe HD*,
  *FILMBOX+love&crime*, *DW HD ENG*, *Maria TV*.

### Player
* New player (Media3 1.11.1); Android's own player stays as a fallback.
* **The ⚙ on the picture:** sound, subtitles, quality (best on Wi-Fi, always the best, or data saver), picture size,
  small window.
* **Small window:** press Home, open the app switcher or go to another app, and the channel plays on in a corner. If you
  paused it, the small window stays away.
* **Sound when locked:** lock the phone and the channel plays on as sound. The lock screen shows the channel's name with
  pause and stop, and the picture returns when you unlock. Turn it off in ⚙: *Sound when locked*.
* **Landscape and portrait:** in landscape the picture fills the screen; in portrait Android's bars stay visible.

### Other
* **The app is in Romanian,** including the days and months of the TV programme. For English: the ☰ menu, then *Limba / Language*. If the phone is
  set to another language of the original app (Russian, Armenian, Spanish, Uzbek, Belarusian), that language stays.
* Updates from GitHub, with the checksum verified before installing.
* Removed from the original app: the advertising ID permissions, access to the phone's files, and the Yandex statistics service.

<a name="good-to-know"></a>
## Good to know
* **A little behind the real broadcast:** about 25 seconds on HD channels with an SD version, up to about 70 with a full reserve.
* **4K channels have no SD version.** An interruption before the reserve is full can stop the picture for up to a minute.
* **Language:** the names of channels, programmes and films come from the provider, and the calendar for choosing a day is Android's and follows the
  phone's language. The messages we added are in Romanian and English.
* **With the screen locked, a channel keeps using the internet,** as it does while you watch. After 10 minutes of pause it stops by itself.
* **Not on phones:** refresh-rate switching, surround passthrough and VLC, which are for TVs.
* The original app accepts Android 5 or newer. We tested on simulated Android 11 and 16;
  the small window from the app switcher and the sound when locked, on Android 16 only. This version was also tried on a real phone.

## Versions
| Version | Status | Download |
|---|---|---|
| **5.1-fix13-beta2** | beta, 27 Dec 2026 | [⬇ Dinbox-Reborn-Android-5.1-fix13-beta2.apk](https://github.com/tassadaru/Dinbox-Reborn-Android/releases/download/v5.1-fix13-beta2/Dinbox-Reborn-Android-5.1-fix13-beta2.apk) |

The SHA-256 checksum is in [`releases/SHA256SUMS`](releases/SHA256SUMS). Details are in the [CHANGELOG](CHANGELOG.md).

## Build it yourself
The sources are in `src/`. You need the original app and your own key: see [docs/BUILD.md](docs/BUILD.md).

## Disclaimer

Dinbox belongs to its maker. Dinbox Reborn is an unofficial modification for personal use, not
affiliated with or approved by the maker; you use it at your own risk. The app contains no account
data: everyone logs in with their own account.

# Changelog

Newest first. In plain words, also in Romanian: [README](README.md).

| Version | versionCode | Date | Status |
|---|---|---|---|
| 5.1-fix13-beta2 | 5010205 | 27 Dec 2026 | beta, first public version |
| 5.1-fix13-beta1 | 5010204 | 27 Dec 2026 | test build, not published |

## 5.1-fix13-beta2 (versionCode 5010205) - 27 Dec 2026 - beta

### Added
* **Small window from the app switcher:** the channel goes into the small window as soon as the switcher opens, and plays on. Before,
  only Home did this, and a phone that pauses the app when the switcher opens stopped the video. A paused video stays where it is.
* **Sound when locked** (`src/dinboxfix/PhoneService.java`): with the screen locked the channel plays on through a foreground media
  service, with its name, pause and stop on the lock screen. ⚙ has a switch. It ends 5 s after unlocking or after 10 minutes of pause.
* **Romanian** (`src/ro.json`): all 253 texts of the app, days and months. Romanian is the default, also on a phone set to English; a phone set to
  Russian, Armenian, Spanish, Uzbek or Belarusian keeps that language. The ☰ menu has the choice, Romanian or English.
* Out of sight without a small window, the video stops at once and the stream is closed after 30 s; it opens again on return.

### Fixed
* **Pause did not last** (also in the original app): the page never heard of it, so the video started again by itself.
* The page stayed full screen, without its list, when the phone was turned while the small window was up. Turning is now passed on
  directly instead of through a broadcast.
* The programme list could stay narrow or empty after the small window, unlocking or turning.
* A slow phone lost the picture for a moment and reconnected when leaving the small window.

### Changed
* Live channels report their position to the page once a second instead of four times (they have no time bar).

### Tested
* On a simulated phone with **Android 16**: app switcher, returning, another app over the small window, locking from the page
  and from the small window, pause, play and stop on the lock screen, unlocking, locking again within seconds, turning in between.
* Tried on a **real phone**: works well.
* Romanian on simulated Android 16: login, categories, channels, programme, search, profile, settings, menu; changing the language and back.
* Not confirmed separately yet: Romanian and the last build on a real phone, these changes on Android 11, and 4K, films and recordings on a real phone.

## 5.1-fix13-beta1 (versionCode 5010204) - 27 Dec 2026 - beta
Based on the original Dinbox phone app 5.1 (versionCode 5010200). "fix13" is the TV app's version whose fixes it carries.

### Added
* **Player** (`src/dinboxfix/PhonePlayer.java`): Media3 1.11.1 behind every player screen, Android's MediaPlayer as fallback;
  reconnect with a fresh link and the last picture kept; sound, subtitle, quality and picture-size menus; picture-in-picture.
* **Hidden interruptions** (`PhoneLive.java`, with the TV app's `ListBridge`, `Load` and `Sessions`): the SD version stands in inside
  the same player when an HD list is refused, while playing and while opening; reserves for channels without an SD
  version; a fresh link behind the playing picture; restart of a picture that stands still.
* **Lists** (`src/dfx.js`): favourites kept on the phone, their order, the hold menu, 7 channels without a category.
* **Self-update** (`PhoneUpdater.java`) from this repository's releases, betas included, SHA-256 checked.
* Own package `tv.dinboxtv.portal.reborn`, installs next to the original app.

### Fixed during the beta tests
* The first channel after starting was slowed down for a reserve even if it has an SD version.
* While the SD version stood in, 0.3 s of buffering already counted as a refusal and showed the "stream stopped" message.
* A list that became empty during playback ended in Android's own player and an error; it is now an interruption like any other.
* The programme list stayed as narrow as the small window after coming back from it.
* The programme list could stay empty after leaving the full screen (a list that never heard its size now measures itself).
* Android 11: the navigation buttons stayed invisible after turning the phone back to portrait.
* Android 11: opening the small window could restart the phone's whole screen (SurfaceFlinger crash in `setFrameRate`).

### Removed from the original
* Permissions: advertising ID and ad services, storage, install referrer. Components: Yandex Metrica service, its preload provider, the
  mobile ads start-up provider.

### Tested
* On simulated phones only, against a simulated provider. **Android 11:** login, lists, playback, refusals while playing and
  opening, empty streams, reserves, menus, rotation, small window, favourites after a restart and after the provider
  lost them, the whole self-update (a wrong checksum is refused). **Android 16:** login, playback, rotation, small window.
* Not tested yet: a real phone, real channels, 4K, films and recordings.

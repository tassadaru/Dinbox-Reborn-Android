# Building

You need:
* Linux, macOS or WSL with bash, Java 11+, Python 3, `curl`, `zip`, `unzip`.
* The original **Dinbox 5.1** phone app: `tv.dinboxtv.portal`, versionCode 5010200, SHA-256
  `03cf1b590dd8afb3e208144fe5e16f9a2a8f297323c7c10c0ae793f6ffa9ba29`. It is not in this repository.
* `android.jar` of API 30 or newer (part of an Android SDK platform).
* A signing key: `keytool -genkeypair -keystore my.jks -alias mykey -keyalg RSA -keysize 2048 -validity 10000`.
  Keep it private and back it up: updates must be signed with the same key.

```
KS_PASS=yourpass ANDROID_HOME=~/Android/Sdk scripts/build.sh Dinbox-5.1-original.apk my.jks mykey
```

The first run downloads apktool 2.10.0, uber-apk-signer 1.3.0 and dex-tools 2.4 into `tools/`. The script then checks the
original, decodes it, compiles `src/`, adds `media3/media3.dex`, applies `scripts/patch.py`, builds and signs.

| Folder | What it is |
|---|---|
| `src/dinboxfix` | our Java classes: player, interruptions, updater, menus |
| `src/com/brentvatne` | replaces react-native-video's view, same name and events |
| `src/dfx.js` | favourites and lists; put in front of the app's own `index.android.bundle` |
| `scripts/patch.py` | the changes to the app's code and manifest |
| `media3/media3.dex` | Media3 1.11.1 with Guava, changed by `media3-1.11.1-dinbox.diff`; how it is built: [build-media3.sh](https://github.com/tassadaru/Dinbox-Reborn/blob/main/scripts/build-media3.sh) in the TV app's repository |

## Tests

* `node tests/dfx-test.js` (lists and favourites, 33 cases).
* `javac -d /tmp/t src/dinboxfix/ListBridge.java src/dinboxfix/Sessions.java tests/*.java`, then `java -cp /tmp/t dinboxfix.ListBridgeTest`
  and `java -cp /tmp/t dinboxfix.SessionsTest`.
* `python3 tests/provider.py <folder>` is a small provider on port 8099 for an emulator (`adb reverse tcp:8099 tcp:8099`). In a test copy of
  the decoded app, replace the provider's address in `assets/index.android.bundle` with `http://127.0.0.1:8099/api`. The folder holds 6-second video
  pieces `hd/p000.ts` to `hd/p249.ts` and the same in `sd/`. While it runs: `/ctl?refuse=60` refuses HD for 60 s, `/ctl?empty=1` sends
  empty lists, `/ctl?fav=8,30` sets the provider's favourites.

## A release

1. Raise `VERSION_CODE` and `VERSION_NAME` in `scripts/build.sh`, build, and put the checksum in `releases/SHA256SUMS`.
2. The release text must contain `<!-- dinbox-reborn-update versionCode=N sha256=H -->`, and the file must be called
   `Dinbox-*.apk`: the app finds its updates by these.
3. Put the text in `docs/release-notes/<version>.md`, for example `5.1-fix13-beta2.md` for the tag `v5.1-fix13-beta2`.
4. Publish the release with its APK on GitHub (betas as pre-release), then run `scripts/Update-Release-Notes.bat` on Windows. It
   sets the title and text of every published release from those files, after checking that each APK fits its text. It
   needs the GitHub CLI (`winget install --id GitHub.cli`).

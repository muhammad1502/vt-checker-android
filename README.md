# Ninpo Scout

An Android app by Ninpo Inc. that adds **Check on VirusTotal** to the text-selection menu and the Share sheet. Select a link, domain, IP address or file hash in any app, choose Check on VirusTotal, and its VirusTotal report opens over the app you were in.

<p>
  <img src="docs/screenshots/home-light.png" width="240" alt="Home screen in light mode">
  <img src="docs/screenshots/home-dark.png" width="240" alt="Home screen in dark mode">
  <img src="docs/screenshots/search-results.png" width="240" alt="A defanged link typed into the search, listed cleaned up as a result to tap">
</p>

## Download

Get the latest APK from the [Releases page](../../releases) and open it on your phone; Android asks once to allow installs from the app you opened it with. Ninpo Scout needs Android 8.0 or later. What changed in each version is in the [changelog](CHANGELOG.md).

## What it does

- **Works from any app.** Long-press text, open the selection menu (⋮ on many phones), tap Check on VirusTotal. Sharing a link to the app works too, and so does long-pressing the app icon and tapping **Check copied text**.
- **Report over the app you're in.** In Chrome 107 and later the VirusTotal report opens as a resizable sheet with the app still visible above it; other browsers show it full screen. Closing it returns to where you were.
- **Finds what to check in messy text.** A sentence, a log line or an email header is fine: the app picks out links, domains, IPv4 and IPv6 addresses and MD5, SHA-1 and SHA-256 hashes. When there are several it asks which one; when there are none it says so instead of opening an empty search.
- **Warning signs before you check.** The app looks at a link on the phone and points out the tricks scam texts use: a brand name on someone else's site (`paypal.com.account-verify.top`), letters from other alphabets that look like ordinary ones, a hidden address after an `@`, a bare IP address, a shortened link, and endings scammers use a lot. They are hints; the VirusTotal report is the check.
- **Check a file.** Choose a file, or share one to the app, and it looks up the file's SHA-256 fingerprint. The file itself never leaves the phone. VirusTotal knows a file if someone has uploaded it before.
- **Scan a QR code.** Google Play services' scanner reads the code, and the app checks the link inside before you open it. The app has no camera permission; the scanner screen belongs to Play services.
- **Recent checks.** Open the search with nothing typed to see and recheck your last 20 checks. They stay on the phone, are never backed up, and can be removed one by one (long-press), cleared, or turned off with Keep history in the menu.
- **Shortcuts and a Quick Settings tile.** Long-press the app icon for Check copied text, Scan QR and Check file, or add the Check copied text tile to Quick Settings.
- **Reads defanged text.** `hxxps://evil[.]example[.]com`, `8.8.8[.]8` and `user[at]evil[.]com` are cleaned up before checking.
- **Search on the home screen.** The search bar opens into a full-screen search; paste or type, and each item found is listed, cleaned up, as a row to tap. The keyboard's Go key checks too. Clipboard text that a password manager marks as private is never pasted.
- **Opens reports sooner when it can.** While you're choosing from the list, reading the first-check notice or typing in the search, the app starts your browser in the background (Custom Tabs warm-up, which Chrome says can save up to 700 ms). It never pre-loads the VirusTotal page, because that would send the item before you tap.
- **Native Android design.** A large title that shrinks into the top bar as you scroll, grouped lists, the phone's own font, and the back gesture's preview of where it goes. The supported formats and the privacy notes open as pages; About is in the menu.
- **Motion that starts where you tap.** The search bar grows into the search, and a row grows into its page and shrinks back into the same row. The motion runs on springs tuned like Apple's, so it can be turned around halfway, and a back swipe pulls the page toward its row before you let go. With Android's "Remove animations" setting on, screens change without motion.
- **Light and dark mode.** It follows the phone by default; Theme in the menu switches between System default, Light and Dark, and the choice is remembered. Also large-text support, TalkBack labels and 48dp touch targets.

<p>
  <img src="docs/screenshots/choose-what-to-check.png" width="300" alt="Dialog listing a link, an IP address and a file hash to choose from">
  <img src="docs/screenshots/warning-signs.png" width="300" alt="Warning signs for a link that mentions USPS on another site and ends in .top">
  <img src="docs/screenshots/what-you-can-check.png" width="240" alt="The What you can check page listing links, domains, IP addresses, file hashes and defanged text">
</p>

## Privacy

The app has no account, no ads, no analytics and no permissions, including no internet permission. It opens VirusTotal's website in the user's browser (as a Custom Tab), sending only the item it found, never the rest of the selected text. To do that it looks up which browser is installed; that stays on the phone. Before the first check it explains that VirusTotal scans what it is asked about and shares it with the security community, as VirusTotal's [documentation](https://docs.virustotal.com/docs/searching) states.

Files are read on the phone to work out their SHA-256 fingerprint; only that fingerprint goes to VirusTotal. Recent checks are stored in the app's private storage and left out of Android backups and device transfers. The QR scanner is Google Play services' own screen, so Google's terms for Play services apply to it; the scanner library's network permissions are removed from the app, which still cannot connect to anything itself.

## How the VirusTotal link works

The app does not use VirusTotal's API. It opens the same address VirusTotal's own search box uses:

```
https://www.virustotal.com/gui/search?query=<percent-encoded item>
```

VirusTotal redirects that to the right report (`/gui/url/…`, `/gui/domain/…`, `/gui/ip-address/…`, `/gui/file/…`). Links typed without a scheme get `http://` added, which is what VirusTotal's own URL scanner does. Version 1.0 used `/gui/search/<item>` in the path, which VirusTotal now answers with "page does not exist" for full URLs. These behaviors were checked against virustotal.com in November 2026; if VirusTotal changes them, `VirusTotal.java` is the one place to update.

## Project layout

| Path | What it is |
|---|---|
| `app/src/main/java/com/ninpo/scout/IndicatorParser.java` | Finds and cleans up links, domains, IPs and hashes in text |
| `app/src/main/java/com/ninpo/scout/Tlds.java` | IANA top-level domain list, so `config.yaml` isn't mistaken for a domain (generated by `scripts/update_tlds.py`) |
| `app/src/main/java/com/ninpo/scout/VirusTotal.java` | Builds the VirusTotal address |
| `app/src/main/java/com/ninpo/scout/CheckActivity.java` | The text-selection and Share handler (no screen of its own) |
| `app/src/main/java/com/ninpo/scout/CheckFlow.java` | Choosing an item, the first-check notice, opening the Custom Tab |
| `app/src/main/java/com/ninpo/scout/BrowserWarmup.java` | Starts the browser early while the user decides |
| `app/src/main/java/com/ninpo/scout/MainActivity.java` | Home screen, search and the format and privacy pages |
| `app/src/main/java/com/ninpo/scout/Morph.java` | Grows a page out of the row that opened it, on an interruptible spring |
| `app/src/main/java/com/ninpo/scout/Springs.java` | Spring presets from Apple's formula (press, shake, rise) |
| `app/src/main/java/com/ninpo/scout/Rows.java` | Grouped list rows |
| `app/src/main/java/com/ninpo/scout/AboutSheet.java` | About: version, disclaimer, licenses |
| `app/src/main/java/com/ninpo/scout/Appearance.java`, `ScoutApp.java` | The System default / Light / Dark setting, saved and re-applied at launch |
| `app/src/main/res/values/colors.xml`, `values-night/colors.xml` | Light and dark color tokens |

The screens are built from Material 3 components (large top app bar, search bar and search view, segmented list rows) laid out with Apple's grouped-list conventions, in the system font and Ninpo's palette: Tech Blue `#2929FD`, Navy Blue `#000E29`, Steel Blue `#BCD7F7` and White. The app icon uses Ninpo's Tech Blue to Navy gradient. Springs use Apple's parameters (stiffness (2π/duration)², damping ratio 1 − bounce). `ContrastTest` checks WCAG 2.2 AA contrast for every text and surface pair in both themes.

## Building

Requires Android Studio (or JDK 17+ and the Android SDK with platform 36).

```
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # release APK, shrunk with R8 (sign it with Ninpo's key)
./gradlew bundleRelease          # App Bundle: the format Google Play requires for new apps
./gradlew testDebugUnitTest      # unit and Robolectric tests
./gradlew lintDebug              # Android lint
./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest'
                                 # renders screens to app/build/screenshots/
```

Every push to a branch runs the tests and lint and builds the app (`.github/workflows/build.yml`). Each run attaches a test APK: open the Actions tab, pick the run and download it under Artifacts.

The application ID is `com.ninpo.scout`. It can't change once the app is on Google Play. Version 1.0 was called VT Checker and used `com.example.vtchecker`, so phones with that build will show two apps until the old one is removed.

## Releasing a new version

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add a `## <version>` section at the top of [`CHANGELOG.md`](CHANGELOG.md). It becomes the release notes.
3. Tag the commit with the version and push the tag: `git tag 2.1 && git push origin 2.1`.

GitHub then tests and builds the app and publishes the release with the APK attached (`.github/workflows/release.yml`).

**Signing.** Add four repository secrets under Settings > Secrets and variables > Actions: `SIGNING_KEYSTORE_BASE64` (the keystore file encoded with `base64 -w0 release.jks` on Linux or `base64 -i release.jks` on macOS), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. With them, releases carry an APK signed with Ninpo's key, and the signed App Bundle for Google Play is kept with the workflow run. Without them, a release carries a test build signed with a temporary key and is marked as a pre-release; after adding the secrets, run the Release workflow again on the same tag from the Actions tab to replace it. Keep the keystore safe and backed up: Android only installs updates signed with the same key.

## Maintenance

- **New top-level domains.** `.github/workflows/update-tlds.yml` runs `scripts/update_tlds.py` on the 1st of each month and proposes an update when IANA's list changes. To get a pull request rather than an issue, tick Settings > Actions > General > "Allow GitHub Actions to create and approve pull requests". Checks don't start on their own for a pull request a workflow opened; approve them in the pull request.
- **Android Gradle Plugin 9.** The project stays on AGP 8.13 so it opens in current Android Studio releases without the AGP 9 migration. Moving to AGP 9 and compile SDK 37 is a separate step.

## Licenses

Material Symbols icons, AndroidX and Material Components (Apache 2.0). The full texts ship in the app under Open-source licenses.

Ninpo Scout is not affiliated with or endorsed by VirusTotal.

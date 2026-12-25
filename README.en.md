<p align="center">
  <img src="fastlane/metadata/android/en-US/images/featureGraphic.png" alt="CallGuard — Carrier CNAP Call Blocker" width="100%">
</p>

# CallGuard

[Русский](README.md) | **English** | [Setup guide](docs/setup-guide/README.en.md)

An open-source Android app that automatically rejects advertising and spam calls using the carrier's CNAP caller label. Calls from saved contacts, allowed organisations, and regular callers without a label ring as usual.

<p>
  <img src="docs/screenshots/en/shield.png" width="195" alt="Shield tab">
  <img src="docs/screenshots/en/settings.png" width="195" alt="Settings tab">
  <img src="docs/screenshots/en/calls.png" width="195" alt="Calls tab">
  <img src="docs/screenshots/en/about.png" width="195" alt="About tab">
</p>

## About the project

The project grew out of an everyday problem: repeated advertising calls from banks, retailers, and call centres. In Russia, since 1 September 2025, telecom operators have been required under [Federal Law No. 41-FZ of 1 April 2025](https://www.consultant.ru/document/cons_doc_LAW_502182/) (Article 46, point 9.1 of the Communications Law) to label calls from legal entities and sole traders. When a business calls, the incoming screen displays the carrier's label, such as «Т-Банк: реклама» or «Возможно, мошенники».

The carrier already solves the hardest part on its side and transmits the result over CNAP in the `callerDisplayName` field. Filtering no longer requires third-party number databases, paid subscriptions, or uploading your contacts to external servers: reading the operator label locally on the phone is enough to reject unwanted calls.

### Kazakhstan

A similar mechanism is being introduced in Kazakhstan. As reported by Tengrinews, incoming calls from unknown business numbers will display the organisation's name on screen, such as `ТОО МАГАЗИН "МАЙРА"` or `5-ПОЛИКЛИНИКА`, helping subscribers distinguish real companies from scammers. The amendments were adopted in mid-2026. Initially scheduled for autumn 2026, rollout was postponed to **Q1 2027** due to technical work across more than 70 operators.

We have already added a Kazakh interface and separate Kazakhstan organisation lists to CallGuard; filtering follows the same principle as for Russia. If you run into an issue, let us know via [GitHub Issues](https://github.com/copypastedusername/CallGuard/issues).

## How CallGuard differs from other blockers

Most open-source Android call blockers, including the popular [SpamBlocker](https://github.com/aj3423/SpamBlocker) with more than 2,000 GitHub stars, rely solely on the standard `CallScreeningService`. Android does not pass the carrier's CNAP label (`callerDisplayName`) into that service. When users asked about Caller ID support in [SpamBlocker #542](https://github.com/aj3423/SpamBlocker/issues/542#issuecomment-4182678248), the author replied:

> *"Android doesn't provide this information to this app, it's been reported to google: [#464035135](https://issuetracker.google.com/issues/464035135), [#496408103](https://issuetracker.google.com/issues/496408103). Consider give a '+1' to them, the caller ID will be supported once they are solved by google."*
>
> Source: [aj3423/SpamBlocker#542](https://github.com/aj3423/SpamBlocker/issues/542#issuecomment-4182678248)

For `CallScreeningService`, that is accurate. Rather than waiting for changes from Google, we read CNAP through `InCallService` using a single `MANAGE_ONGOING_CALLS` app-op, granted once via Shizuku or ADB without root and without replacing the default Phone app. In CallGuard, carrier-label filtering works today.

| Criterion | CallGuard | Standard open-source blockers (`CallScreeningService`) | Cloud caller-ID apps (Truecaller, Getcontact, etc.) |
|---|---|---|---|
| Reads carrier CNAP labels | **Yes** | No | No, own databases only |
| Keeps the default Phone app | **Yes** | Yes | Often ask to replace it |
| Privacy-friendly and local, no subscriptions | **Yes** | Yes | No, upload contacts to a shared database |
| Build without `INTERNET` permission | **Yes** (`fdroid`) | Varies | No |
| Built-in Russia & Kazakhstan lists | **Yes**, with block words «реклам» and «жарнама» | No | Partial |
| Works without root | **Yes** (Android 7–9, some 10–11, 12+) | Yes | Yes |
| Android 7–9 support | **Yes** (from 7.0) | Usually Android 10+ | Varies |

Cloud caller-ID apps such as Getcontact or Truecaller carry a serious drawback: they are neither privacy-friendly nor safe to use. As soon as you grant them access to your contacts, your entire address book is uploaded to the service's shared database. Anyone can then look up a number and see how contacts are saved on your phone, as well as how others have saved your number.

## Features

- Automatically rejects incoming calls with a CNAP operator label in roughly 0.25–0.4 seconds.
- Always lets saved contacts, allowed numbers, emergency calls, and regular calls without a label ring.
- Built-in allowed organisation lists separated for **Russia** and **Kazakhstan**: banks, carriers and ISPs, delivery services, government and healthcare institutions. Both regions can be enabled together.
- Priority block words that override the allowlist: if a label contains «реклам» or «жарнама», the call is rejected even when the organisation is on the allowed list.
- History of all marked calls in the Calls tab, where you can allow a number or organisation with a single tap.
- Optionally removes rejected calls from the system call log so your call history stays clean.
- Extra rules: allow a repeat call from the same number within 5 minutes, and allow numbers you called in the last 30 days.
- Temporary pause for 1, 3, or 8 hours from the app, status notification, Quick Settings tile, or home-screen shortcut.
- Russian, Kazakh, and English UI, plus light, dark, and system themes.
- First-run setup wizard for picking your region, protection level, and permissions; in the `github` build on Android 12 and newer, it downloads and launches the Shizuku installer directly (in the offline `fdroid` build, it opens the releases page in a browser).

## Installation and setup

1. Download `CallGuard.apk` from the [latest release](https://github.com/copypastedusername/CallGuard/releases/latest) and install it on your phone.
2. On first launch, a quick setup wizard walks you through choosing your language and region, protection level, and permissions. You can re-run it anytime from the Settings tab via **Open wizard**.

### Quick setup wizard

<p>
  <img src="docs/screenshots/en/setup-region.png" width="210" alt="Quick setup wizard: language and region">
  <img src="docs/screenshots/en/setup-shizuku.png" width="210" alt="Quick setup wizard: Shizuku setup step">
</p>

1. **Language and region.** Pick the UI language (Russian, қазақша, English) and enable built-in allowed organisation lists for Russia, Kazakhstan, or both at once.
2. **Protection level.** Choose between three presets: Balanced (lets contacts, unmarked calls, and organisations in your region ring, rejects ads and "Unmarked call" tags, and cleans blocked calls from the phone log), Relaxed (also allows "Unmarked call" tags, repeat calls within 5 minutes, and numbers you called in the last 30 days), and Strict (blocks every call with any label, including banks and delivery services; only saved contacts, unmarked calls, and emergency numbers ring).
3. **Access to call labels.** Shown on non-rooted devices when call access is not yet granted. On Android 12 and newer, the wizard checks Shizuku step by step: in the `github` build, **Download and install Shizuku** fetches the latest APK from GitHub Releases with progress and verifies the package and SHA-256 when provided (in `fdroid`, **Get Shizuku** opens the releases page in a browser). Step 2 already shows a **Developer options** button; once Shizuku is installed, **Open Shizuku** appears, and once running, tap **Use Shizuku** to grant `MANAGE_ONGOING_CALLS` and lift battery and background limits. Below it is a collapsible card with the ADB command for computer setup. On Android 7–11, the step opens notification access directly.
4. **Standard permissions.** Contacts, notifications, call history if needed, and battery optimisation exemption. On realme / OPPO / OnePlus, Xiaomi, Huawei / Honor, and vivo firmwares, an **Auto launch** item is also shown: after enabling the switch in system Settings, tap **Mark done**, and CallGuard verifies it automatically on the next reboot.

For the full illustrated walkthrough (enabling Developer options, Wireless debugging, and starting Shizuku), open the **[Setup guide](docs/setup-guide/README.en.md)**. A 6-step summary and link to that guide are also built into CallGuard via the **Setup help** button in the wizard (on the Android 12+ access step), Settings, and About tabs.

How the operator label is read depends on your Android version:

| Android version | How the label is read | Setup steps |
|---|---|---|
| 7–11 | From the incoming-call notification | Grant notification access: the required settings screen opens automatically. If you are on Android 10 or 11 and have root, it is better to tap **Use root**: notification-reading permissions alone are often insufficient on these versions because many firmwares omit the operator label from notifications. |
| 12 and newer | Via the `MANAGE_ONGOING_CALLS` system flag | In the `github` build, install [Shizuku](https://github.com/RikkaApps/Shizuku/releases/latest) directly from the setup wizard (in `fdroid`, open the release page in a browser) and start it using the [illustrated setup guide](docs/setup-guide/README.en.md), then tap **Use Shizuku** and approve the prompt. If your device is rooted, you can grant access directly via **Use root** without installing Shizuku. |

### How Shizuku and permissions work

On Android 12 and newer, a third-party app can read incoming call details through `InCallService` without replacing the default Phone app when granted the `MANAGE_ONGOING_CALLS` app-op. Wearable companion apps rely on the same mechanism.

No computer is required for setup: on first launch, Shizuku walks you through pairing over Wireless debugging. We do not request ongoing elevated privileges through Shizuku. First it runs the required call-label permission command, and if that succeeds, it adds three commands to lift Android battery and background restrictions:

```bash
appops set com.spamcallsblocker MANAGE_ONGOING_CALLS allow
dumpsys deviceidle whitelist +com.spamcallsblocker
appops set com.spamcallsblocker RUN_IN_BACKGROUND allow
appops set com.spamcallsblocker RUN_ANY_IN_BACKGROUND allow
```

From a computer over ADB, only the call-label command is required (the background flags are optional):

```bash
adb shell appops set com.spamcallsblocker MANAGE_ONGOING_CALLS allow
```

Android stores these flags at the system level, so Shizuku can be stopped or closed afterwards. The permissions survive reboots and CallGuard updates, and are only cleared if the app is uninstalled. OEM autostart switches on skins like ColorOS are guarded by vendor permissions (such as `oplus.permission.OPLUS_COMPONENT_SAFE`), so you enable them once manually in system Settings and can tap **Mark done** in CallGuard until the next reboot verifies it.

> On Android 7–11, reading the label from notifications depends on the firmware and default dialer. For instance, MIUI 12.5 omits the operator label from the notification, and ColorOS on realme phones omits the Decline button and skips notifications while the screen is locked. On Honor 6C Pro running Android 7 and on stock Android 11, notification-based interception works both unlocked and locked. If this method does not work on your Android 10 or 11 device, root setup resolves the issue.

We use Contacts access solely to avoid rejecting calls from saved numbers. Call history access is requested only when you enable "Allow numbers I called" or automatic call-log cleanup.

## Using with root (optional)

The primary setup targets regular non-rooted phones: on Android 12 and newer, one-time configuration through Shizuku is enough. On devices without root, root-related options stay hidden in the UI.

If you have root, we display the exact actions before running any privileged operation:

- **Use root.** On Android 12 and newer, runs the same `appops` command shown above. On Android 10 and 11, installs a minimal Magisk module (`callguard_system`) that places CallGuard in `priv-app` with `CONTROL_INCALL_EXPERIENCE` so it reads labels directly without relying on notifications. To revert, remove "CallGuard system app" in Magisk or uninstall CallGuard.
- **Also block the number on the phone** (disabled by default). Adds rejected numbers to Android's system block list (`BlockedNumberContract`), so the phone itself blocks unmarked calls and SMS from that number. If you later allow the number or organisation, or turn this setting off, all entries added by the app are removed automatically.

## Testing on physical devices

We tested the app on five physical smartphones. Testing covered 71 marked calls in sequence, an incoming call during an active conversation, call interception after force-stop, Doze mode, and locked-screen operation. On RMX2170, we verified the first two scenarios. Every marked call was rejected, while regular calls rang without delay.

| Device | Android | Access method | Average rejection time |
|---|---|---|---|
| realme RMX3852 | 16 | Shizuku | ~0.3 s |
| Honor 90 Lite | 15 | Shizuku | ~0.3 s |
| realme RMX2170 | 12 | Shizuku | ~0.25 s |
| Redmi Note 7 | 10 | Root | ~0.4 s |
| Honor 6C Pro | 7 | Call notification | ~0.4 s (up to 6 s right after force-stop) |

## Updates

The GitHub build checks releases twice a day. An update card appears on the main screen when the latest release version is higher than the installed version, or matches it with a different `CallGuard.apk` SHA-256 digest. Downgrades to an older version are never offered. Manual checks are available on the About tab, and your settings are preserved across updates.

In the `fdroid` build flavor, we disable the update module. It declares neither `INTERNET` nor `REQUEST_INSTALL_PACKAGES`.

## Building from source

Building requires JDK 17 or newer and the Android SDK, configured via `ANDROID_HOME` or `local.properties`.

```bash
./gradlew assembleGithubRelease   # build with GitHub Releases update check (use ./gradlew.bat on Windows)
./gradlew assembleFdroidRelease   # fully offline app, no INTERNET or REQUEST_INSTALL_PACKAGES
./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest   # run unit tests
```

Built APKs are written to `app/build/outputs/apk/github/release/` and `app/build/outputs/apk/fdroid/release/`. Without a signing config, unsigned APKs are produced. To sign releases, place `signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) in `~/.callguard/` or pass its path via `-Pcallguard.signing=<path>`.

## License

This project is licensed under [GNU GPL-3.0-or-later](LICENSE.md). You may freely use, modify, and distribute the app provided author attribution is kept and derivative works publish their source under the same license.

# CallGuard Setup Guide (Shizuku on Android 12 and newer)

[← Back to CallGuard](../../README.en.md) | [Русский](README.md) | [Қазақша](README.kk.md) | **English**

On Android 12 and newer, third-party apps cannot read the operator CNAP label during an incoming call without the `MANAGE_ONGOING_CALLS` system app-op. CallGuard can grant itself this permission without root and without a PC using the free, open-source app Shizuku.

## What you need

- A smartphone running Android 12 or newer.
- A Wi-Fi connection during setup (required by Android's Wireless debugging).
- Everything is done once. After granting the permission, Shizuku can be closed or stopped, and CallGuard keeps its access across reboots.

## Step 1. Install Shizuku from CallGuard

<p>
  <img src="images/en/01-install-shizuku.png" width="210" alt="CallGuard setup wizard Step 3: Download and install Shizuku">
  <img src="images/en/02-unknown-sources.png" width="210" alt="Android Install unknown apps screen for CallGuard">
</p>

1. Open CallGuard (the quick setup wizard opens automatically on first launch) and proceed to **Access to call labels**.
2. Under **1. Install Shizuku**, tap **Download and install Shizuku** (the `github` build downloads the latest official APK from [GitHub Releases](https://github.com/RikkaApps/Shizuku/releases/latest) and verifies the package and SHA-256 checksum when provided; in the offline `fdroid` build, the button is labelled **Get Shizuku** and opens the release page in your browser).
3. If Android asks for permission to install apps from this source, turn on **Allow from this source** and go back. The download starts automatically; when the Android install prompt appears, tap **Install**.

## Step 2. Enable Developer options

<p>
  <img src="images/en/03-build-number.png" width="210" alt="Android About phone screen showing Build number">
</p>

Developer options are only needed to access Wireless debugging. If **Developer options** is already unlocked on your device, skip straight to Step 3.

1. Open system **Settings → About phone**. If Developer options are not unlocked yet, tapping **Developer options** in CallGuard opens About phone; if they are already unlocked, it opens Developer options directly.
2. Find **Build number** and tap it **7 times in a row** until Android says "You are now a developer!" (enter your screen lock PIN/password if asked).

Where to find Build number on common OEM skins:

- **Stock Android / Pixel / Motorola:** About phone → Build number.
- **Samsung (One UI):** About phone → Software information → Build number.
- **Xiaomi / Redmi / POCO (MIUI / HyperOS):** About phone → tap OS version / MIUI version 7 times.
- **realme / OPPO / OnePlus:** About device → Version → Build number.
- **Honor / Huawei:** About phone → Build number.

## Step 3. Enable Wireless debugging and pair Shizuku

<p>
  <img src="images/en/04-wireless-debugging.png" width="210" alt="Wireless debugging enabled with Pair device with pairing code option">
  <img src="images/en/05-pairing-code.png" width="210" alt="Wi-Fi pairing code dialog showing a 6-digit code">
</p>

1. Make sure your phone is connected to Wi-Fi.
2. Return to CallGuard and tap **Open Shizuku** under step 2.
3. In Shizuku, tap **Pairing** (allow notifications if prompted so Shizuku can show the code input notification).
4. Open **Developer options** (via the button inside Shizuku or CallGuard), scroll down, and enable **Wireless debugging** (tap Allow when asked for the current Wi-Fi network).
5. Tap on **Wireless debugging** itself to open its settings page, then tap **Pair device with pairing code**. A 6-digit code appears on screen.
6. Leave the pairing code dialog open, swipe down the notification shade, look for Shizuku's **Pairing service found** notification, tap **Enter pairing code**, type the 6 digits, and send.

> On Xiaomi (MIUI / HyperOS), make sure notification style is set to Android (so the inline reply box appears in the notification shade) and enable **USB debugging (Security settings)** in Developer options.

## Step 4. Start Shizuku

<p>
  <img src="images/en/06-shizuku-running.png" width="210" alt="Shizuku main screen showing Shizuku is running">
</p>

1. Once pairing succeeds, return to **Shizuku**.
2. Under **Start via Wireless debugging**, tap **Start**.
3. Wait until the top card reads **Shizuku is running**.

## Step 5. Grant CallGuard access

<p>
  <img src="images/en/07-callguard-grant.png" width="210" alt="CallGuard wizard Step 3 with Shizuku installed and running">
  <img src="images/en/08-shizuku-allow.png" width="210" alt="Shizuku permission prompt for CallGuard">
  <img src="images/en/09-access-done.png" width="210" alt="CallGuard wizard Step 3 showing Call access granted">
</p>

1. Switch back to **CallGuard**. Steps 1 and 2 now show green checkmarks, and **Use Shizuku** is enabled under step 3.
2. Tap **Use Shizuku** and choose **Allow all the time** in the prompt.
3. A card titled **Call access** appears with a green checkmark and the status "Call access is already granted". Tap **Next**, grant Contacts, Notifications, and Call log permissions on the final step, exempt CallGuard from battery optimisation, and if your firmware (realme / OPPO / OnePlus, Xiaomi, Huawei / Honor, vivo) shows **Auto launch**, turn it on in Settings and tap **Mark done**. Then tap **Done**.

## Afterwards and alternatives

- **Can I close Shizuku afterwards?** Yes. CallGuard runs `appops set com.spamcallsblocker MANAGE_ONGOING_CALLS allow` once and lifts battery and background limits (`dumpsys deviceidle whitelist`, `RUN_IN_BACKGROUND`, `RUN_ANY_IN_BACKGROUND`). Android stores these flags permanently, so they stay active after stopping or closing Shizuku, rebooting the phone, and updating CallGuard. They are only cleared if CallGuard is uninstalled.
- **Have a computer nearby?** You can skip Shizuku completely and run one ADB command over USB debugging:
  ```bash
  adb shell appops set com.spamcallsblocker MANAGE_ONGOING_CALLS allow
  ```
- **On Android 7–11:** Shizuku is not needed. On non-rooted devices, the setup wizard prompts directly for call notification access instead of this step. If root is available, this step is skipped automatically, and you can grant direct root access from the main screen after finishing the wizard (useful on Android 10–11 where firmwares often strip the carrier label from notifications).

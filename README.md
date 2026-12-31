<div align="center">

<img src="app/src/main/res/drawable-nodpi/ikon.png" width="88" alt="">

# StikRemap for Android

**Broken controller button? Move it to another one.**<br>
A free Android app that fixes and tests game controllers. No root needed.

<a href="https://github.com/sandymind/stikremap-android/releases/latest/download/StikRemap.apk"><img src="https://img.shields.io/badge/Download-APK-3B82F6?style=for-the-badge" alt="Download the APK" height="40"></a>

Android 10+ (64-bit) · English and Indonesian

[Baca dalam Bahasa Indonesia](README.id.md) · [StikRemap for Windows](https://github.com/sandymind/stikremap)

<img src="docs/fix.png" width="270" alt="Fix buttons"> <img src="docs/test.png" width="270" alt="Test the result">

</div>

## What it does

- **Fix buttons.** For example, if LB is dead, a back button that sends L3 can become LB. Button combinations work too. It keeps working in the background while you play.
- **Test the result.** Every button, both sticks, circularity, vibration, and a stick drift check with advice.
- **Updates itself.** When a new version is out, press **Update now** and confirm.

On most controllers, games still see a single controller.

## Setup

Testing works right away. Fixing buttons needs a one-time setup, because Android doesn't let apps change buttons for other games.

1. Install the APK. Android may ask you to allow installs from your browser.
2. Turn on Developer options: open **About phone** and tap **Build number** 7 times.
3. In StikRemap press **Start setup**, open **Wireless debugging**, and turn it on. The phone must be on Wi-Fi.
4. Tap **Pair device with pairing code**, then type the 6-digit code in the StikRemap notification.
5. Go back to StikRemap, press **Record**, press the button that still works, choose the button games should receive, and press **Start**.

After that, just press **Start**. This setup needs Android 11 or newer. On Android 10, or if you prefer it, StikRemap can use [Shizuku](https://shizuku.rikka.app/) instead.

## Good to know

- Android may show **Can't verify app developer** when you install or update. See [what it means](#cant-verify-app-developer).
- Tested so far on one phone (Infinix GT 20 Pro, Android 16) with a GameSir T4 Pro over Bluetooth. Reports from other devices are welcome.
- Pressing Start again after a phone restart has not been tested yet. If it fails, turn on Wireless debugging and try again.
- PlayStation controllers may be listed twice, with the original one staying silent.
- If USB debugging is off, remapping may stop when Wi-Fi drops.
- Some online games may not allow remapped controllers. Check the rules of your game.
- The app uses the network only to reach Wireless debugging on the phone itself and to check GitHub for updates.

## "Can't verify app developer"

Google now checks whether an app comes from a developer who has registered their identity. StikRemap is **not registered yet**, so Android may show this message. It is about the developer's registration, not a virus scan result.

Google says the rule started on September 30, 2026 for some app stores in Brazil, Indonesia, Singapore, and Thailand, and [doesn't yet apply to apps downloaded directly](https://developer.android.com/developer-verification/guides/faq). We have still seen the message on one phone in Indonesia, and the update went through on a later try.

**First, make sure you have the real file.** Download only from this repository. Each [release](https://github.com/sandymind/stikremap-android/releases) lists the SHA-256 of the APK. Updates inside the app check it for you.

If Android blocks the installation, your options are:

1. **Don't install it.** If you are not comfortable with the warning, that is a fine choice.
2. **Allow it in Android's settings.** Open **Settings > System > Developer options**, turn on **Allow apps from unverified developers**, and follow the instructions. There is a one-time 24-hour wait, then you choose 7 days or indefinitely. Android still warns you each time, and you confirm with **Install anyway**. This setting covers every app, not only StikRemap, so read [Google's guide](https://support.google.com/android/answer/17588095) first. If you turn it off later, updates may fail.
3. **Install from a computer with ADB**, which Google exempts from this check: `adb install -r StikRemap.apk`

Never change these settings because someone on a call or in a chat tells you to.

## Building it yourself

You need JDK 17 or newer, the Android SDK with NDK 30.0.16248370, and [Rust](https://rustup.rs/).

```
rustup target add aarch64-linux-android
./gradlew assembleDebug testDebugUnitTest
```

The remapping core is in `inti/` (Rust): it grabs the real controller and creates a virtual one with the same identity.

Uses [libadb-android](https://github.com/MuntashirAkon/libadb-android), [Conscrypt](https://github.com/google/conscrypt), and the [Shizuku API](https://github.com/RikkaApps/Shizuku-API).

---

Made by **Sandy Mind** · [sandymind.my.id](http://sandymind.my.id/) · Support via [Saweria](https://saweria.co/sandymind)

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

- In some countries, including Indonesia, Android may show **Can't verify app developer** when you install or update, because StikRemap is not yet registered with Google's developer verification.
- Tested so far on one phone (Infinix GT 20 Pro, Android 16) with a GameSir T4 Pro over Bluetooth. Reports from other devices are welcome.
- Pressing Start again after a phone restart has not been tested yet. If it fails, turn on Wireless debugging and try again.
- PlayStation controllers may be listed twice, with the original one staying silent.
- If USB debugging is off, remapping may stop when Wi-Fi drops.
- Some online games may not allow remapped controllers. Check the rules of your game.
- The app uses the network only to reach Wireless debugging on the phone itself and to check GitHub for updates.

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

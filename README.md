# LTC Signature

[<img src="docs/download.svg" alt="Download LTC Signature" width="360">](https://github.com/pouiyhgfc/ltc-signature/raw/download/LTC-Signature.apk)

Put your signature on a PDF, on your phone. Your original stays as it is: you get a signed copy.

## What it does

1. Tap **Choose PDF**, or open or share a PDF to LTC Signature from another app.
2. Tap **Signature** and draw one with your finger, or tap **Use photo** to take it from a photo of your signature on white paper.
3. Drag it into place and resize it with the corner. You can also add the **Date** or some **Text**, on any page.
4. Tap **Save**. The copy is in Downloads, in the folder **LTC Signed**, ready to share.

Signatures you make are kept in the app for next time. Tap one on the first screen to delete it.

## Install

1. On your phone, tap the **Download** button above, or [this link](https://github.com/pouiyhgfc/ltc-signature/raw/download/LTC-Signature.apk). Your browser may warn about `.apk` files: choose to download anyway.
2. Open the file. Android asks once whether your browser may install apps: allow it, go back and tap **Install**.
3. Open LTC Signature. It needs no permissions: it only sees the PDFs you choose.

You need Android 13 or newer and a 64-bit (arm64) phone, which is nearly every phone from recent years. Updates install over the old version and keep your settings.

## Good to know

- **This puts a picture of your signature on the page.** It is not a certified digital signature (such as a qualified e-signature with a certificate). Check whether the other side accepts it.
- A PDF that already has a digital signature: that signature becomes invalid in the copy. The app warns you first.
- The app can't sign a PDF that needs a password to open.
- Tested on an emulator, also with rotated pages. **Use photo** has not been tested with many real photos yet.

## Privacy

The app has no internet permission, so it can't send anything. No account, no ads, no tracking. Your signatures are stored in the app itself, where other apps can’t reach them. They are left out of Android’s online backup, and only move along when you copy your phone directly to a new one.

## Build it yourself

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew testDebugUnitTest :app:assembleRelease
```

The app ends up in `app/build/outputs/apk/release/`. Without the signing key you get a test version, signed with Android's own debug key. Android won't install that over the version from the Download button: remove that one first, which also removes its settings and stored signatures.

Notes on how it's built (in Dutch): [docs/techniek.md](docs/techniek.md).

## Credits and licence

- [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android), Apache 2.0
- [Jetpack Compose and AndroidX](https://developer.android.com/jetpack/androidx), Apache 2.0
- [Figtree](https://github.com/erikdkennedy/figtree) typeface, SIL Open Font License 1.1 ([text](deel/src/main/assets/OFL-Figtree.txt))

This app is free software under the [GNU GPL 3.0](LICENSE). You may use, change and share it, as long as you share the source code under the same licence.

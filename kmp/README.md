# Bluey KMP companion: first Android slice

This is a separate Gradle project inside the original Swift repository.
The existing macOS and iOS applications are unchanged. The shared module
targets Android and iOS; Android is the first client to use it.

## First device run

1. Build and open the macOS app using the repository root README.
2. Choose **Pair iPhone (QR)…** in the Mac menu. The same QR works on Android.
3. Open the kmp directory in Android Studio and install androidApp on a
   physical Android device with Google Play services.
4. Put both devices on the same local network and tap **Vincular Mac**.

The Android app scans the QR, stores the secret with Android Keystore, discovers
the Mac's Bonjour service, checks its public TXT fingerprint, authenticates
and encrypts the connection using the original protocol, and shows incoming
eye movement. The long-lived OpenAI API key remains on the Mac.

JDK 17 and Gradle 9.6+ are needed for the pinned Kotlin 2.5.0 / AGP 9.4.1
toolchain. No Gradle wrapper is checked in yet; generate one on a development
machine before relying on command-line builds.

This is an initial implementation awaiting a real Android-to-Mac device test.
Voice, complete Focus controls/history, original animations, and a web
transport are future milestones. A browser cannot directly use this Bonjour
and TCP protocol, so a web client would need a different transport.

Keep QR codes private: they contain the Mac pairing credential.

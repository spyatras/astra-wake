# Astra Wake — installation test

Android ARM64 fork of GPTWake, intended for a rooted device with Magisk and ChatGPT selected as the Android default assistant.

- Default wake phrase: **Привет, Астра** (approximate Russian phones on the existing local English/Chinese keyword model; detection reliability has not been measured).
- On a hit, release the microphone, then invoke Android's system assistant via a fixed `su -c` command. The default assistant is checked before invoking it. No private ChatGPT component or text-chat fallback is used.
- Quiet audio skips the keyword model with 960 ms pre-roll and 1.28 s trailing context. The microphone stays active; power reduction and wake reliability must be measured on the phone.
- Wake audio stays on-device; the existing ChatGPT voice session uses its own network connection.
- No changes to Android security settings, ChatGPT, NanoPi or Livia.

## Install

1. Download the **Astra-Wake** artifact from a successful Actions run, unpack and install `Astra-Wake.apk`.
2. Stop the old GPTWake service so it does not compete for the microphone.
3. Set ChatGPT as the system assistant and grant the requested microphone, notification and overlay permissions.
4. Start Astra Wake; test `Привет, Астра` with the screen unlocked first. Review the Magisk request for package `com.spyatras.astrawake` before granting root. Grant root only to a trusted build.
5. Exit the voice conversation and verify wake listening returns, then test with the screen off.

This is a non-debuggable release test build signed with a unique, temporary CI key. Future builds will require uninstall/reinstall unless a persistent private signing key is configured. Do not treat this as a production release until device testing succeeds. The APK SHA-256 is included with the artifact.

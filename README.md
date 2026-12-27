# SMS2Email+

> [!IMPORTANT]
> **SMS2Email+ is an independent fork of [SMS2Email](https://github.com/SMS2Email/SMS2Email)** with extra features that are not (yet) in the original app. It exists so these features can be used now, without waiting for them to be reviewed and merged upstream. It is not affiliated with or endorsed by the SMS2Email maintainers. All credit for the original app goes to them.
>
> **What SMS2Email+ adds:**
> - **OpenPGP sign and encrypt** of forwarded email through any OpenPGP app on the phone, such as OpenKeychain ([details below](#openpgp-encryption)).
> - **Nothing leaks in the subject:** with encryption on, the subject is just `SMS`; sender, time, SIM and text are only in the encrypted part.
> - **Fails closed:** if encryption fails, the email is not sent.
> - **Smaller app:** Matrix support is removed and code shrinking is on, so the APK is about 3 MB instead of about 43 MB.
> - **Verification codes without delay on Android 17:** pair any Bluetooth device as a companion device in the app (from upstream).
> - **Private lock screen:** forwarding notifications show the sender and text only when the phone is unlocked.
>
> SMS2Email+ needs Android 10 or later. It is based on SMS2Email 1.4.6.
>
> SMS2Email+ has its own app ID (`io.github.sms2emailplus`), so it installs next to the original app. It does not take over the original app's settings.

An Android application that forwards incoming SMS messages to a specified email address.

This app is useful for users who need to access their SMS messages remotely.

## OpenPGP encryption

Each email account can sign and encrypt forwarded SMS end to end through an OpenPGP app on the phone, so mail servers on the way can neither read nor fake them. Any app that implements the OpenPGP API works, for example [OpenKeychain](https://f-droid.org/packages/org.sufficientlysecure.keychain/). This is the same mechanism Thunderbird for Android uses.

1. Install an OpenPGP app on the phone. Import the recipient's public key, and create or import a key for the phone to sign with.
2. In SMS2Email+, turn on **Sign and encrypt with OpenPGP** for the email account.
3. Under **OpenPGP app**, choose the app to use. With only one OpenPGP app installed, it is chosen for you.
4. Choose the recipient key and the signing key once; all three choices are saved with the account. Choosing a different app clears the keys, because key choices belong to the app that holds the keys.
5. Tap **Check encryption**. Allow SMS2Email+ in the OpenPGP app, and enter the signing key's passphrase if it has one.

Emails use PGP/MIME (RFC 3156), which Thunderbird and Thunderbird for Android decrypt and verify automatically. The subject is always `SMS`; the sender, time, SIM and text are only inside the encrypted part. If the OpenPGP app cannot sign and encrypt, or is no longer installed, the email is not sent. OpenPGP apps remember a passphrase only for a while, so a signing key made just for the phone, without a passphrase, keeps forwarding working unattended.

## Download

SMS2Email+ is not in any app store yet. Build it from source:

```bash
./gradlew :app:assembleRelease
```

The original SMS2Email is available on [F-Droid](https://f-droid.org/packages/io.github.sms2email.sms2email) and [IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/apk/io.github.sms2email.sms2email).

| 🌙                                                                        | ☀️                                                                         |
| ------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| ![Screenshot](metadata/en-US/images/phoneScreenshots/screenshot_dark.png) | ![Screenshot](metadata/en-US/images/phoneScreenshots/screenshot_light.png) |

## License

SMS2Email+ is a modified version of [SMS2Email](https://github.com/SMS2Email/SMS2Email), distributed under the same Apache License 2.0 (see [LICENSE](LICENSE)). The changes are the OpenPGP encryption, the removal of Matrix support and the new app identity; see the commit history for details.

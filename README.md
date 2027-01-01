<div align="center">
  <img src="docs/images/readme-icon.png" alt="SMS2Email+ icon" width="128" />
  <h1>SMS2Email+</h1>
  <p><strong>Forwards the SMS your phone receives to email, even when the app is closed, with SMS filtering and optional PGP encryption.</strong></p>
  <p>
    <a href="https://github.com/EternalBuilds/SMS2Email-Plus/releases/latest"><img src="https://img.shields.io/github/v/release/EternalBuilds/SMS2Email-Plus?style=for-the-badge&logo=github&label=release" alt="Latest release" /></a>
    <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
    <a href="LICENSE"><img src="https://img.shields.io/github/license/EternalBuilds/SMS2Email-Plus?style=for-the-badge" alt="License: Apache 2.0" /></a>
  </p>
</div>

> [!NOTE]
> **Credit:** SMS2Email+ is an independent fork of [SMS2Email](https://github.com/SMS2Email/SMS2Email) by [34j](https://github.com/34j) and its contributors. The original app, including SMS forwarding and email sending, is their work, and all credit for it goes to them. SMS2Email+ is not affiliated with or endorsed by the SMS2Email maintainers. Please report problems with SMS2Email+ [here](https://github.com/EternalBuilds/SMS2Email-Plus/issues), not upstream.

## What’s new

- **Brand-new UI:** set up a forward in three short steps, send it to one or more addresses, and see at a glance where your SMS go.
- **PGP encryption:** optionally sign and encrypt every forwarded SMS with a PGP app on your phone, such as OpenKeychain.
- **SMS filtering:** choose for each forward which SMS it sends, by sender, message text and SIM, with Include and Exclude rules and a built-in tester.
- **Backup & restore:** export all settings to a file, optionally password protected, import them on another phone, and keep automatic daily, weekly or monthly backups in a folder you choose.
- **Email title and body:** write each forward's own, with the sender, the SMS, the date and time, the SIM, the carrier, the forward and the phone's name, and see a preview. Save it for one forward or all of them.
- **SMS log (optional):** keep failed, skipped or sent SMS on the phone, encrypted, for as many days as you like, and resend them to any forwards, with or without their filters, from the app or the failure notification.

<p align="center">
  <img src="metadata/en-US/images/phoneScreenshots/1_home_light.png" alt="Home with two forwards" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/2_step1_new.png" alt="Add forward: send from" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/3_step3.png" alt="Add forward: options" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/4_filters.png" alt="SMS filters" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/5_forward_keys.png" alt="A forward with PGP encryption" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/6_home_dark.png" alt="Home in dark mode" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/7_backup.png" alt="Backup and restore" width="12%" />
  <img src="metadata/en-US/images/phoneScreenshots/8_about.png" alt="Settings with the About section" width="12%" />
</p>

## Download

<p align="center">
  <a href="https://eternalbuilds.github.io/fdroid/repo/"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80" align="center" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/EternalBuilds/SMS2Email-Plus"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80" align="center" /></a>
</p>

### F-Droid

SMS2Email+ has its own F-Droid repository, so updates arrive as soon as they're released. In F-Droid, Droid-ify or Neo Store, open **Repositories**, tap **+**, and scan the QR code or paste the link.

<table align="center">
  <tr>
    <td align="center"><img src="docs/images/fdroid-repo-qr.png" alt="QR code for the SMS2Email+ F-Droid repository" width="180" /></td>
    <td>
      <strong>Repository</strong><br />
      <a href="https://eternalbuilds.github.io/fdroid/repo?fingerprint=40266435d93dcc5a08178034f78dc7554aebb77d9beddb9a6391e3ac6c272e9c"><code>https://eternalbuilds.github.io/fdroid/repo</code></a><br /><br />
      <strong>Fingerprint (SHA-256)</strong><br />
      <code>40266435D93DCC5A08178034F78DC7554AEBB77D9BEDDB9A6391E3AC6C272E9C</code>
    </td>
  </tr>
</table>

On your phone, opening the repository link adds it directly.

### Obtainium or GitHub

[Obtainium](https://github.com/ImranR98/Obtainium) installs and updates SMS2Email+ straight from the GitHub releases. You can also download the APK from the [latest release](https://github.com/EternalBuilds/SMS2Email-Plus/releases/latest) yourself.

SMS2Email+ needs Android 10 or later and installs next to the original SMS2Email app.

## Verify a download

Official SMS2Email+ APKs are signed with this certificate (SHA-256):

```
FF:E3:2B:AC:D4:A8:6D:E1:41:FC:86:C6:DF:4C:A1:F4:75:8C:3B:BF:06:D8:61:13:E7:35:C2:A3:7D:44:17:01
```

Check an APK with `apksigner verify --print-certs SMS2Email-Plus-*.apk`, and a download with `shasum -a 256 -c SHA256SUMS` from the release. An APK signed with any other certificate is not from this project.

`SHA256SUMS` and the release tags are also signed with the **SMS2Email+ Releases** PGP key ([public key](docs/sms2emailplus-release-key.asc)):

```
F1EA 6CC5 2D14 37B8 CBF1  CA66 104F 74A7 97BB 8C84
```

```bash
gpg --import docs/sms2emailplus-release-key.asc
gpg --verify SHA256SUMS.asc SHA256SUMS
```

## Build it yourself

```bash
./gradlew :app:assembleRelease
```

Release builds are signed only when a keystore is configured outside this repo, in `~/.gradle/gradle.properties` (`sms2emailplus.storeFile`, `sms2emailplus.storePassword`, optional `sms2emailplus.keyAlias`) or the matching `SMS2EMAILPLUS_*` environment variables. APKs are signed with APK Signature Scheme v2 and v3.

<details>
<summary><strong>Making a release</strong> (maintainers)</summary>

1. Set `versionCode` and `versionName` in `app/build.gradle.kts` and write the highlights to `metadata/en-US/changelogs/<versionCode>.txt`. Commit both to `main`.
2. Push a signed tag that matches the version name: `git tag -s v1.4.6-plus.2 -m "SMS2Email+ 1.4.6-plus.2" && git push fork v1.4.6-plus.2`.
3. Approve the waiting run of the **Release** workflow.

The workflow checks the version, runs the tests, signs the APK in the protected `Release` environment, refuses any APK not signed with the certificate above, signs `SHA256SUMS` with the PGP signing subkey, publishes the GitHub release with `SHA256SUMS`, `SHA256SUMS.asc` and a build attestation, and adds it to the [F-Droid repository](https://github.com/EternalBuilds/fdroid).

The PGP key expires on 2031-12-27. To extend it, or to revoke it if it is lost, then re-export `docs/sms2emailplus-release-key.asc`:

```bash
KEY=F1EA6CC52D1437B8CBF1CA66104F74A797BB8C84
gpg --quick-set-expire $KEY 5y && gpg --quick-set-expire $KEY 5y '*'   # extend
gpg --import ~/.gnupg/openpgp-revocs.d/$KEY.rev                        # revoke
gpg --armor --export --export-options export-minimal $KEY > docs/sms2emailplus-release-key.asc
```

</details>

## License

SMS2Email+ is a modified version of [SMS2Email](https://github.com/SMS2Email/SMS2Email), distributed under the same Apache License 2.0 (see [LICENSE](LICENSE)). See the commit history for the changes.

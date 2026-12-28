# SMS2Email+

> [!NOTE]
> An independent fork of [SMS2Email](https://github.com/SMS2Email/SMS2Email). It is not affiliated with the SMS2Email maintainers; all credit for the original app goes to them.

Forwards the SMS your phone receives to email, even when the app is closed.

## What’s new

- **Brand-new UI:** set up a forward in three short steps, and see at a glance where your SMS go.
- **PGP encryption:** optionally sign and encrypt every forwarded SMS with a PGP app on your phone, such as OpenKeychain.

<p align="center">
  <img src="metadata/en-US/images/phoneScreenshots/1_home_light.png" alt="Home" width="19%" />
  <img src="metadata/en-US/images/phoneScreenshots/2_step1_new.png" alt="Add forward: send from" width="19%" />
  <img src="metadata/en-US/images/phoneScreenshots/3_step3.png" alt="Add forward: options" width="19%" />
  <img src="metadata/en-US/images/phoneScreenshots/4_forward_keys.png" alt="A forward with PGP encryption" width="19%" />
  <img src="metadata/en-US/images/phoneScreenshots/5_home_dark.png" alt="Home in dark mode" width="19%" />
</p>

## Download

SMS2Email+ needs Android 10 or later.

**F-Droid:** add the SMS2Email+ repository in F-Droid, Droid-ify or Neo Store (**Repositories -> +**), then install SMS2Email+ from it. Updates arrive there as soon as they're released.

```
https://sms2emailplus.github.io/FDroid/repo?fingerprint=40266435d93dcc5a08178034f78dc7554aebb77d9beddb9a6391e3ac6c272e9c
```

**GitHub:** download the APK from the [latest release](https://github.com/SMS2EmailPlus/SMS2Email-Plus/releases/latest).

To build it yourself:

```bash
./gradlew :app:assembleRelease
```

## Verify a download

Official SMS2Email+ APKs are signed with this certificate (SHA-256):

```
FF:E3:2B:AC:D4:A8:6D:E1:41:FC:86:C6:DF:4C:A1:F4:75:8C:3B:BF:06:D8:61:13:E7:35:C2:A3:7D:44:17:01
```

Check an APK with `apksigner verify --print-certs SMS2Email-Plus-*.apk`. An APK signed with any other certificate is not from this project.

## Release signing

Release builds are signed only when a keystore is configured outside this repo, in `~/.gradle/gradle.properties` (`sms2emailplus.storeFile`, `sms2emailplus.storePassword`, optional `sms2emailplus.keyAlias`) or the matching `SMS2EMAILPLUS_*` environment variables. APKs are signed with APK Signature Scheme v2 and v3.

## Making a release

1. Set `versionCode` and `versionName` in `app/build.gradle.kts` and write the highlights to `metadata/en-US/changelogs/<versionCode>.txt`. Commit both to `main`.
2. Push a tag that matches the version name: `git tag v1.4.6-plus.2 && git push fork v1.4.6-plus.2`.
3. Approve the waiting run of the **Release** workflow.

The workflow checks the version, runs the tests, signs the APK in the protected `Release` environment, refuses any APK not signed with the certificate above, publishes the GitHub release with `SHA256SUMS` and a build attestation, and adds it to the [F-Droid repository](https://github.com/SMS2EmailPlus/FDroid).

## License

SMS2Email+ is a modified version of [SMS2Email](https://github.com/SMS2Email/SMS2Email), distributed under the same Apache License 2.0 (see [LICENSE](LICENSE)). See the commit history for the changes.

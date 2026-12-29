# Shipping Avocado

Avocado updates from [GitHub Releases](https://github.com/Robertg761/Avocado/releases). Each public build is a single signed APK for `app.daystride`. Debug builds use a separate package and cannot update the release app.

## Publish a version

1. In [app/build.gradle.kts](../app/build.gradle.kts), raise **both** the Android version code and version name. For example, follow `0.1.0-alpha.1` (code 2) with `0.1.0-alpha.2` (code 3). Supported stages in increasing order are `alpha.N`, `beta.N`, `rc.N`, then the stable `X.Y.Z`. Use numbers without leading zeros.
2. Add one nonempty `## [0.1.0-alpha.2] - YYYY-MM-DD` section at the top of [CHANGELOG.md](../CHANGELOG.md). Its bullets appear in the app, so keep them short.
3. Run the checks from the [README](../README.md). Include Room migrations and tests with any schema change. Merge or push the version change to `main`.
4. Follow [Release](https://github.com/Robertg761/Avocado/actions/workflows/release.yml). It builds, tests, signs, installs and verifies the APK before creating the release on that commit. Ordinary pushes with unchanged versions only run checks. A matching `vX.Y.Z[-stage.N]` tag on the current main commit also triggers publication.
5. Open the release and verify the APK and its checksum are public. Prereleases are marked separately and never take over GitHub’s stable Latest link. Keep published versions immutable so users can trust the file they already downloaded.

The pipeline uses the most recent prior signed release, including prereleases, to test an in-place upgrade with a saved journal entry. It leaves the profile unset, verifies that the new build offers setup, then checks the entry after choosing **Not now**. With no previous release, it checks a fresh install and restart. To retry an interrupted publication after fixing a problem, use **Run workflow** on the current main commit. Existing releases are never overwritten.

## Signing

The repository’s Actions secrets are `DS_KEYSTORE_B64` (base64 of a PKCS12 file with alias `daystride`) and `DS_KEYSTORE_PASSWORD` (the store and key password). Only the signing step receives the secrets. The publishing job has separate write permission. Keep a secure backup of the key and password outside Git. Android upgrades require the original signing identity. [signing-certificate.sha256](../signing-certificate.sha256) contains only the public fingerprint.

For independent verification, download both files from the same release and set `apk` to the downloaded filename. The original alpha uses `Daystride-0.1.0-alpha.1.apk`. Use Android SDK Build Tools 36.0.0 and set `ANDROID_HOME`.

```sh
apk=Avocado-0.1.0-alpha.2.apk
shasum -a 256 -c "$apk.sha256"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$apk"
```

Compare the reported signer certificate SHA-256 with the repository fingerprint. The file checksum and signing certificate fingerprint are different values.

## Update behavior

The app queries the public releases list so alpha users can find newer previews. Turning off **Include prereleases** limits offers to newer stable versions. It requires the exact tag and asset name, the repository’s download URL, and GitHub’s SHA-256 asset digest. It then checks the bytes, package, increasing version code, version name and signing identity before passing the file to Android for confirmation.

For an upgrade test on a **fresh disposable emulator** with two signed APKs, run the following with `adb` on your path and `ANDROID_SERIAL` set if necessary.

```sh
python3 scripts/verify_upgrade.py Avocado-0.1.0-alpha.2.apk 0.1.0-alpha.2 --previous Daystride-0.1.0-alpha.1.apk
```

The helper adjusts the test emulator’s screen size and density. It refuses physical devices and an existing release installation.

For a manual test, install the previous version and add entries. Daystride `0.1.0-alpha.1` checks the old repository URL and filename, so install the first Avocado APK directly from Releases without uninstalling Daystride. For later upgrades, use **Settings → App updates → Check for updates**. Confirm the update, check the journal and appearance after reopening, then check again to confirm the installed version is current.

# Releasing

How to publish a new version as a GitHub release with signed APKs.

## Once: the signing key

Every release must be signed with the same key, or Android refuses to install it over the previous version.

- Release builds are signed when a `keystore.properties` file is found outside the repository:
  `-Pswan.signing=<path>`, the `SWAN_SIGNING` environment variable, or `~/.swan-keys/keystore.properties`.

  ```properties
  storeFile=swan-release.jks   # relative to the properties file
  storePassword=…
  keyAlias=swan
  keyPassword=…
  ```

- **Back up** `~/.swan-keys/` (the `.jks` file and its passwords) somewhere safe. If the key is lost, users have to
  uninstall Swan (losing its data) to install a version signed with a new key.
- Without a key, `assembleRelease` produces an unsigned APK that can't be installed.

## Every release

1. **Version**: raise `versionCode` by one and set `versionName` in `app/build.gradle.kts`.
2. **Changelog**: write `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters at most) and
   the same file under `zh-CN`. Update the READMEs if features changed.
3. **Build and test**:

   ```bash
   ./gradlew test :app:assembleRelease
   cp app/build/outputs/apk/release/app-release.apk dist/Swan-<versionName>.apk
   shasum -a 256 dist/Swan-<versionName>.apk
   ```

   Install it over the previous release on a phone (`adb install -r …`) to check that the upgrade works and the data
   stays.
4. **Commit and tag**:

   ```bash
   git commit -am "Release <versionName>"
   git tag v<versionName>
   git push origin main --tags
   ```

5. **Publish on GitHub**, either in the browser or with the [GitHub CLI](https://cli.github.com/).

   - Browser: the repository's **Releases** → **Draft a new release** → choose the tag `v<versionName>` → title
     `Swan <versionName>` → paste the changelog (both languages) and the SHA-256 → drag in the APK → **Publish release**.
   - CLI:

     ```bash
     gh release create v<versionName> dist/Swan-<versionName>.apk \
       --title "Swan <versionName>" \
       --notes-file fastlane/metadata/android/en-US/changelogs/<versionCode>.txt
     ```

   The README's download link points at `releases/latest`, so it always offers the newest APK.

## The decoder pack

`extension/decoder` is a separate app with its own version (`extension/decoder/build.gradle.kts`). When it changes,
raise its version, build it with `./gradlew :extension:decoder:assembleRelease` (same signing key), and attach
`Swan-Decoder-<version>.apk` to that release. Mention in the notes which release has the latest decoder pack, or
attach it to every release so users find both in one place.

## Optional: build releases on GitHub Actions

Releases can also be built by GitHub when a tag is pushed. Store the key as repository secrets
(**Settings → Secrets and variables → Actions**): `KEYSTORE_BASE64` (`base64 -i swan-release.jks`),
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Then add `.github/workflows/release.yml`:

```yaml
name: Release
on:
  push:
    tags: ["v*"]
jobs:
  build:
    runs-on: ubuntu-latest
    permissions:
      contents: write
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 21 }
      - uses: android-actions/setup-android@v3
      - name: Signing key
        run: |
          mkdir -p ~/.swan-keys
          echo "${{ secrets.KEYSTORE_BASE64 }}" | base64 -d > ~/.swan-keys/swan-release.jks
          cat > ~/.swan-keys/keystore.properties <<EOF
          storeFile=swan-release.jks
          storePassword=${{ secrets.KEYSTORE_PASSWORD }}
          keyAlias=${{ secrets.KEY_ALIAS }}
          keyPassword=${{ secrets.KEY_PASSWORD }}
          EOF
      - run: ./gradlew test :app:assembleRelease
      - run: cp app/build/outputs/apk/release/app-release.apk "Swan-${GITHUB_REF_NAME#v}.apk"
      - uses: softprops/action-gh-release@v2
        with:
          files: Swan-*.apk
```

The workflow hasn't been run yet: check the first run's log (the Android SDK must offer the `compileSdk` the
project uses) before relying on it.

## F-Droid

F-Droid builds the app from a tagged commit and reads the store text and screenshots from
`fastlane/metadata/android`. Its first submission is a merge request to
[fdroiddata](https://gitlab.com/fdroid/fdroiddata); afterwards it picks up new tags by itself. F-Droid signs with
its own key unless the build is reproducible, so an F-Droid install and a GitHub install can't update each other.

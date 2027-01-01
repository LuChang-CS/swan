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
   the same file under `zh-CN`. Update the READMEs if features changed. The app shows these under Settings › Help &
   About › What's new, with the version name from `app/changelog-versions.txt`: add `<versionCode>=<versionName>` there
   (the version being built is added by the build, so a forgotten line only shows up one release later, as `#<code>`).
3. **Build and test**:

   ```bash
   ./gradlew test :app:assembleRelease
   cp app/build/outputs/apk/release/app-release.apk dist/Swan-<versionName>.apk
   shasum -a 256 dist/Swan-<versionName>.apk
   ```

   Install it over the previous release on a phone (`adb install -r …`) to check that the upgrade works and the data
   stays.
4. **Commit and tag**. Include new changelog files and any decoder changes in the release commit.

   ```bash
   git tag v<versionName>
   git push origin main refs/tags/v<versionName>
   ```

5. **Publish on GitHub**, either in the browser or with the [GitHub CLI](https://cli.github.com/).

   - Browser: the repository's **Releases** → **Draft a new release** → choose the tag `v<versionName>` → title
     `Swan <versionName>` → paste the changelog (both languages) and the SHA-256 → drag in the APK → **Publish release**.
   - CLI:

     ```bash
     gh release create v<versionName> dist/Swan-<versionName>.apk --draft --verify-tag \
       --title "Swan <versionName>" \
       --notes-file /path/to/release-notes.md
     ```

   Include both languages and the SHA-256 checksums in the notes. Verify the draft and its attachments
   before publishing. The README links to the latest published release.

## The decoder pack

`extension/decoder` is an optional app with its own version in `extension/decoder/build.gradle.kts`.
When releasing a new decoder build, update its version as needed and set `ffmpeg_source_url` in
`extension/decoder/src/main/res/values/strings.xml` to the matching source asset on the release that will host it.

1. Build FFmpeg for all three ABIs before running `bash gradlew :extension:decoder:assembleRelease`.
   Use the [decoder build instructions](../extension/decoder/README.md#building). On Windows, WSL can
   run both commands with the Linux NDK. Pass `-Pswan.signing=/absolute/path/to/keystore.properties`
   to Gradle if the signing configuration lives outside its default location.
2. Put the signed APK in `dist/Swan-Decoder-<decoderVersion>.apk`. Check its signature, verify that the
   decoder can play a format such as APE from Swan, and check the in-app FFmpeg license and source link.
3. Create `Swan-Decoder-<decoderVersion>-source.tar.gz` for the published APK. Include the complete
   FFmpeg source used in the build (including any changes and its notices), the Swan source at the
   release commit, and the scripts and instructions needed to rebuild and relink. Include the FFmpeg
   version, NDK version, ABIs, and the Swan commit in the bundle. Verify that the supplied sources and
   scripts can rebuild a decoder using a local debug key.
4. Attach the decoder APK and its matching source bundle to the same draft as the main APK. In the
   notes, mark the decoder as optional, credit FFmpeg under LGPL 2.1 or later, and include the source
   link and both APK hashes. If a later Swan release reuses an unchanged decoder, it can link to the
   published decoder release where the APK and corresponding source bundle are already available.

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

The example builds the main APK. Check the first run's log and confirm the runner has the required Android SDK
before relying on it. Use the decoder steps above when distributing a decoder build.

## F-Droid

F-Droid builds the app from a tagged commit and reads the store text and screenshots from
`fastlane/metadata/android`. Its first submission is a merge request to
[fdroiddata](https://gitlab.com/fdroid/fdroiddata); afterwards it picks up new tags by itself. F-Droid signs with
its own key unless the build is reproducible, so an F-Droid install and a GitHub install can't update each other.

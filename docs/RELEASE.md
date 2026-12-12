# Release build

The release build uses R8, resource shrinking and a dedicated signing key.

Local signing material is intentionally **not** part of the source archive:

- `release/retrosnap-release.jks`
- `keystore.properties`

Build:

```bash
./gradlew :app:assembleRelease
```

Output:

```text
app/build/outputs/apk/release/app-release.apk
```

The signing key must be kept for future updates of the installed app. The
release APK is signed with APK Signature Scheme v2.

Resource shrinking is enabled. Filter previews are referenced through
`FilterPreviewResources.kt` with direct `R.drawable.*` IDs instead of
`Resources.getIdentifier`, so R8/resource shrink keeps all 32 previews.

## Automatic GitHub releases

`.github/workflows/android-release.yml` builds and publishes the APK when a
tag like `v1.0.1` is pushed.

Add these repository secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64` — base64 of `release/retrosnap-release.jks`;
- `ANDROID_KEYSTORE_PASSWORD`;
- `ANDROID_KEY_ALIAS` (`retrosnap`);
- `ANDROID_KEY_PASSWORD`.

Create a tag with the new semantic version:

```bash
git tag v1.0.1
git push origin v1.0.1
```

The workflow sets `versionName` from the tag and `versionCode` as
`major*10000 + minor*100 + patch`, then uploads `app-release.apk` to the
GitHub release. The in-app updater reads `releases/latest` from
`tempsatomic-eng/retrosnap`.

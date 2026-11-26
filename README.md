# Focus Native

An Android-native Kotlin and Jetpack Compose edition of Pomodoro Focus.

Focus Native includes an animated focus/break timer, fullscreen countdown,
task list, focus statistics, editable timer preferences, per-event completion
sounds, and optional Android notifications. Completion sounds can be turned
on/off by event and configured for style and volume in Settings. Settings can
preview completion-sound styles, choose a countdown display, check for newer
releases, and open the GitHub release page.

## Signed Android release

The release keeps the original application ID and uses the same signing
environment variables as the Zig version. Configure
`FOCUS_ANDROID_KEYSTORE`, `FOCUS_ANDROID_KEY_ALIAS`, and
`FOCUS_ANDROID_STORE_PASSWORD`; set `FOCUS_ANDROID_KEY_PASSWORD` only when
the key password differs from the store password. Do not commit the keystore
or passwords.

The new keystore has a different signing key from the published Zig app.
Android will not install this release as an update over an existing install;
uninstall the old app before installing this one. Uninstalling removes its
private app data, so export anything you want to keep first.

For the new local key, set its path and alias in PowerShell:

```powershell
$env:FOCUS_ANDROID_KEYSTORE = "$env:USERPROFILE\focus-native-release.jks"
$env:FOCUS_ANDROID_KEY_ALIAS = "pomodoro-focus"
$securePassword = Read-Host "Keystore password" -AsSecureString
$passwordPtr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
try {
    $env:FOCUS_ANDROID_STORE_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPtr)
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPtr)
}
```

Provide the store password through your local secret manager or shell
environment before building. `FOCUS_ANDROID_KEY_PASSWORD` is optional when
it matches the store password.

With `JAVA_HOME`, `ANDROID_HOME`, and those signing variables configured:

```powershell
.\gradlew.bat assembleRelease
```

The signed APK is created at `app\build\outputs\apk\release\app-release.apk`.
Release packaging fails if signing credentials or the keystore file are
missing; it never falls back to a debug key.

## GitHub releases

The workflow in `.github/workflows/release.yml` builds a signed APK from a
version tag and attaches it with a SHA-256 manifest. Configure the repository
secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`,
`ANDROID_STORE_PASSWORD`, and optionally `ANDROID_KEY_PASSWORD` using the new
keystore. Do not reuse the Zig app's signing secrets. Update `versionName` and
`versionCode` in `app/build.gradle.kts`, then push the matching tag (for
example `v0.1.2`). The signing-key difference means this release requires a
fresh install; see the data warning above.

The app keeps the original application ID. On first launch, it imports the old
Pomodoro Focus state file if that file is available to the new install.

# Knowledge Hub for Android 2.0

Native Kotlin app for Android 9 and later. It uses Android Views, the system document picker, PdfRenderer and Android Keystore. Student features include search, combined filters, sorting, personal library, uploading, reading and rating, notifications, rankings and account registration and recovery. The desktop admin dashboard and advanced account settings open on the website. Use email and password on Android. Google browser sign-in is available on the website when configured.

## Shared papers

The production endpoint is https://knhub.app/api. Both clients use Flask's /papers routes and the same paper IDs. The upload form sends multipart data to /papers/upload. The server decides whether a submission needs moderation. The app always requests previews and downloads through the API. Sharing sends an approved preview link. Anyone with that link can access the file under the current website policy.

Bookmarks, submissions, download history and ratings follow the account. PDF reading position is device-local. The reader uses a temporary file in the app cache. Downloads are written to the location selected by the user. Signing out clears the local credential. Revoke other sessions from the website if necessary.

## Build

Use a JDK 21 installation, Kotlin 2.1.21 on PATH, Android SDK Platform 36, Build Tools 36.0.0 and zip. Set JAVA_HOME, ANDROID_HOME and optionally KOTLIN_HOME. In the prepared cloud workspace use the following commands from the repository root.

```sh
source /workspace/kh-android/env.sh
bash android/build.sh
```

The script compiles resources, builds Kotlin bytecode, converts it to DEX, aligns and signs the package and checks its signature. The default output is android/build/K-Hub-test.apk. For a local test installation run the following.

```sh
adb install -r android/build/K-Hub-test.apk
adb shell am start -W -n app.knhub.android/.MainActivity
```

The published test build retains app.knhub.android and the first test build's certificate. Rebuilding on another computer creates a different test key. Test keys are unsuitable for release. For direct distribution set KH_KEYSTORE to a secure absolute path and KH_KEY_ALIAS to your permanent signing alias. Enter credentials at the signing prompt. Increase versionCode for subsequent updates. Google Play requires a separate AAB and store setup.

## Configuration and verification

Deploy the matching backend from the updated GoDaddy archive. It includes the combined search and filter fix. Existing installations should preserve their database, uploads and configuration. Never import schema.sql on an existing database. Verify the HTTPS health and departments routes before entering credentials. Ensure Brevo delivery is enabled for verification and reset emails.

The layout test runs with Robolectric 4.14.1 in native graphics mode and a loopback fixture. Run bash android/tests/run-layout.sh after building in the cloud workspace. It measures seven configurations, checks label wrapping, hints and parent bounds and saves renderings in android/build/screens. Set ROBOLECTRIC_HOME on a different host. It expects tests/pom.xml dependencies under target/dependency with classes.jar extracted from each AAR to a distinct jar, android-all 14-robolectric-10818077 and the instrumented 14-robolectric-10818077-i7 and 15-robolectric-12650502-i7 jars in that home.

The SharedApi.kt integration test uses separate logins at local Flask port 5000 and Vite port 3000. Run only against an isolated development database with a disposable account and auto-approval enabled. Compile it with Api.kt and android.jar using kotlinc. Use the Robolectric android-all jar at runtime. Pass a PNG and a PDF file as arguments, supply the test email and password on separate stdin lines, and clean up the test account and files afterward.

On a device, verify the system upload and save dialogs, PDF zoom, reopening the last page, Back and rotation. Confirm the same approved paper on desktop and Android. Check registration and recovery using your configured email service.

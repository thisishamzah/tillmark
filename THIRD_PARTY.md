# Third-party software and services

## In the app

| Part | Licence |
|---|---|
| AndroidX libraries, including Jetpack Compose, Room, WorkManager, Navigation and Biometric | Apache License 2.0, see [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt) |
| Kotlin standard library, reflection and coroutines | Apache License 2.0 |
| [Anthropic Java SDK](https://github.com/anthropics/anthropic-sdk-java), and what it brings along: OkHttp, Okio, Jackson, OpenTelemetry API, jsonschema-generator, Swagger annotations, ClassMate | Apache License 2.0 |
| slf4j-api and standardwebhooks, also brought along by the Anthropic SDK | MIT, see [LICENSES/MIT.txt](LICENSES/MIT.txt) |
| Small Google libraries: Guava's ListenableFuture, Error Prone annotations, Firebase components, data transport | Apache License 2.0 |
| [Google ML Kit text recognition](https://developers.google.com/ml-kit/vision/text-recognition/v2/android), which reads receipts on the phone | **Not free software**: [ML Kit terms](https://developers.google.com/ml-kit/terms) |
| Google Play services base libraries, brought along by ML Kit | **Not free software**: Android Software Development Kit License |

None of these are in this repository. Gradle downloads them when the app is built, and the versions are in `gradle/libs.versions.toml`.

## ML Kit and the GPL

Tillmark's own code is under the GNU General Public License, version 3. ML Kit is not free software, so its source is not available. If you want to pass on an app built from this code, look into that first, or build it without ML Kit: only `app/src/main/java/com/tillmark/app/data/TextReader.kt` uses it.

## Used to build and test, not in the app

Gradle, whose small starter file `gradle/wrapper/gradle-wrapper.jar` is in this repository (Apache License 2.0), the Android Gradle plugin, KSP, JUnit, Robolectric and MockWebServer.

## Services

- Claude, by Anthropic, only if the person turns on online receipt reading, with their own API key

Tillmark is not affiliated with, or endorsed by, Google, WhatsApp, Anthropic or any other company whose app or service it can use. Their names are used only to say what Tillmark works with.

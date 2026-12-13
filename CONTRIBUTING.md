# Contributing

Thanks for wanting to help. Bug reports, ideas, tests and code are all welcome. Please follow the
[code of conduct](CODE_OF_CONDUCT.md).

## Before you write code

For anything bigger than a small fix, open an issue or a discussion first so we can agree on the
approach. Small pull requests get reviewed and merged much faster.

## Building

You need JDK 17, Android Studio and, for iOS, Xcode. A Nextcloud server with Deck, Notes, Bookmarks
or News installed is handy for trying things out.

```bash
./gradlew assembleDebug                      # both Android variants
./gradlew :composeApp:installPlayDebug       # install on a device or emulator
./gradlew test                               # all unit tests
./gradlew :feature:deck:testDebugUnitTest    # one module
./gradlew iosSimulatorArm64Test              # the shared tests on iOS (macOS only)
./gradlew lint
```

The Android app comes in two variants that differ in a single thing: `play` includes the Google Play
in-app review prompt, and `fdroid` has nothing proprietary (it's the one F-Droid and IzzyOnDroid
build). Everything else is shared.

If Gradle stops with "SDK location not found" from the command line, set `ANDROID_HOME` to your
Android SDK: `compose-reorderable` is an included build and doesn't read the root `local.properties`.

For iOS, open `iosApp/iosApp.xcodeproj` in Xcode and run. Xcode builds the shared Kotlin framework
through Gradle.

The end-to-end tests (`composeApp/src/androidTest`, `iosApp/iosAppUITests`) need your own Nextcloud
server and test accounts, so they don't run in CI; `E2E_SERVER_SETUP.md` in
`composeApp/src/androidTest/…/e2e/deck/` explains how to set them up. The unit tests do run in CI, on
every push.

## How the code is organised

Kotlin Multiplatform with Clean Architecture: `core/*` (model, network, data with Room, domain) and
one `feature/*` module per Nextcloud app. A few rules that keep it working:

- **`commonMain` holds only what iOS uses**: ViewModels, UI state, use cases, repositories, models.
  The iOS app is native SwiftUI and never draws Compose, so every Compose file goes in `androidMain`.
- **Dependencies point one way**: `feature/*` modules only talk to `core/domain`, which owns the
  repository interfaces and the use cases; `core/data` implements those interfaces on top of Room
  and `core/network`. If a screen or a ViewModel needs something from `core/data` or `core/network`,
  add it to a repository interface or a use case instead of importing it.
- No business logic in Composables or SwiftUI views; it lives in ViewModels and use cases.
- UI state is a `StateFlow`; use cases return `Result<T>`.
- Offline first: writes go to Room and are synced later. Follow the existing `syncStatus` and
  SyncManager pattern instead of calling the network from the UI.
- New logic gets tests: `kotlin.test` with hand-written fakes, like the existing ones. No mocking
  libraries.
- Kotlin official style, 4 spaces, lines up to 120 characters. There's an `.editorconfig`.

## About the comments

Many comments are in Spanish, because that's the language the app was written in. English is fine
for anything new.

Comments often cite IDs such as `CARD-PUT-001`, `ABS-01`, `QA-A13-05` or `AND-755`. They come from
the project's internal QA log and bug tracker, which are not public; the comment around each one
explains what it is about. New comments should explain the reason in place instead.

## Commits and pull requests

Commit messages look like `<scope>: <description>`, for example `feature/deck: add card reordering`
or `fix(bookmarks): resolve sync conflict`.

1. Fork, and create a branch from `main`.
2. Make the change, with tests where it makes sense.
3. Check that `./gradlew assembleDebug test lint` passes. If you touched shared code, run
   `./gradlew iosSimulatorArm64Test` too (on a Mac), and check that the iOS app builds if you touched
   Swift.
4. Open the pull request against `main` and link the issue.

## License and CLA

The project is under the [GNU GPL v3](LICENSE). On your first pull request a bot will ask you to sign
a Contributor License Agreement. It lets your contribution also be distributed where the GPL alone
causes trouble, such as Apple's App Store, and lets the project change its license later if it ever
needs to. You keep the copyright of what you write.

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
./gradlew testDebugUnitTest :composeApp:testPlayDebugUnitTest   # all unit tests
./gradlew :feature:deck:testDebugUnitTest    # one module
./gradlew iosSimulatorArm64Test              # the shared tests on iOS (macOS only)
./gradlew lint
```

The Android app comes in two variants that differ in a single thing: `play` includes the Google Play
in-app review prompt, and `fdroid` has nothing proprietary (it's the one F-Droid and IzzyOnDroid
build). Everything else is shared.

For iOS, open `iosApp/iosApp.xcodeproj` in Xcode and run. Xcode builds the shared Kotlin framework
through Gradle.

The end-to-end tests (`composeApp/src/androidInstrumentedTest`, `iosApp/iosAppUITests`) need your own Nextcloud
server and test accounts, so they don't run in CI; `E2E_SERVER_SETUP.md` in
`composeApp/src/androidInstrumentedTest/…/e2e/deck/` explains how to set them up. The unit tests do run in CI, on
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
- A module that keeps data on the device implements `OfflineModule` (`core/domain`) and is registered in
  the Koin module of its use cases. Uploading in the background, the warning before signing out and
  deleting the data when signing out go through all of them, and none has a list to add it to.
- New logic gets tests: `kotlin.test` with hand-written fakes, like the existing ones. No mocking
  libraries.
- Kotlin official style, 4 spaces, lines up to 120 characters. There's an `.editorconfig`.
- `RepositoryRulesTest` checks the rules above that are about who can use what.

A feature module uses the plugin `nextcloudapps.feature`, which already brings what all of them need, and has the same
packages, so a file is easy to place:

| Package | What goes in it |
|---|---|
| `navigation` | the routes and the navigation graph |
| `viewmodel` | ViewModels |
| `ui.models` | UI state and the types only the screens use |
| `ui.screens` | full screens |
| `ui.adaptive` | the panes of the list-detail layouts |
| `ui.components`, `ui.dialogs` | smaller pieces; the ones two features need go in `feature/ui` |
| `utils` | plain functions without UI |
| `di` | the Koin module, named `<feature>FeatureModule` |

## Texts and translations

No text for the user is written in the code:

- **Android**: `src/androidMain/res/values/strings.xml` of each module, with the module name as a prefix. The words
  several modules use are the `common_*` of `feature/ui`. Counts are `plurals`.
- **iOS**: the string catalogs `iosApp/iosApp/Localizable.xcstrings` and `iosApp/ShareExtension/Localizable.xcstrings`.
  Xcode fills them from the code when it builds; what goes through a `String` needs `String(localized: "…")`.
- **Shared code** never writes the words. It chooses a `UiMessage`, whose text is in `messages.xml` (Android) and in
  `Messages.xcstrings` (iOS) under the same name. A test checks that nothing is missing and that both say the same.
  What the server answers is shown as it comes.

The app is in English and in Spanish. To add a language, copy the `values/*.xml` files of each module to
`values-<language>/` and translate them, and add the language to the catalogs from Xcode (the three above and
`InfoPlist.xcstrings`). One platform at a time is fine. Lint and `UiMessageTextsTest` check that no text is missing and
that the gaps are the ones of the English text.

When the same English word means two things, give each its own name, because other languages need two words: "Archived"
is `deck_card_archived` for a card and `bookmarks_archived` for a list of bookmarks. On iOS, where the name is the text
itself, that is `String(localized: "cards.archived", defaultValue: "Archived")`.

To find texts still in the code, use the debug build in the language `en-XA` on Android (`adb shell cmd locale
set-app-locales com.desarrollodroide.nextcloudapps.debug --locales en-XA`), where everything has accents, and the launch
argument `-NSDoubleLocalizedStrings YES` on iOS, where everything is written twice.

## Comments

Comments explain why the code is the way it is, in English. Keep them about today's code: the
reason, not the history of how it got there, and no references to tickets or notes outside this
repository.

## Commits and pull requests

Commit messages look like `<scope>: <description>`, for example `feature/deck: add card reordering`
or `fix(bookmarks): resolve sync conflict`.

1. Fork, and create a branch from `main`.
2. Make the change, with tests where it makes sense.
3. Check that the unit tests, `./gradlew assembleDebug` and `./gradlew lint` pass. If you touched shared code, run
   `./gradlew iosSimulatorArm64Test` too (on a Mac), and check that the iOS app builds if you touched
   Swift.
4. Open the pull request against `main` and link the issue.

## License and CLA

The project is under the [GNU GPL v3](LICENSE). On your first pull request a bot will ask you to sign
a Contributor License Agreement. It lets your contribution also be distributed where the GPL alone
causes trouble, such as Apple's App Store, and lets the project change its license later if it ever
needs to. You keep the copyright of what you write.

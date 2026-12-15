# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- The code is open source under the GNU GPL v3.
- An `fdroid` build variant with no proprietary dependencies, for F-Droid and IzzyOnDroid. The
  `play` variant keeps the Google Play in-app review prompt.

### Fixed
- On iOS, changes made without a connection show up straight away instead of after about ten
  seconds: "not connected to the internet" is no longer retried, the same as a DNS failure on
  Android.
- Links inside a News article now open through the same http/https-only check as the rest of the
  app, instead of handing any scheme from the feed to the system.
- The share sheet for Bookmarks and Notes remembers the last folder or category even when the local
  cache is still empty when it opens.
- On Android, the date of a News article reads "12 Jan 2024" instead of "12 JAN 2024".

### Removed
- Unused code: the unfinished Maps module, the old login screen, and dead Kotlin and Swift helpers.
- 5.5 MB of background images that shipped with the Android app and nothing used.

## [1.0.0] - 2026-11-24

First release, on Google Play (Android). The iOS app is in this repository but not published yet.

### Added
- **Deck**: boards, lists and cards with drag and drop, labels, assignees, comments, attachments,
  due dates and board sharing.
- **Notes**: Markdown notes with categories and favorites, and conflict resolution.
- **Bookmarks**: nested folders, tags, search, trash, and saving links from the Android share menu.
- **News**: RSS folders and feeds, unread and starred items.
- Offline-first writes in Deck, Notes and Bookmarks: changes are saved locally and synced later.
- Phone and tablet layouts, Material 3 theming and dark mode.
- Sign-in with Nextcloud Login Flow v2, app passwords or a QR code.

[Unreleased]: https://github.com/DesarrolloAntonio/apps-for-nextcloud/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/DesarrolloAntonio/apps-for-nextcloud/releases/tag/v1.0.0

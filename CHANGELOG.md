# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Offline-first **writes** for Bookmarks: optimistic create/update/delete for bookmarks and folders, with logical-FK reconciliation and a sync-pending badge.
- Translation scaffolding (Crowdin) and a contributor guide for localizing the app (es/de/fr).
- Open-source community files: README, contributing guide, code of conduct, security policy, issue/PR templates, funding config.

### Changed
- Sidebar counts now reflect optimistic offline edits.

## [1.0.0] - Unreleased

> First public release (target). Replace the date when tagging `v1.0.0`.

### Added
- Initial release of the **NextcloudApps** client suite for Nextcloud, native on **Android** (Compose Multiplatform) and **iOS** (SwiftUI) over a shared Kotlin Multiplatform core.
- **Deck**: Kanban boards, stacks and cards with drag-and-drop, labels, assignees, comments, attachments, due dates and board sharing.
- **Notes**: Markdown notes with categories and favorites, plus deferred conflict resolution.
- **Bookmarks**: nested folders, tags, search, trash, and an Android share-sheet integration.
- **News**: RSS folders and feeds with mark-as-read and starred items.
- **Offline-first writes** across Deck/Notes/Bookmarks (optimistic Room cache + per-entity `syncStatus` + SyncManagers).
- Adaptive phone / tablet / iPad layouts and Material 3 theming with dark mode.
- Authentication via Nextcloud Login Flow v2 + app passwords, with multi-account support.

[Unreleased]: https://github.com/DesarrolloAntonio/NextcloudApps/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/DesarrolloAntonio/NextcloudApps/releases/tag/v1.0.0

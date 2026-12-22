# Apps for Nextcloud

![Apps for Nextcloud](art/feature-graphic.png)

One app for four Nextcloud apps: **Deck**, **Notes**, **Bookmarks** and **News**. It talks to your
own Nextcloud server, works offline and syncs when the connection comes back.

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.desarrollodroide.nextcloudapps)
· F-Droid and IzzyOnDroid: on the way
· [Website](https://nextcloudapps.desarrollodroide.es)

| Deck | Notes | News | Bookmarks |
|---|---|---|---|
| ![Deck](art/deck.png) | ![Notes](art/notes.png) | ![News](art/news.png) | ![Bookmarks](art/bookmarks.png) |

## What it does

- **Deck:** boards, lists and cards with labels, due dates, assignees, comments and attachments.
  Drag cards between lists, filter, archive, and see everything that's due soon in one place.
- **Notes:** Markdown notes with categories, search and a reading mode.
- **Bookmarks:** folders, tags, search, the trash, and saving links from any app through the share
  menu.
- **News:** your RSS feeds and folders, unread and starred, read offline.

You can create and edit cards, notes and bookmarks without a connection; the changes upload when the
network is back. Each module works on its own, so you only need the server apps you actually use.
Tablets get two-pane layouts.

## What you need

A phone or tablet with Android 12 or later, and a Nextcloud server with Deck, Notes, Bookmarks or
News installed. Nothing else goes on the server.

The iOS app lives in this repository too (`iosApp/`, SwiftUI) and needs iOS 26 or later. It isn't on
the App Store yet, but you can build it yourself with Xcode.

## Privacy

Your data goes only to the Nextcloud server you sign in to. There are no ads, no tracking and no
analytics, and you don't need an account with me. The details are in the
[privacy policy](https://nextcloudapps.desarrollodroide.es/privacy/).

## Building it

Android: JDK 17 and Android Studio, then `./gradlew :composeApp:installPlayDebug`. There are two
variants: `play`, with the Google Play review prompt, and `fdroid`, with nothing proprietary.
iOS: open `iosApp/iosApp.xcodeproj` in Xcode and run.

It's Kotlin Multiplatform with Clean Architecture. Models, networking (Ktor), the database (Room),
use cases and ViewModels are shared; the UI is Jetpack Compose on Android and SwiftUI on iOS. The
[contributing guide](CONTRIBUTING.md) explains the layout and the conventions.

## Contributing

Bug reports, ideas and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first.
Questions go to [Discussions](https://github.com/DesarrolloAntonio/apps-for-nextcloud/discussions),
security problems to [SECURITY.md](SECURITY.md).

## How it's made

This is a one-person project. AI tools helped write the code, as they do in many apps today. Every
release is tested on real devices against a real Nextcloud server.

## License

[GNU General Public License v3](LICENSE). Contributions need a CLA; the bot asks on your first pull
request, and [CONTRIBUTING.md](CONTRIBUTING.md) explains why.

Apps for Nextcloud is an independent app. It isn't affiliated with or endorsed by Nextcloud GmbH.
Nextcloud is a trademark of Nextcloud GmbH.

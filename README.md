# Apps for Nextcloud

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="art/banner-dark.webp">
  <img src="art/banner.webp" alt="Apps for Nextcloud on a tablet, a foldable, an Android phone and an iPhone">
</picture>

One app for six things of your Nextcloud: **Deck**, **Notes**, **Tasks**, **Bookmarks**, **News** and **Tripbook**.
It talks to your own server, works offline and syncs when the connection comes back.

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.desarrollodroide.nextcloudapps)
· F-Droid and IzzyOnDroid: on the way
· [Website](https://nextcloudapps.desarrollodroide.es)

## What it does

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="art/deck.webp" alt="A Deck board with cover pictures, and a card with its labels, due date and checklist">
      <br><b>Deck.</b> Boards, lists and cards with labels, due dates, assignees, comments and attachments.
      Drag cards between lists, filter, archive, and see everything that's due soon in one place.
    </td>
    <td width="50%" valign="top">
      <img src="art/notes.webp" alt="The list of notes with its categories, and a checklist in Markdown">
      <br><b>Notes.</b> Markdown notes with categories, search and a reading mode.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <img src="art/news.webp" alt="The articles of a feed with their pictures, and one of them open, in the dark theme">
      <br><b>News.</b> Your RSS feeds and folders, unread and starred, read offline.
    </td>
    <td valign="top">
      <img src="art/bookmarks.webp" alt="The bookmarks with the icon of each site and their tags, as a list and as a grid">
      <br><b>Bookmarks.</b> Folders, tags, search, the trash, and saving links from any app through the share
      menu.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <img src="art/tasks.webp" alt="A list of tasks with its subtasks, dates and tags, on a phone and on a tablet">
      <br><b>Tasks.</b> Your task lists and the shared ones, with subtasks, dates, priority, tags and the tasks that
      repeat. The server needs no app for it: they are the same as in Nextcloud Tasks, Tasks.org or Thunderbird.
    </td>
    <td valign="top">
      <img src="art/tripbook.webp" alt="A trip to Lisbon with its map, its days and its photos, and the places as a gallery">
      <br><b>Tripbook.</b> Your places with their photos and collections, and your trips day by day on a map. A trip can
      be kept on the device to use it without a connection.
    </td>
  </tr>
</table>

You can create and edit cards, notes, tasks, bookmarks, places and trips without a connection; the changes
upload when the network is back. Each module works on its own, so you only need the server apps you actually use.

### Tablets and foldables

The list and what you opened, side by side.

![Tripbook on a tablet and Deck on an open foldable](art/big-screens.webp)

### iPhone and iPad

A native app in SwiftUI. The storage and the sync are the same code as on Android, so it works offline too.

![Deck on an iPad, with the home screen and the bookmarks on an iPhone at its sides](art/ios.webp)

### Your colours

Nine palettes on Android, or the colours of your wallpaper, in light and dark.

![The same list of boards in six palettes](art/colours.webp)

## What you need

A phone or tablet with Android 12 or later, and a Nextcloud server with the apps you want to use
installed: Deck, Notes, Bookmarks, News or Tripbook. Nothing else goes on the server.

The iOS app lives in this repository too (`iosApp/`, SwiftUI) and needs iOS 26 or later. It isn't on
the App Store yet, but you can build it yourself with Xcode.

## Privacy

Your data goes only to the Nextcloud server you sign in to. There are two exceptions, both in Tripbook and
without your session: the map comes from OpenFreeMap, which sees the area you look at, and the photos it can suggest for a
place are shown from Wikimedia. There are no ads, no tracking and no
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

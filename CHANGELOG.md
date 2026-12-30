# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.2.0]

### Added
- Tasks: the task lists of your Nextcloud, your own and the ones shared with you. What is for today and
  for the next days, and what can be done already. Subtasks, notes, dates, how it repeats, reminders, priority, status,
  progress, location, link, tags and who sees it, with search, filters by tags and ten orders, one of them by hand.
  Tasks can be pinned, duplicated and put inside others, and several lines that are pasted are a task each. Everything
  can be changed without a connection, and when the same thing was changed elsewhere it asks. The server needs no app
  for it, and what other apps wrote in a task is kept.
- Tasks: the lists are created, edited, put in order, shared, exported and deleted, and what is deleted can be recovered
  from the trash bin.
- Tripbook: your places with their photos, notes and collections, and your trips day by day with their map. They can be
  written without a connection, and a trip can be kept on the device to use it without one. The map comes from
  OpenFreeMap.

### Changed
- Deck: what is done in a board is saved on the device before anything else, and goes up later. Before, with a server that
  did not answer, a change took up to half a minute to be seen, and was lost if the app was closed meanwhile.
- Deck: a card that somebody else deleted comes back when a text of it had been changed here, with a connection too.
- News: in a new device the starred articles come first, whatever their age.
- Deck, Bookmarks, News and Notes say that the server does not have their app, or has it turned off, and where to get it.
  Before, all there was to read was a 404.
- The screens of all the apps share their bars, search fields, empty states and dialogs.

### Fixed
- Signing in with an email, or with the name written in another way, no longer takes your boards and folders for the ones of
  somebody else: "Assign to me" works, and a comment is not sent twice when its answer is lost.
- Logging out while something was being downloaded or uploaded no longer leaves part of the account on the device.
- On Android, signing in again after the device lost the key of the saved session no longer fails now and then.
- Deck: a board without lists opens without a connection. Before, it said that it had not been downloaded.
- Deck: two attachments with the same number, one of Deck and one of Files, no longer take the place of each other.
- Deck: an attachment goes to the board of its card, although another board is opened while it goes up.
- Deck: transferring a board no longer says that the session is over.
- News: it no longer jumps to a feed when the first download ends with the list of all the articles open.
- News: accented letters and symbols that a page writes with a name, such as `&eacute;`, are shown as they are.
- On iOS, a very long note no longer freezes the list of notes.
- Signing in: the tick of a server that answers is no longer left there for another address written afterwards.

## [1.1.0]

### Added
- The code is open source under the GNU GPL v3.
- An `fdroid` build variant with no proprietary dependencies, for F-Droid and IzzyOnDroid. The
  `play` variant keeps the Google Play in-app review prompt.
- The app is in Spanish too. It follows the language of the device, and it can be changed for this app
  only in the system settings. More translations are welcome: the texts are in string resources on
  Android and in string catalogs on iOS.

### Changed
- On Android, the dates in News and Notes are written as in the language of the device, as on iOS.
- On iOS, the dialog to discard a change that is waiting to be uploaded says what will happen to it,
  which depends on the change, as on Android.

### Fixed
- Signing in again with another account, or with the same one written in another way, no longer deletes without asking what
  had not been uploaded: it says how many changes there are, and it can be cancelled. That warning, and the one of logging
  out, also count the notes that wait for you to choose a version.
- While the server is being updated, or is off, saving something no longer waits for minutes: it is kept and goes up later.
- On Android, what could not be uploaded in the background is tried again also when only one of the apps had failed.
- When an update of Nextcloud leaves Deck, Notes, News or Bookmarks switched off on the server, what was waiting to go up
  waits until the app is back. Before, part of it was taken for deleted by somebody else and thrown away.
- Bookmarks: saving an address again after deleting it without a connection no longer loses it, and changing the address of a
  bookmark and saving the old one again leaves two, not one.
- Bookmarks: saving an address that was already there no longer erases its title and its description. In a new bookmark, what
  is left blank is filled in by the server with what the page says.
- Bookmarks: with a connection that breaks halfway, a new folder is no longer created twice, and what is deleted here no longer
  comes back.
- Bookmarks: renaming a folder without a connection no longer takes it back from where it was moved on the web, nor does moving
  it take away its new name.
- Bookmarks: what is deleted on the web no longer stays on the device when it had a change waiting here.
- Bookmarks: a tag put again after deleting or renaming it stays.
- Bookmarks: a tag with a slash in its name can be renamed and deleted.
- Notes: with a connection that breaks halfway, a new note is no longer created twice, and neither is one that was deleted
  elsewhere while it was being written here.
- Notes: going on writing after the server did not answer is no longer a conflict with one's own text, and neither is a star
  or a category that somebody else changes in the meantime.
- Notes: what is written, shared or deleted while a request is on its way is no longer lost, and choosing one's own version
  of a conflict no longer replaces a newer text that had not been shown.
- Notes: a note that the server cannot read for a moment no longer shows the error as its text nor becomes read-only.
- Notes: signing out while a new note is going up no longer deletes it from the server the next time.
- Notes: the title is no longer changed while it is being written by the one that the server makes of it, without a space at
  the end, for example.
- News: deleting a folder also deleted its feeds on the server, with all their articles and starred ones,
  although the app said that they were kept. Now they are taken out of the folder before deleting it.
- News: after deleting a folder on the web, the app could not sync until the server purged it.
- News: articles that never arrived if the first download was interrupted and one of the old ones was read
  on the web before resuming it. The missing ones are downloaded once, the first time News is opened.
- News: what is read or starred on the web arrives also when it happens during a sync or when the same
  article has something waiting to be uploaded, and what is marked here during a sync is no longer undone.
- News: a star on an old article that the server no longer has is not taken off by the next sync.
- News: marking thousands of articles as read is uploaded in parts, so an interruption does not start over.
- Deleting a board said that it could be restored from Deck in the browser, which has no place for it.
  Now it says that it can't be undone from the app.
- On iOS, VoiceOver reads "Settings" on the settings buttons, instead of the name of the drawing.
- On Android, the time and the icons of the status bar can be read on the login screen. In the dark theme its
  background is dark too, so the title can be read as well.
- On Android, the bar of the bookmarks selection (cancel, move, delete…) no longer hides under the status
  bar on phones with a tall one, where it could not be tapped.
- On iOS, changes made without a connection show up straight away instead of after about ten
  seconds: "not connected to the internet" is no longer retried, the same as a DNS failure on
  Android.
- Links inside a News article now open through the same http/https-only check as the rest of the
  app, instead of handing any scheme from the feed to the system.
- The share sheet for Bookmarks and Notes remembers the last folder or category even when the local
  cache is still empty when it opens.
- On Android, the date of a News article reads "12 Jan 2024" instead of "12 JAN 2024".
- Deck: refreshing the list of boards no longer takes the labels off the cards stored on the device,
  nor discards lists, labels and renames that were still waiting to be uploaded.
- Deck: creating a board or a list no longer deletes another one with the same name that was created
  offline.
- Deck: when the server rejects creating a board, copying a card or moving a card, the app says so and
  undoes the change instead of keeping it as pending.
- Deck: two copies of a card made offline in a row are both kept, and copying a card that has not been
  uploaded yet waits for it.
- Deck: moving a card offline uploads only its position, so it no longer overwrites what was changed on
  the web.
- Deck: an attachment deleted on the server disappears from the app too, and lists pending in any board
  are included in the number of pending changes.
- Deck: a board created offline stays at the top of the list once uploaded, instead of jumping to the end.
- Deck: a change made offline to a card that somebody moved, archived or deleted meanwhile is uploaded, without undoing
  what they did. Before, it took the card back to its old list or stayed pending forever. If somebody deleted the card,
  what was written in it brings it back.
- Deck: when the connection drops in the middle of an upload, cards, copies, lists and comments no longer appear twice,
  and labels no longer stay pending forever.
- Deck: a card written in a list that somebody deleted is no longer lost: the list is made again with it.
- Deck: the labels of a board created offline, and the copies of a card to a list created offline, are uploaded too.
- Deck: what is edited, moved or deleted while the app is uploading is kept.
- Deck: a card, a list or a board made offline is no longer made twice when the app is closed right while it goes up.
- Deck: a card deleted while something written in it was still being saved no longer comes back.
- Deck: a new board is no longer mistaken for one with the same name that is in the trash of the server.
- Bookmarks: moving a bookmark to a folder that had been deleted on the web no longer deletes the bookmark for good.
  The server does that and answers that all went well; the app now checks the folder first.
- Bookmarks: moving a bookmark out of a folder that somebody shares with you no longer deletes it, for them too.
- Bookmarks: what the server does not accept (an address that another bookmark has, a folder that no longer exists,
  a folder that cannot be deleted) is undone and told, instead of saying that it is saved.
- Bookmarks: deleting a folder takes its bookmarks off the list at once, and the text that asks no longer says that
  they stay: they come back when the folder is restored.
- Bookmarks: two quick changes to the same bookmark, or one made while it is being uploaded, are both kept.
- Bookmarks: a folder created offline can have others inside, and deleting it no longer leaves its bookmarks
  pending forever and out of sight.
- Bookmarks: opening it no longer asks the server about every folder that others share with you at the same time. With
  many of them, a small server could stop answering.
- Bookmarks: a slow server has more time to send the list, and the text of the saved pages, which nothing showed, is no
  longer stored on the device.
- Bookmarks: in the dialog to share a folder, the people and the link of the folder opened before no longer show up,
  where removing one of them removed it from the other folder.
- Bookmarks: a tag that contains `|`, a backslash or a comma is no longer changed or split in two.
- Bookmarks: moving a folder that was renamed offline no longer loses the new name.
- Bookmarks: a folder can be moved inside another one without a connection.
- Deck: renaming, archiving or moving a board or a list no longer undoes the name, the colour or the place it was given
  on the web.
- Deck: the cover of a card follows the server when its picture is replaced by another there.
- Deck: sharing a board with a group works. It was shared with a person of that name, who does not exist, without saying
  anything. Groups are no longer offered as somebody to assign a card to.
- Deck: discarding the pending delete or edit of a comment brings it back at once, with the text it had.
- Deck: on iOS, comments, lists, labels and people changed offline go up when refreshing the boards, also when nothing else
  is pending.
- Sharing to the app: a link that ends in a bracket, such as many of Wikipedia, is saved whole.
- Sharing to the app: "Add to card" adds to the description that the card has on the server. What had been written in it on
  the web was lost.
- Sharing to the app: with another account, the last board or folder used by the previous one is no longer chosen.
- Sharing to the app: on iOS, looking for the title of a link no longer downloads the whole file it points to.
- On Android, the app no longer closes on every start when the phone has lost the key of the stored session, as it can
  happen after cloning it to a new one. It asks to sign in.
- Signing out also deletes the app's password from the server, for the sessions started from this version on.
- News: articles load from slow servers too, where the download was cut off after 20 seconds. If the
  first download is interrupted, coming back to News completes it.
- Deck: a comment that could not be sent, or a description half written when the screen rotates or
  closes, is no longer lost.
- Deck: dragging a card while a filter is on leaves it where it was dropped, and boards shared as
  read-only no longer offer changes that the server rejects.
- Deck: on iOS, boards with changes waiting to be uploaded say so.
- Deck: cancelling the pending delete of a card brings it back instead of removing it from the device.
- Deck: changes made offline are no longer uploaded twice when the app reconnects and refreshes at the same time,
  and a copied card is not copied again when its dates could not be set.
- Deck: a list, label or card created while the board is refreshing no longer disappears.
- Deck: an answer to a comment written offline goes up as an answer, and cards with more than 100 comments show
  all of them.
- Deck: a card created in a list that has not been uploaded yet waits for it instead of failing, and an edit made
  with a bad connection no longer overwrites what was changed on the web.
- Deck: the formatting buttons of a description write at the cursor instead of at the end.
- Notes: typing never waits for the connection. The note is saved on the device and uploaded afterwards,
  so text is no longer lost, nor the note duplicated, when both things happened at once.
- Notes: if the same note changes on the web while it is being edited, both versions are kept for you to
  choose. "Keep both" no longer loses yours when the connection fails.
- Notes: what was written offline in a note that has become read-only is kept in a new note, and the app says so.
- Notes: deleting offline a note that the server does not let you delete brings it back and says so, instead of
  hiding it and leaving the delete pending forever.
- Notes: after a connection lost halfway, a new note is no longer duplicated, nor mixed up with another one with the
  same title, nor comes back after deleting it.
- Notes: "Change category" from the list no longer opens the note, and rotating the phone no longer leaves
  the editor.
- Notes: on iPhone, going back after editing a note returns to the list instead of leaving Notes.
- Bookmarks: leaving the trash or another filter before it loads no longer mixes its contents with the
  next screen.
- Bookmarks: a folder shared as read-only is no longer offered as a destination, and what is inside a
  folder shared with write access can be changed too.
- Bookmarks: moving several bookmarks no longer leaves copies in the trash, and sorting works in Archived
  and Untagged.
- Bookmarks: on Android, a new bookmark shows at the top at once, also in the grid, instead of hidden behind the
  header.
- Bookmarks: searching inside a folder also finds its subfolders, and opening a bookmark updates its number
  of visits at once.
- News: "mark as read when scrolling" only marks the articles that have been on screen.
- News: searching in Unread only finds unread articles, the arrows between articles work in "All", and the
  notice of an error can be closed.
- News: an article that arrives while the app refreshes no longer marks the oldest unread one of its feed as read.
- News: a feed that has just been added shows its articles at once, instead of looking empty until the next refresh.
- News: without a connection, the app says that the articles on screen are the saved ones.
- News: the order chosen in the list of articles is kept, the same as in the settings.
- News: searching inside a feed or a folder only shows its articles, and "Mark all as read" during a search only marks
  what has been found.
- News: the name of the author is shown in feeds that send it between line breaks, such as Ars Technica.
- News: deleting a feed with the Unread filter on takes its articles off the list.
- News: images from addresses such as `static.example.com` are shown again.
- Sign-in: closing the browser window right after authorising the app still signs you in.
- Sign-in: an address typed with `http://` whose server sends to `https://` is used over `https://` from then on.
  Nothing could be saved on the server, and the password travelled unencrypted.
- Sign-in: on iOS, servers without a certificate can be used too, with the same warning as on Android.
- Sign-in: IPv6 addresses, names with an underscore or letters such as `ñ`, and `HTTP://` in capitals are accepted.
- Sign-in: when the server sends the sign-in to an address that cannot be reached, the message no longer says that the
  browser part went well, and on iOS "could not connect" is said in plain words.
- When the server cannot be reached the app says so, instead of showing the technical text with its address.
- Creating something over a slow connection no longer leaves several copies on the server.
- Deck: attachments that take more than 30 seconds to upload arrive.
- Signing out also deletes the images that had been downloaded.
- On iOS, changes waiting to be uploaded go up in the background also with the phone locked, and Deck no longer opens
  empty afterwards.
- Signing in with another account after the session ends deletes what was left of the previous one on the device.
  Its boards were shown to the new account, and its pending changes were uploaded there.
- The app no longer closes when opening a link on a device without a browser.
- Lists sometimes stopped updating until the app was restarted, after leaving a section while it was still
  loading. Room is updated to 2.8.5, which fixes it.
- Deck: deleting a board, a list, a label or a card that no longer exists on the server no longer stays
  waiting to be uploaded forever.
- Deck: the checkboxes of a description written on Windows can be ticked.
- On iOS, the app opens with the saved session even if the server cannot be reached, instead of showing the
  login. When the server rejects the session, it says so and offers to sign in again, keeping the data.
- Deck: on iOS, changes to a card opened from Upcoming Cards are saved, a half-written description survives
  switching tabs, and ticking several checkboxes quickly keeps them all.
- Deck: on iOS, deleting a card or a list asks first, boards shared as read-only no longer offer changes, and
  compact mode works.
- Deck: on iPad, refreshing the boards no longer closes the open card, and the board follows its new name.
- Deck: on iPad, choosing another board closes the open card. It stayed on screen, and its changes went to the
  wrong board.
- Notes: on iOS, a note shared as read-only says so and cannot be edited, and what changed on the web shows
  when coming back to Notes.
- Bookmarks: on iOS, an address without `https://` is completed instead of rejected, and going back from a
  subfolder goes up one folder.
- Bookmarks: on iOS, the trash restores or deletes folders instead of opening them, and asks before deleting
  for good.
- News: on iOS, "Sort order" and "Open links in Safari" work, and "Mark all as read" in Starred or in a search
  only marks what is listed.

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

[Unreleased]: https://github.com/DesarrolloAntonio/apps-for-nextcloud/compare/v1.2.0...HEAD
[1.2.0]: https://github.com/DesarrolloAntonio/apps-for-nextcloud/compare/v1.0.0...v1.2.0
[1.0.0]: https://github.com/DesarrolloAntonio/apps-for-nextcloud/releases/tag/v1.0.0

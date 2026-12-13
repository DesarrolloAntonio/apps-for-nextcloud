# compose-reorderable

The drag and drop behind Deck: reordering cards inside a list, moving them between lists, and
reordering the lists themselves, with auto-scroll near the edges. It's a Kotlin Multiplatform
library included as a composite build (`includeBuild("compose-reorderable")` in the root
`settings.gradle.kts`), so it compiles with the app and isn't published anywhere.

- `ReorderContainer` + `ReorderState`: one `LazyColumn` or `LazyRow`.
- `KanbanReorderContainer` + `KanbanReorderState`: a board, cards in columns and the columns in a row.

Gestures are detected once, on the container that wraps the content, and each item only reports
its coordinates. That avoids pointer-input fights with the lazy lists.

## Credits and licence

The approach (one gesture detector for the whole board, a registry of coordinates, and swaps
decided by comparing the centre of the dragged item with the centre of its neighbour) follows the
one in [KanOne](https://github.com/EduCost/KanOne) by EduCost, also GPL-3.0. The code was written
for this project.

Part of Apps for Nextcloud, under the same [GNU GPL v3](../LICENSE).

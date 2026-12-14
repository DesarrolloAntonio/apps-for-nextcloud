package com.desarrollodroide.nextcloudapps.common.utils

/**
 * "1 member", not "1 members".
 *
 * Many call sites used to concatenate the count with a fixed plural, so a single item read
 * "1 members", "1 cards", "1 items waiting to sync", "Move 1 bookmarks"… This is the one place
 * for that condition.
 *
 * It only covers regular English plurals. When the app is localized this has to move to
 * `plurals.xml` / `stringsdict`, the only thing that knows languages with more than two forms;
 * until then it avoids the bug without pretending to solve i18n.
 *
 * @param plural for irregular words — `count(1, "entry", "entries")`.
 */
fun pluralize(count: Int, singular: String, plural: String = singular + "s"): String =
    if (count == 1) singular else plural

/** The usual case: the number and its noun. `countOf(1, "member")` → "1 member". */
fun countOf(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${pluralize(count, singular, plural)}"

/**
 * The number for a badge or a chip, capped: `1000` → "999+".
 *
 * One rule everywhere, so the same counter never shows two different formats on one screen:
 * below the cap, the exact number; above it, "999+". Prose text ("4102 unread") keeps the exact
 * number on purpose: there is no space to save there and the real figure is useful.
 */
fun compactCount(count: Int, max: Int = 999): String =
    if (count > max) "$max+" else count.toString()

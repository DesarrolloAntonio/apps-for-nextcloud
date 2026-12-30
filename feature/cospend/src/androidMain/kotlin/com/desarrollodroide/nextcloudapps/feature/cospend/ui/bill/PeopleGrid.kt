package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import kotlin.math.ceil

private const val MOST_COLUMNS = 4

/** With fewer, a very long name would take a whole row: from here on it is cut. */
private const val FEWEST_COLUMNS_FOR_NAMES = 2
private val GAP = 6.dp

/**
 * How many go in each row, all as wide, for the widest one not to be cut. There is always one, however wide it is.
 *
 * @param room what the row has, and [gap] what goes between two of them.
 */
internal fun columnsFor(count: Int, room: Int, gap: Int, widest: Int): Int =
    (count.coerceIn(1, MOST_COLUMNS) downTo 1).firstOrNull { (room - gap * (it - 1)) / it >= widest } ?: 1

/**
 * The members in rows, as many in each one as their names and their amounts leave.
 *
 * @param padding what [cell] has at both sides of its text.
 */
@Composable
internal fun PeopleGrid(
    members: List<CospendMember>,
    names: List<String>,
    nameStyle: TextStyle,
    padding: Dp,
    modifier: Modifier = Modifier,
    amounts: List<String> = emptyList(),
    amountStyle: TextStyle = nameStyle,
    cell: @Composable (CospendMember, Modifier) -> Unit,
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val measurer = rememberTextMeasurer()
    val columns = with(LocalDensity.current) {
        val sides = ceil(padding.toPx() * 2).toInt()
        fun columnsOf(texts: List<String>, style: TextStyle): Int {
            val widest = texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0
            return columnsFor(members.size, constraints.maxWidth, GAP.roundToPx(), widest + sides)
        }
        val fewest = members.size.coerceIn(1, FEWEST_COLUMNS_FOR_NAMES)
        minOf(columnsOf(names, nameStyle).coerceAtLeast(fewest), columnsOf(amounts, amountStyle))
    }
    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
        members.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(GAP), modifier = Modifier.fillMaxWidth()) {
                row.forEach { cell(it, Modifier.weight(1f)) }
                // The gaps of the last row, for the ones that are in it to be as wide as the others.
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

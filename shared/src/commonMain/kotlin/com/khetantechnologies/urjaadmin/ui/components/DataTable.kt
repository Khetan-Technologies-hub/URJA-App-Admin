package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass

/** One table column: header text, share of the free width, minimum width and cell renderer. */
class TableColumn<T>(
    val header: String,
    val minWidth: Dp,
    val weight: Float = 1f,
    val cell: @Composable (T) -> Unit,
)

/**
 * Dense data table. Rows are 40 dp on expanded (desktop) widths and 48 dp elsewhere. When the
 * columns' minimum widths do not fit, the table scrolls horizontally instead of squashing.
 *
 * Renders every row; for long lists, page or window the rows before passing them in.
 */
@Composable
fun <T> DataTable(
    columns: List<TableColumn<T>>,
    rows: List<T>,
    modifier: Modifier = Modifier,
) {
    val colors = UrjaTheme.colors
    val sizes = UrjaTheme.sizes
    val spacing = UrjaTheme.spacing
    val rowHeight = if (UrjaTheme.widthClass == WindowWidthClass.EXPANDED) sizes.tableRowExpanded else sizes.tableRowCompact
    Surface(
        modifier = modifier,
        shape = UrjaTheme.shapes.md,
        color = colors.surface,
        border = BorderStroke(sizes.border, colors.divider),
    ) {
        BoxWithConstraints {
            val minTotal = columns.fold(Dp(0f)) { acc, column -> acc + column.minWidth + spacing.md * 2 }
            val tableWidth = max(maxWidth, minTotal)
            Column(Modifier.horizontalScroll(rememberScrollState()).width(tableWidth)) {
                Row(
                    Modifier.fillMaxWidth().background(colors.surfaceAlt).heightIn(min = rowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    columns.forEach { column ->
                        Box(Modifier.weight(column.weight).padding(horizontal = spacing.md)) {
                            Text(
                                column.header,
                                style = UrjaTheme.type.label,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                    }
                }
                rows.forEach { row ->
                    HorizontalDivider(thickness = sizes.border, color = colors.divider)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = rowHeight).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        columns.forEach { column ->
                            Box(
                                Modifier.weight(column.weight).padding(horizontal = spacing.md, vertical = spacing.xs),
                                contentAlignment = Alignment.CenterStart,
                            ) { column.cell(row) }
                        }
                    }
                }
            }
        }
    }
}

/** Standard text cell for [DataTable]. */
@Composable
fun TableText(text: String, monospace: Boolean = false) {
    Text(
        text,
        style = if (monospace) UrjaTheme.type.mono else UrjaTheme.type.bodySmall,
        color = UrjaTheme.colors.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

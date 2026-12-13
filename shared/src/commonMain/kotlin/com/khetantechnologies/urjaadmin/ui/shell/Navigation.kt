package com.khetantechnologies.urjaadmin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.ui.theme.UrjaSizes
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.widthClassFor

internal fun Section.icon(): ImageVector = when (this) {
    Section.MATCHES -> Icons.Default.DateRange
    Section.SCHEDULE -> Icons.AutoMirrored.Filled.List
    Section.ANNOUNCEMENTS -> Icons.Default.Notifications
    Section.LEADERBOARD -> Icons.Default.Star
    Section.REDEMPTION -> Icons.Default.ShoppingCart
    Section.CONTENT -> Icons.Default.Edit
}

internal fun roleLabel(role: AdminRole?): String =
    LocalizationRegistry.t(role?.labelKey ?: Strings.role_none)

/** The fest wordmark in the rail; a logotype, not translated copy. */
private const val BRAND_MARK = "U'27"

/** Where the section navigation sits. */
internal enum class NavLayout { BOTTOM_BAR, RAIL, SIDEBAR }

/**
 * Picks the navigation for a window.
 * - Phones and tablets (touch): bottom bar in portrait, rail in landscape.
 * - Desktop windows (pointer): bottom bar when narrow, rail at medium widths, sidebar when wide.
 */
internal fun navLayoutFor(width: Dp, height: Dp, desktop: Boolean, sizes: UrjaSizes = UrjaSizes()): NavLayout {
    val widthClass = widthClassFor(width, sizes)
    return when {
        widthClass == WindowWidthClass.COMPACT && (desktop || height >= width) -> NavLayout.BOTTOM_BAR
        !desktop -> if (height >= width) NavLayout.BOTTOM_BAR else NavLayout.RAIL
        widthClass == WindowWidthClass.MEDIUM -> NavLayout.RAIL
        else -> NavLayout.SIDEBAR
    }
}

/**
 * Side navigation (Desktop and landscape tablets): a fixed-width rail with the U'27 mark on top
 * and stacked icon-over-label items, the selected one in a [UrjaTheme.colors.navSelected] pill.
 * Wide enough for the longest label on one line, growing with the font size; beyond that the label
 * ellipsizes and the full text stays in semantics.
 */
@Composable
internal fun Rail(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    Column(
        Modifier
            .widthIn(min = UrjaTheme.sizes.railWidth)
            .width(IntrinsicSize.Max)
            .fillMaxHeight()
            .background(colors.navBackground)
            .padding(vertical = spacing.lg, horizontal = spacing.sm)
            .selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text(
            BRAND_MARK,
            style = UrjaTheme.type.brand,
            color = colors.primary,
            modifier = Modifier.padding(bottom = spacing.md),
        )
        sections.forEach { section ->
            val isSelected = section == selected
            val content = if (isSelected) colors.onNavSelected else colors.navContentMuted
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = UrjaTheme.sizes.touchTarget)
                    .clip(UrjaTheme.shapes.md)
                    .background(if (isSelected) colors.navSelected else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(section) })
                    .padding(horizontal = spacing.xs, vertical = spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterVertically),
            ) {
                Icon(section.icon(), contentDescription = null, tint = content, modifier = Modifier.size(UrjaTheme.sizes.icon))
                Text(
                    LocalizationRegistry.t(section.titleKey),
                    style = UrjaTheme.type.caption.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The Desktop navigation rail with its right hairline, as drawn in the canvas. */
@Composable
internal fun Sidebar(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    Row(Modifier.fillMaxHeight()) {
        Rail(sections, selected, onSelect)
        VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
    }
}

/** Bottom navigation for phones, tablets in portrait and narrow desktop windows; items share the full width. */
@Composable
internal fun BottomBar(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    val colors = UrjaTheme.colors
    Column {
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = colors.divider)
        NavigationBar(containerColor = colors.surface, contentColor = colors.textPrimary, tonalElevation = UrjaTheme.sizes.noElevation) {
            sections.forEach { section ->
                NavigationBarItem(
                    selected = section == selected,
                    onClick = { onSelect(section) },
                    icon = { Icon(section.icon(), contentDescription = null) },
                    label = {
                        Text(
                            LocalizationRegistry.t(section.titleKey),
                            style = UrjaTheme.type.caption.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onNavSelected,
                        selectedTextColor = colors.onNavSelected,
                        indicatorColor = colors.navSelected,
                        unselectedIconColor = colors.textMuted,
                        unselectedTextColor = colors.textMuted,
                    ),
                )
            }
        }
    }
}

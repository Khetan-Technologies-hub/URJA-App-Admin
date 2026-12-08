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
import androidx.compose.ui.unit.Dp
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
    Section.ANNOUNCEMENTS -> Icons.Default.Notifications
    Section.LEADERBOARD -> Icons.Default.Star
    Section.REDEMPTION -> Icons.Default.ShoppingCart
    Section.CONTENT -> Icons.Default.Edit
}

internal fun roleLabel(role: AdminRole?): String =
    LocalizationRegistry.t(role?.labelKey ?: Strings.role_none)

/** Four era accents in fest order: the app's brand mark. Decorative. */
@Composable
internal fun EraStripe(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(UrjaTheme.sizes.eraStripeHeight)) {
        UrjaTheme.colors.eraStripe.forEach { color ->
            Box(Modifier.weight(1f).fillMaxHeight().background(color))
        }
    }
}

/** Expanded (desktop) navigation: dark sidebar with app name, role and sections. */
@Composable
internal fun Sidebar(
    sections: List<Section>,
    selected: Section?,
    role: AdminRole?,
    onSelect: (Section) -> Unit,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    Column(
        Modifier
            .width(UrjaTheme.sizes.sidebarWidth)
            .fillMaxHeight()
            .background(colors.navBackground),
    ) {
        EraStripe()
        Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(LocalizationRegistry.t(Strings.app_name), style = UrjaTheme.type.title, color = colors.navContent)
            Text(roleLabel(role), style = UrjaTheme.type.caption, color = colors.navContentMuted)
        }
        Column(
            Modifier.selectableGroup().padding(horizontal = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            sections.forEach { section ->
                val isSelected = section == selected
                val content = if (isSelected) colors.onNavSelected else colors.navContent
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = UrjaTheme.sizes.touchTarget)
                        .clip(UrjaTheme.shapes.md)
                        .background(if (isSelected) colors.navSelected else Color.Transparent)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(section) })
                        .padding(end = spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Box(
                        Modifier
                            .width(UrjaTheme.sizes.navIndicatorWidth)
                            .height(UrjaTheme.sizes.icon)
                            .background(if (isSelected) colors.navIndicator else Color.Transparent),
                    )
                    Icon(section.icon(), contentDescription = null, tint = content, modifier = Modifier.size(UrjaTheme.sizes.icon))
                    Text(LocalizationRegistry.t(section.titleKey), style = UrjaTheme.type.label, color = content)
                }
            }
        }
    }
}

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
 * Side navigation for tablets in landscape and medium desktop windows. The items share the full
 * height of the rail, and the rail is wide enough for the longest label on one line (growing with
 * the font size up to the sidebar width; beyond that the label ellipsizes, full text stays in semantics).
 */
@Composable
internal fun Rail(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    Column(
        Modifier
            // Grows to fit the longest label at large font sizes, up to the sidebar width.
            .widthIn(min = UrjaTheme.sizes.railWidth, max = UrjaTheme.sizes.sidebarWidth)
            .width(IntrinsicSize.Max)
            .fillMaxHeight()
            .background(colors.surface)
            .padding(vertical = spacing.sm)
            .selectableGroup(),
    ) {
        sections.forEach { section ->
            val isSelected = section == selected
            val content = if (isSelected) colors.primary else colors.textMuted
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .heightIn(min = UrjaTheme.sizes.touchTarget)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(section) })
                    .padding(horizontal = spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .clip(UrjaTheme.shapes.lg)
                        .background(if (isSelected) colors.primaryContainer else Color.Transparent)
                        .padding(horizontal = spacing.lg, vertical = spacing.xs),
                ) {
                    Icon(section.icon(), contentDescription = null, tint = content, modifier = Modifier.size(UrjaTheme.sizes.icon))
                }
                Text(
                    LocalizationRegistry.t(section.titleKey),
                    style = UrjaTheme.type.caption,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Bottom navigation for phones, tablets in portrait and narrow desktop windows; items share the full width. */
@Composable
internal fun BottomBar(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    val colors = UrjaTheme.colors
    NavigationBar(containerColor = colors.surface, contentColor = colors.textPrimary) {
        sections.forEach { section ->
            NavigationBarItem(
                selected = section == selected,
                onClick = { onSelect(section) },
                icon = { Icon(section.icon(), contentDescription = null) },
                label = {
                    Text(
                        LocalizationRegistry.t(section.titleKey),
                        style = UrjaTheme.type.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.primary,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer,
                    unselectedIconColor = colors.textMuted,
                    unselectedTextColor = colors.textMuted,
                ),
            )
        }
    }
}

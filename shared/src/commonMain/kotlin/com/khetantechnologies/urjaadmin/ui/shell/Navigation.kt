package com.khetantechnologies.urjaadmin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

internal fun Section.icon(): ImageVector = when (this) {
    Section.MATCHES -> Icons.Default.DateRange
    Section.ANNOUNCEMENTS -> Icons.Default.Notifications
    Section.LEADERBOARD -> Icons.Default.Star
    Section.REDEMPTION -> Icons.Default.ShoppingCart
    Section.ROLES -> Icons.Default.Lock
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

/** Medium (tablet, narrow desktop) navigation. */
@Composable
internal fun Rail(sections: List<Section>, selected: Section?, onSelect: (Section) -> Unit) {
    val colors = UrjaTheme.colors
    NavigationRail(containerColor = colors.surface, contentColor = colors.textPrimary) {
        sections.forEach { section ->
            NavigationRailItem(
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
                colors = NavigationRailItemDefaults.colors(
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

/** Compact (phone) navigation. */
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

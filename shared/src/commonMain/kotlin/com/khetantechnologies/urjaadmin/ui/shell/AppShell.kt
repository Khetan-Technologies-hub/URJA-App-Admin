package com.khetantechnologies.urjaadmin.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.navigation.visibleSections
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.screens.ComponentGallery
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.widthClassFor

/**
 * Adaptive frame around every screen: bottom bar on phones, rail on medium widths, sidebar on
 * desktop. Sections come from [visibleSections] for the current role.
 *
 * Until sign-in lands the role is a local preview, switchable from the top bar.
 */
@Composable
fun AppShell(initialRole: AdminRole? = AdminRole.OWNER) {
    var roleClaim by rememberSaveable { mutableStateOf(initialRole?.claimValue) }
    val role = AdminRole.fromClaim(roleClaim)
    val sections = visibleSections(role)
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = sections.firstOrNull { it.name == selectedName } ?: sections.firstOrNull()
    var showGallery by rememberSaveable { mutableStateOf(false) }
    val select: (Section) -> Unit = {
        selectedName = it.name
        showGallery = false
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthClass = widthClassFor(maxWidth, UrjaTheme.sizes)
        CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
            Scaffold(
                containerColor = UrjaTheme.colors.background,
                contentColor = UrjaTheme.colors.textPrimary,
                bottomBar = {
                    if (widthClass == WindowWidthClass.COMPACT && sections.isNotEmpty()) {
                        BottomBar(sections, selected.takeUnless { showGallery }, select)
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    if (sections.isNotEmpty()) {
                        when (widthClass) {
                            WindowWidthClass.EXPANDED -> Sidebar(sections, selected.takeUnless { showGallery }, role, select)
                            WindowWidthClass.MEDIUM -> {
                                Rail(sections, selected.takeUnless { showGallery }, select)
                                VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
                            }
                            WindowWidthClass.COMPACT -> Unit
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        val title = when {
                            showGallery -> LocalizationRegistry.t(Strings.gallery_title)
                            selected != null -> LocalizationRegistry.t(selected.titleKey)
                            else -> LocalizationRegistry.t(Strings.app_name)
                        }
                        TopBar(
                            title = title,
                            role = role,
                            onRoleChange = { roleClaim = it?.claimValue },
                            showBack = showGallery,
                            onBack = { showGallery = false },
                            onOpenGallery = { showGallery = true },
                        )
                        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                showGallery -> ComponentGallery()
                                selected == null -> EmptyState(
                                    title = LocalizationRegistry.t(Strings.access_denied_title),
                                    message = LocalizationRegistry.t(Strings.access_denied_body),
                                    icon = Icons.Default.Lock,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                                else -> EmptyState(
                                    message = LocalizationRegistry.t(
                                        Strings.section_placeholder,
                                        LocalizationRegistry.t(selected.titleKey),
                                    ),
                                    icon = selected.icon(),
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    role: AdminRole?,
    onRoleChange: (AdminRole?) -> Unit,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenGallery: () -> Unit,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.sm else spacing.lg
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = UrjaTheme.sizes.touchTarget)
            .padding(horizontal = gutter, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, LocalizationRegistry.t(Strings.action_back), tint = colors.textPrimary)
            }
        }
        Text(
            title,
            style = UrjaTheme.type.headline,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = spacing.sm).semantics { heading() },
        )
        RolePreviewMenu(role, onRoleChange)
        if (!showBack) {
            IconButton(onClick = onOpenGallery) {
                Icon(Icons.Default.Build, LocalizationRegistry.t(Strings.gallery_open), tint = colors.textSecondary)
            }
        }
    }
}

/** Stub role switcher until sign-in (ticket #5) supplies the real `role` claim. */
@Composable
private fun RolePreviewMenu(role: AdminRole?, onRoleChange: (AdminRole?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = UrjaTheme.colors
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = UrjaTheme.sizes.touchTarget)) {
            Icon(
                Icons.Default.AccountCircle,
                contentDescription = LocalizationRegistry.t(Strings.role_preview_hint),
                tint = colors.primary,
                modifier = Modifier.size(UrjaTheme.sizes.icon),
            )
            if (UrjaTheme.widthClass != WindowWidthClass.COMPACT) {
                Text(
                    LocalizationRegistry.t(Strings.role_preview_label, roleLabel(role)),
                    style = UrjaTheme.type.label,
                    color = colors.primary,
                    modifier = Modifier.padding(start = UrjaTheme.spacing.sm),
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.surface) {
            (AdminRole.entries + listOf<AdminRole?>(null)).forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            roleLabel(option),
                            style = UrjaTheme.type.body,
                            color = if (option == role) colors.primary else colors.textPrimary,
                        )
                    },
                    onClick = {
                        onRoleChange(option)
                        open = false
                    },
                    modifier = Modifier.heightIn(min = UrjaTheme.sizes.touchTarget),
                )
            }
        }
    }
}

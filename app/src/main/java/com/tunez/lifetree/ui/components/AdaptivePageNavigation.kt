package com.tunez.lifetree.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptivePageNavigation(
    wide: Boolean,
    sidebarVisible: Boolean,
    drawerState: DrawerState,
    gesturesEnabled: Boolean,
    sidebar: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            if (sidebarVisible) {
                Box(
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 16.dp, top = 16.dp, bottom = 16.dp)
                ) {
                    sidebar()
                }
            }
            Box(Modifier.weight(1f)) { content() }
        }
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = gesturesEnabled,
            drawerContent = { ModalDrawerSheet(modifier = Modifier.width(280.dp)) { sidebar() } },
            content = content
        )
    }
}

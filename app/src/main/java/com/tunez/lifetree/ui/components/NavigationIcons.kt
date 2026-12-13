package com.tunez.lifetree.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

internal enum class NavigationSymbol(val path: String) {
    Menu("M4 6H20 M4 12H20 M4 18H20"),
    Close("M6 6L18 18 M18 6L6 18"),
    Add("M12 5V19 M5 12H19"),
    ChevronLeft("M15 6L9 12L15 18"),
    ChevronRight("M9 6L15 12L9 18"),
    ChevronDown("M6 9L12 15L18 9"),
    More("M12 5H12.1 M12 12H12.1 M12 19H12.1"),
    Edit("M4 20L5 15L16 4L20 8L9 19Z M14 6L18 10"),
    Delete("M4 7H20 M9 7V4H15V7 M6 7L7 20H17L18 7 M10 10V17 M14 10V17"),
    Pin("M8 4H16 M9 4V10L6 13V14H18V13L15 10V4 M12 14V21"),
    Sort("M5 5V19 M2 16L5 19L8 16 M12 6H21 M12 12H18 M12 18H15"),
    Search("M16.5 10.5A6 6 0 1 1 4.5 10.5A6 6 0 1 1 16.5 10.5Z M15 15L20 20"),
    Dashboard("M4 4H10V10H4Z M14 4H20V10H14Z M4 14H10V20H4Z M14 14H20V20H14Z"),
    Tasks("M5 4H19A1 1 0 0 1 20 5V19A1 1 0 0 1 19 20H5A1 1 0 0 1 4 19V5A1 1 0 0 1 5 4Z M8 12L11 15L16 9"),
    Notes("M6 3H14L19 8V20A1 1 0 0 1 18 21H6A1 1 0 0 1 5 20V4A1 1 0 0 1 6 3Z M14 3V8H19 M8 12H16 M8 16H14"),
    Calendar("M5 5H19A1 1 0 0 1 20 6V19A1 1 0 0 1 19 20H5A1 1 0 0 1 4 19V6A1 1 0 0 1 5 5Z M8 3V7 M16 3V7 M4 10H20 M8 14H10 M14 14H16"),
    Knowledge("M12 6C9 4 6 4 3 5V18C6 17 9 17 12 19C15 17 18 17 21 18V5C18 4 15 4 12 6Z M12 6V19"),
    Statistics("M4 4V20H21 M8 16V12 M12 16V8 M16 16V10 M20 16V5"),
    Settings("M9 4L10 2H14L15 4L17 5L19 5L21 8L20 10V14L21 16L19 19H17L15 20L14 22H10L9 20L7 19H5L3 16L4 14V10L3 8L5 5H7Z M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12Z"),
    Check("M5 12L10 17L19 7")
}

@Composable
internal fun NavigationIcon(symbol: NavigationSymbol, color: Color = LocalContentColor.current) {
    val path = remember(symbol) { PathParser().parsePathString(symbol.path).toPath() }
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

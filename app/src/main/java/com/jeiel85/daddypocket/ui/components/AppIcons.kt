package com.jeiel85.daddypocket.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 굵기가 같은 선으로만 그린 아이콘. */
object AppIcons {
    private fun icon(name: String, data: String, filled: Boolean = false, mirror: Boolean = false, width: Float = 1.8f) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).addPath(
            pathData = addPathNodes(data),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val More by lazy { icon("more", "M4.5 7h15M4.5 12h15M4.5 17h15") }
    val Plus by lazy { icon("plus", "M12 5v14M5 12h14") }
    val Back by lazy { icon("back", "M15 5l-7 7 7 7", mirror = true) }
    val Forward by lazy { icon("forward", "M9 5l7 7-7 7", mirror = true) }
    val Close by lazy { icon("close", "M6 6l12 12M18 6L6 18") }
    val Calendar by lazy { icon("calendar", "M4 5.5h16v15H4zM4 10h16M8 3v4M16 3v4") }
    val Check by lazy { icon("check", "M5 12.500l4.500 4.500L19 7") }
    val Edit by lazy { icon("edit", "M4.500 19.500l1-4L16 5l3 3L8.500 18.500zM13.500 7.500l3 3") }
    val Trash by lazy { icon("trash", "M4.500 7h15M9.500 7V4h5v3M6.500 7l.8 13h9.400l.8-13M10.300 11v5.500M13.700 11v5.500") }
    val Search by lazy { icon("search", "M10.500 4.500a6 6 0 1 0 0 12a6 6 0 0 0 0-12zM15 15l5 5") }
    val Note by lazy { icon("note", "M3 6.500h18v11H3zM12 9.300a2.700 2.700 0 1 0 0 5.400a2.700 2.700 0 0 0 0-5.400zM6 12v.1M18 12v.1") }
    val Ledger by lazy { icon("ledger", "M5 4h14v16H5zM8.500 9h7M8.500 12.500h7M8.500 16h4") }
    val Card by lazy { icon("card", "M3 6h18v12.500H3zM3 10h18M6.500 15h4") }
    val Chart by lazy { icon("chart", "M4 20h16M7 16.500v-5M12 16.500v-10M17 16.500v-7") }
    val Paste by lazy { icon("paste", "M8.500 5H6v15.500h12V5h-2.500M8.500 3.500h7v3.500h-7zM9 12h6M9 15.500h4") }
    val Bell by lazy { icon("bell", "M6.500 16.500v-5.500a5.500 5.500 0 0 1 11 0v5.500l1.500 1.500H5zM10.500 20.500h3") }
}

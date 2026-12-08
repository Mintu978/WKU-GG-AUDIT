package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Compact 24dp Material icon builder used by the bundled 68-icon subset
 * (replacing the 65MB+ material-icons-extended DEX footprint for fast cold startup).
 */
internal fun buildMaterialIconVector(
    name: String,
    vararg paths: Pair<String, Boolean>,
    autoMirror: Boolean = false
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    )
    for ((pathData, evenOdd) in paths) {
        builder.addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = SolidColor(Color.Black)
        )
    }
    return builder.build()
}

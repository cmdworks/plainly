package dev.plainly.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Drawn with one line on a 24 by 24 grid; an app's own sign also has the dot. */
enum class Glyph(private val line: String, val dot: Offset? = null) {
    NOTES("M5 6h14M5 11h14M5 16h7", Offset(17f, 16.5f)),
    GALLERY("M3 17l6-7 4 5 3-3 5 5", Offset(17f, 6.5f)),
    CALCULATOR("M4 8h7M7.5 4.5v7M14 8h6M4 17h7", Offset(17f, 17f)),
    FILES("M3 7h7l2 3h9v9H3z", Offset(16.5f, 14.5f)),
    TIMER("M12 4a8 8 0 1 0 8 8", Offset(12f, 12f)),
    SCANNER("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5", Offset(12f, 12f)),
    RECORDER("M4 10v4M8 6v12M12 9v6M16 5v14", Offset(20f, 12f)),
    CALENDAR("M4 6h16v14H4zM4 10.500h16M8 3.500v4M16 3.500v4", Offset(16f, 15.5f)),
    HABITS("M4 12l4 4 9-10M4 20h9", Offset(18f, 20f)),
    SETTINGS("M4 8h16M4 16h16", Offset(9f, 8f)),
    BACK("M15 5l-7 7 7 7"),
    SEARCH("M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13zM15.5 15.5L20 20"),
    PLUS("M12 5v14M5 12h14"),
    MORE("M5.5 12h.01M12 12h.01M18.5 12h.01"),
    STOP("M7 7h10v10H7z"),
    MOVE("M4 12h15M13 6l6 6-6 6"),
    SHARE("M12 15V4M8 8l4-4 4 4M5 13v7h14v-7"),
    TRASH("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13"),
    PAUSE("M9 6v12M15 6v12"),
    PLAY("M8 5l11 7-11 7z"),
    CHECK("M5 12l5 5 9-10"),
    CLOSE("M6 6l12 12M18 6L6 18"),
    TYPE("M5 7V5h14v2M12 5v14M9 19h6"),
    BOLD("M7 5h6a3.5 3.5 0 0 1 0 7H7zM7 12h7a3.5 3.5 0 0 1 0 7H7z"),
    BULLETS("M9 7h11M9 12h11M9 17h11M4.5 7h.01M4.5 12h.01M4.5 17h.01"),
    CHECKLIST("M12 7h8M12 17h8M3.5 7l1.500 1.500 3-3M3.500 17l1.500 1.500 3-3"),
    PHOTO("M4 5h16v14H4zM4 16l5-5 4 4 2-2 5 4"),
    UNDO("M8 5L4 9l4 4M4 9h10a5 5 0 0 1 0 10H9"),
    REDO("M16 5l4 4-4 4M20 9H10a5 5 0 0 0 0 10h5"),
    HEART("M12 20C5 15 4 11.5 4 9a4 4 0 0 1 8-1 4 4 0 0 1 8 1c0 2.5-1 6-8 11z"),
    LIGHT("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 3v1M12 20v1M3 12h1M20 12h1"),
    TURN("M19 12a7 7 0 1 1-2-5M17 3v4h-4"),
    LOCK("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3"),
    COPY("M8 8h12v12H8zM4 16V4h12"),
    DELETE("M8 6h12v12H8l-5-6zM12 10l4 4M16 10l-4 4"),
    INFO("M12 11v6M12 7h.01"),
    PHONE("M6 4h3l2 5-2.500 1.500a11 11 0 0 0 5 5L15 13l5 2v3a2 2 0 0 1-2 2A14 14 0 0 1 4 6a2 2 0 0 1 2-2z"),
    MESSAGE("M4 5h16v11H11l-4 4v-4H4z"),
    PIN("M12 21v-7M7 14h10l-2-4V4H9v6z");

    val path: Path by lazy { PathParser().parsePathString(line).toPath() }
}

@Composable
fun LineIcon(
    glyph: Glyph, size: Dp = 24.dp, modifier: Modifier = Modifier, color: Color = LocalContentColor.current,
    fill: Color = Color.Transparent,
) = Canvas(modifier.size(size)) {
    val width = when { glyph == Glyph.MORE -> 3.2f; glyph.dot != null -> 1.7f; else -> 1.8f }
    scale(this.size.width / 24f, Offset.Zero) {
        if (fill != Color.Transparent) drawPath(glyph.path, fill)
        drawPath(glyph.path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        glyph.dot?.let { drawCircle(Ember, 2.3f, it) }
    }
}

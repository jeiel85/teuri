package com.jeiel85.teuri.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.jeiel85.teuri.core.*
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

val WALL = Color(0xFFF4E6D2)
val FLOOR = Color(0xFFC89B6C)
val NIGHT = Color(0xFF0E1830)
/** How dark the room gets with the lights on. */
const val DARK = .8f
val INK = Color(0xFF3A2A1E)
val CREAM = Color(0xFFFFF6E6)
val PANEL = Color(0xFFFFFBF4)
val RED = Color(0xFFB8322A)
val GREEN = Color(0xFF2E7D32)
val GOLD = Color(0xFFFFC83D)
private val BULB = listOf(Color(0xFFFF5A4D), Color(0xFFFFD54A), Color(0xFF58B7FF), Color(0xFF7BE27B), Color(0xFFFFF3D6))

class Art(val tree: ImageBitmap, val kinds: List<ImageBitmap>)
/** How wide each kind of ornament hangs, as a part of the width of the tree's picture. */
val SIZES = floatArrayOf(.12f, .12f, .12f, .135f, .1f, .18f, .13f, .11f, .13f, .165f)

/** A number between 0 and 1 that is always the same for the same two numbers. */
private fun chance(a: Int, b: Int): Float { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65536f }

/** Where the tree's picture stands in a space: as large as fits, in the middle, its pot on the bottom edge (less a little room). */
class Lay(size: Size) {
    private val high = min(size.height * .95f, (size.width * .94f) / SHAPE)
    val box = Rect(Offset((size.width - high * SHAPE) / 2, size.height * .985f - high), Size(high * SHAPE, high))
    fun x(t: Int) = box.left + t * box.width / WHOLE
    fun y(t: Int) = box.top + t * box.height / WHOLE
    /** A place on the screen as a place of the picture, in thousandths. */
    fun back(at: Offset) = ((at.x - box.left) * WHOLE / box.width).roundToInt() to ((at.y - box.top) * WHOLE / box.height).roundToInt()
}

/** The string of lights: swags across the green at five heights, each a row of bulbs (place in thousandths, and which colour). */
class Bulb(val x: Int, val y: Int, val colour: Int)
val LIGHTS: List<List<Bulb>> = run {
    val rows = FIR.indices.filter { '#' in FIR[it] }; val top = rows.first(); val low = rows.maxBy { FIR[it].count { c -> c == '#' } }
    var n = 0
    listOf(.2f, .38f, .56f, .74f, .92f).mapIndexed { k, f ->
        val j = (top + f * (low - top)).toInt(); val row = FIR[j]; val cell = WHOLE / row.length
        val left = row.indexOf('#') * cell + cell; val right = (row.lastIndexOf('#') + 1) * cell - cell; val y = (j * WHOLE + WHOLE / 2) / FIR.size
        val count = ((right - left) / 62).coerceAtLeast(2); val tilt = if (k % 2 == 0) 1 else -1
        (0..count).map { i -> val t = i / count.toFloat(); Bulb((left + (right - left) * t).toInt(), (y + tilt * (t - .5f) * 44 + 4 * t * (1 - t) * 26).toInt(), n++ % BULB.size) }.filter { onTree(it.x, it.y) }
    }
}

/**
 * What moves in the room: the time in seconds, how far the lights are on (0 to 1), which ornament was last set swinging and when,
 * and the ornament a finger holds (or -1) with the place its middle is held at.
 */
class Look(val time: Float, val glow: Float, val swung: Int = -1, val swungAt: Float = -9f, val lifted: Int = -1, val finger: Offset = Offset.Zero)

/** The room and the tree: wall and floor, the tree with its lights, and everything that hangs on it. */
fun DrawScope.room(art: Art, tree: Tree, look: Look) {
    val lay = Lay(size); val box = lay.box; val glow = look.glow
    // The wall and the floor, a rug under the pot; with the lights on, the room goes dark.
    val ground = box.bottom - box.height * .075f
    drawRect(WALL); drawRect(FLOOR, Offset(0f, ground), Size(size.width, size.height - ground))
    drawRect(lerp(FLOOR, INK, .35f), Offset(0f, ground), Size(size.width, box.height * .008f))
    val rug = Size(box.width * .78f, box.height * .085f); val rugAt = Offset(box.center.x - rug.width / 2, box.bottom - rug.height * .62f)
    drawOval(lerp(RED, INK, .15f), rugAt, rug); drawOval(lerp(RED, CREAM, .3f), rugAt + Offset(rug.width * .05f, rug.height * .1f), Size(rug.width * .9f, rug.height * .8f), style = Stroke(rug.height * .08f))
    if (glow > 0f) drawRect(NIGHT.copy(alpha = DARK * glow))
    // The lights throw a little of themselves onto the wall behind the tree.
    if (glow > 0f) drawCircle(Brush.radialGradient(listOf(GOLD.copy(alpha = .22f * glow), Color.Transparent), box.center, box.width * .85f), box.width * .85f, box.center)
    drawImage(art.tree, IntOffset.Zero, IntSize(art.tree.width, art.tree.height), IntOffset(box.left.toInt(), box.top.toInt()), IntSize(box.width.toInt(), box.height.toInt()),
        colorFilter = if (glow > 0f) ColorFilter.tint(NIGHT.copy(alpha = .38f * glow), BlendMode.SrcAtop) else null)

    // The string of lights: a thin wire and its bulbs, dull by day, bright and flickering when on.
    val r = box.width * .014f
    for (swag in LIGHTS) {
        val wire = Path(); swag.forEachIndexed { i, b -> if (i == 0) wire.moveTo(lay.x(b.x), lay.y(b.y)) else wire.lineTo(lay.x(b.x), lay.y(b.y)) }
        drawPath(wire, Color(0xFF1B4D20).copy(alpha = .7f), style = Stroke(r * .35f, cap = StrokeCap.Round))
        for (b in swag) {
            val at = Offset(lay.x(b.x), lay.y(b.y)); val c = BULB[b.colour]; val flicker = .7f + .3f * sin(look.time * 3.1f + b.x * .05f + b.colour)
            if (glow > 0f) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = .6f * glow * flicker), Color.Transparent), at, r * 4.2f), r * 4.2f, at)
            drawCircle(lerp(lerp(c, INK, .3f), lerp(c, Color.White, .45f * flicker), glow), r, at)
        }
    }

    /** An ornament with its middle at a place, so much of its size, turned about the point it hangs from. */
    fun hang(kind: Int, at: Offset, scale: Float, turn: Float, shade: Float) {
        val img = art.kinds[kind]; val wide = SIZES[kind] * box.width * scale; val high = wide * img.height / img.width
        drawOval(Color(0xFF0E3312).copy(alpha = shade), Offset(at.x - wide * .42f, at.y + high * .3f), Size(wide * .84f, high * .3f))
        // A star that is lit has a glow of its own.
        if (kind == STAR && glow > 0f) drawCircle(Brush.radialGradient(listOf(GOLD.copy(alpha = .65f * glow), Color.Transparent), at, wide * 1.15f), wide * 1.15f, at)
        rotate(turn, Offset(at.x, at.y - high / 2)) { drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((at.x - wide / 2).toInt(), (at.y - high / 2).toInt()), IntSize(wide.toInt(), high.toInt())) }
    }
    for ((i, h) in tree.hung.withIndex()) if (i != look.lifted) {
        // Each hangs a little askew in its own way; the one just hung or touched swings until it comes to rest.
        val since = look.time - look.swungAt; val swing = if (i == look.swung && since in 0f..3f) 16f * exp(-2.2f * since) * cos(9f * since) else 0f
        hang(h.kind, Offset(lay.x(h.x), lay.y(h.y)), 1f, (chance(h.x, h.y + h.kind) - .5f) * 12f + swing, .28f)
    }
    if (look.lifted in tree.hung.indices) hang(tree.hung[look.lifted].kind, look.finger, 1.18f, 0f, .12f)
}

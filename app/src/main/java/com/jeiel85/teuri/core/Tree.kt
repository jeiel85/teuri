package com.jeiel85.teuri.core

import kotlin.math.abs

/** Places on the tree's picture are in thousandths of its width and height, from its top left corner. */
const val WHOLE = 1000
/** How many ornaments a tree holds. */
const val MOST = 60
/** How many steps back can be taken. */
const val STEPS = 30
/** The kinds of ornament, in the order of the tray. */
val NAMES = listOf("빨간 방울", "금빛 방울", "파란 방울", "종", "지팡이 사탕", "별", "생강 과자", "양말", "눈송이", "리본")
const val STAR = 5
/** A star hung this near the tip of the tree goes onto the tip. */
const val NEAR_TIP = 110

class Hung(val kind: Int, val x: Int, val y: Int)

/** Whether there is tree at a place of its picture (see Fir.kt). */
fun onTree(x: Int, y: Int): Boolean {
    if (x !in 0 until WHOLE || y !in 0 until WHOLE) return false
    val row = FIR[y * FIR.size / WHOLE]; return row[x * row.length / WHOLE] == '#'
}

/**
 * A tree and what hangs on it, in the order it was hung (later ones are in front), and whether its lights are on.
 * Everything that changes what hangs can be taken back, a step at a time.
 */
class Tree(saved: String = "") {
    private val all = ArrayList<Hung>()
    val hung: List<Hung> get() = all
    var lit = false
    private val before = ArrayDeque<String>()
    val steps get() = before.size

    init { if (!read(saved)) all.clear() }

    private fun keep() { before.addLast(log); if (before.size > STEPS) before.removeFirst() }
    /** Where something of a kind comes to hang when it is put at a place: the place itself if there is tree there, the tip for a star near it, nowhere (null) otherwise. */
    fun place(kind: Int, x: Int, y: Int): Pair<Int, Int>? =
        if (kind == STAR && abs(x - TIP_X) <= NEAR_TIP && abs(y - TIP_Y) <= NEAR_TIP) TIP_X to TIP_Y else if (onTree(x, y)) x to y else null

    /** Hangs an ornament. Says which one of `hung` it is, or -1 if it cannot hang there or the tree is full. */
    fun hang(kind: Int, x: Int, y: Int): Int {
        val to = place(kind, x, y); if (kind !in NAMES.indices || to == null || all.size >= MOST) return -1
        keep(); all += Hung(kind, to.first, to.second); return all.size - 1
    }
    /** The ornament in front among those whose middle is within `reach` of a place, or -1. */
    fun at(x: Int, y: Int, reach: Int): Int = all.indices.lastOrNull { val dx = all[it].x - x; val dy = all[it].y - y; dx * dx + dy * dy <= reach * reach } ?: -1
    /** Hangs an ornament somewhere else; it comes to the front. Says whether it could (it stays where it was if not). */
    fun move(i: Int, x: Int, y: Int): Boolean {
        val to = if (i in all.indices) place(all[i].kind, x, y) else null; if (to == null) return false
        keep(); val kind = all.removeAt(i).kind; all += Hung(kind, to.first, to.second); return true
    }
    /** Takes an ornament off. */
    fun drop(i: Int): Boolean { if (i !in all.indices) return false; keep(); all.removeAt(i); return true }
    /** Takes everything off. */
    fun clear(): Boolean { if (all.isEmpty()) return false; keep(); all.clear(); return true }
    /** Takes the last change back. The lights stay as they are. */
    fun undo(): Boolean { val was = before.removeLastOrNull() ?: return false; val on = lit; read(was); lit = on; return true }

    /** `1;lights;kind,x,y;kind,x,y;…` */
    val log get() = "1;${if (lit) 1 else 0}" + all.joinToString("") { ";${it.kind},${it.x},${it.y}" }

    /** Takes a tree from what was written; nothing is taken if any of it is wrong. */
    private fun read(saved: String): Boolean {
        val p = saved.split(";"); if (p.size < 2 || p[0] != "1" || p[1] !in listOf("0", "1") || p.size - 2 > MOST) return false
        val got = p.drop(2).map { part ->
            val n = part.split(",").map { it.toIntOrNull() ?: return false }; if (n.size != 3 || n[0] !in NAMES.indices) return false
            // (Only where it could have been hung: on the tree, or a star on the tip.)
            if (!onTree(n[1], n[2]) && !(n[0] == STAR && n[1] == TIP_X && n[2] == TIP_Y)) return false
            Hung(n[0], n[1], n[2])
        }
        all.clear(); all += got; lit = p[1] == "1"; return true
    }
}

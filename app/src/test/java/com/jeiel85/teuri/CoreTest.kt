package com.jeiel85.teuri

import com.jeiel85.teuri.core.*
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    /** Places on the tree, spread over it: the middle of every third cell of its grid that is tree. */
    private val spots = FIR.indices.flatMap { j -> FIR[j].indices.filter { FIR[j][it] == '#' }.map { i -> (i * WHOLE + WHOLE / 2) / FIR[j].length to (j * WHOLE + WHOLE / 2) / FIR.size } }.filterIndexed { n, _ -> n % 3 == 0 }

    @Test fun `the shape of the tree is a tree's, and its tip is at its top`() {
        assertTrue(FIR.size >= 20 && FIR.all { it.length == FIR[0].length && it.all { c -> c == '#' || c == '.' } })
        val wide = FIR.map { it.count { c -> c == '#' } }; val top = wide.indexOfFirst { it > 0 }; val widest = wide.indexOf(wide.max())
        assertTrue("narrow at the top, widest low down", wide[top] <= 3 && widest > FIR.size / 2 && wide.max() >= FIR[0].length * 3 / 4)
        // Each row is one stretch of green around the middle, down to the widest one.
        for (j in top..widest) { val row = FIR[j]; assertFalse("row $j has a gap", row.trim('.').contains('.')); assertEquals('#', row[row.length / 2]) }
        // Under the green there is the trunk and the pot, which are not tree to hang things on.
        assertTrue(FIR.takeLast(4).all { it.all { c -> c == '.' } })
        assertTrue("the tip is above the first green row, in the middle: $TIP_X, $TIP_Y", TIP_Y in 0..(top + 1) * WHOLE / FIR.size && TIP_X in 400..600)
        assertTrue(onTree(WHOLE / 2, WHOLE / 2)); assertFalse(onTree(5, 5)); assertFalse(onTree(WHOLE / 2, WHOLE - 5))
        for ((x, y) in listOf(-1 to 500, 500 to -1, WHOLE to 500, 500 to WHOLE)) assertFalse(onTree(x, y))
        assertTrue(spots.size > MOST / 2); assertTrue(spots.all { onTree(it.first, it.second) })
    }

    @Test fun `an ornament hangs where there is tree and nowhere else, up to a full tree`() {
        val tree = Tree(); assertEquals("1;0", tree.log); assertTrue(tree.hung.isEmpty())
        assertEquals(0, tree.hang(0, 500, 500)); assertEquals(1, tree.hang(3, 520, 600))
        assertEquals(listOf(Triple(0, 500, 500), Triple(3, 520, 600)), tree.hung.map { Triple(it.kind, it.x, it.y) })
        // Beside the tree, on the pot, off the picture, of a kind there is not: nothing hangs, and nothing is there to take back.
        for ((x, y) in listOf(20 to 100, 980 to 300, 500 to 950, -40 to 500, 500 to 1200)) assertEquals(-1, tree.hang(1, x, y))
        assertEquals(-1, tree.hang(NAMES.size, 500, 500)); assertEquals(-1, tree.hang(-1, 500, 500))
        assertEquals(2, tree.hung.size); assertEquals(2, tree.steps)
        // More may hang in the same place.
        assertEquals(2, tree.hang(1, 500, 500))
        val full = Tree(); repeat(MOST) { assertEquals(it, full.hang(it % NAMES.size, 500, 400 + it)) }
        assertEquals(-1, full.hang(0, 500, 500)); assertEquals(MOST, full.hung.size)
        assertTrue(full.drop(0)); assertEquals(MOST - 1, full.hang(0, 500, 500))
    }

    @Test fun `a star hung near the tip goes onto the tip, and only a star`() {
        val tree = Tree()
        // Just beside the tip there is no tree: a ball does not hang there, a star does, on the tip.
        val x = TIP_X + NEAR_TIP; val y = TIP_Y + NEAR_TIP
        assertEquals(-1, tree.hang(0, TIP_X - NEAR_TIP, TIP_Y)); assertEquals(null, tree.place(0, TIP_X - NEAR_TIP, TIP_Y))
        assertEquals(0, tree.hang(STAR, x, y)); assertEquals(TIP_X to TIP_Y, tree.hung[0].x to tree.hung[0].y)
        assertEquals(1, tree.hang(STAR, TIP_X - NEAR_TIP, TIP_Y)); assertEquals(TIP_X to TIP_Y, tree.hung[1].x to tree.hung[1].y)
        // A step further off it is a place like any other: on the tree it hangs there, beside it nowhere.
        assertEquals(TIP_X to TIP_Y + NEAR_TIP + 1, tree.place(STAR, TIP_X, TIP_Y + NEAR_TIP + 1)); assertTrue(onTree(TIP_X, TIP_Y + NEAR_TIP + 1))
        assertEquals(null, tree.place(STAR, TIP_X + NEAR_TIP + 1, TIP_Y)); assertEquals(500 to 500, tree.place(STAR, 500, 500))
        // The tip itself is written down and read again.
        assertEquals("1;0;5,$TIP_X,$TIP_Y;5,$TIP_X,$TIP_Y", tree.log); assertEquals(tree.log, Tree(tree.log).log)
    }

    @Test fun `the ornament in front at a place is found, within reach`() {
        val tree = Tree(); tree.hang(0, 500, 500); tree.hang(1, 560, 500); tree.hang(2, 500, 700)
        assertEquals(1, tree.at(530, 500, 40)); assertEquals(0, tree.at(505, 505, 40)); assertEquals(1, tree.at(555, 495, 40)); assertEquals(2, tree.at(500, 660, 40))
        assertEquals(-1, tree.at(500, 600, 40)); assertEquals(-1, tree.at(100, 100, 40))
        // Exactly as far as the reach is still within it; a step more is not.
        assertEquals(2, tree.at(500, 740, 40)); assertEquals(-1, tree.at(500, 741, 40))
        assertEquals(-1, Tree().at(500, 500, 2000))
    }

    @Test fun `an ornament is hung elsewhere and comes to the front, or stays if there is no tree there`() {
        val tree = Tree(); tree.hang(0, 500, 500); tree.hang(1, 560, 500); tree.hang(STAR, 500, 700)
        assertTrue(tree.move(0, 450, 620)); assertEquals(listOf(Triple(1, 560, 500), Triple(STAR, 500, 700), Triple(0, 450, 620)), tree.hung.map { Triple(it.kind, it.x, it.y) })
        val was = tree.log; val steps = tree.steps
        assertFalse(tree.move(0, 20, 100)); assertFalse(tree.move(7, 500, 500)); assertFalse(tree.move(-1, 500, 500)); assertEquals(was, tree.log); assertEquals(steps, tree.steps)
        // A star moved near the tip goes onto it.
        assertTrue(tree.move(1, TIP_X + 60, TIP_Y + 60)); assertEquals(Triple(STAR, TIP_X, TIP_Y), tree.hung.last().let { Triple(it.kind, it.x, it.y) })
    }

    @Test fun `ornaments are taken off, one or all`() {
        val tree = Tree(); tree.hang(0, 500, 500); tree.hang(1, 560, 500); tree.hang(2, 500, 700)
        assertTrue(tree.drop(1)); assertEquals(listOf(0, 2), tree.hung.map { it.kind }); assertFalse(tree.drop(2)); assertFalse(tree.drop(-1)); assertEquals(2, tree.hung.size)
        assertTrue(tree.clear()); assertTrue(tree.hung.isEmpty()); assertEquals("1;0", tree.log)
        val steps = tree.steps; assertFalse("nothing to take off", tree.clear()); assertEquals(steps, tree.steps)
    }

    @Test fun `every change can be taken back, a step at a time, and the lights stay as they are`() {
        val tree = Tree(); val logs = ArrayList<String>()
        logs += tree.log; tree.hang(0, 500, 500); logs += tree.log; tree.hang(STAR, TIP_X, TIP_Y + 30); logs += tree.log; tree.move(0, 450, 620); logs += tree.log
        tree.drop(0); logs += tree.log; tree.hang(4, 520, 640); logs += tree.log; tree.clear(); assertEquals(6, tree.steps)
        tree.lit = true
        for (n in logs.indices.reversed()) { assertTrue(tree.undo()); assertEquals(logs[n].replaceFirst("1;0", "1;1"), tree.log) }
        assertFalse(tree.undo()); assertEquals("1;1", tree.log); assertEquals(0, tree.steps)
        // Only so many steps are kept: the oldest are forgotten.
        val long = Tree(); repeat(STEPS + 10) { long.hang(0, 500, 400 + it) }; assertEquals(STEPS, long.steps)
        repeat(STEPS) { assertTrue(long.undo()) }; assertFalse(long.undo()); assertEquals(10, long.hung.size)
        // Steps back are not written down: a tree read again has none.
        assertEquals(0, Tree(long.log).steps)
    }

    @Test fun `a tree is written down and read again, and a wrong save is not read`() {
        val tree = Tree(); for ((n, s) in spots.take(MOST).withIndex()) assertEquals(n, tree.hang(n % NAMES.size, s.first, s.second)); tree.lit = true
        val again = Tree(tree.log); assertEquals(tree.log, again.log); assertTrue(again.lit); assertEquals(MOST, again.hung.size)
        assertEquals(tree.hung.map { Triple(it.kind, it.x, it.y) }, again.hung.map { Triple(it.kind, it.x, it.y) })
        assertEquals("1;0;3,500,500", Tree("1;0;3,500,500").log)
        // Wrong: nothing, another version, lights that are neither, a kind there is not, a place beside the tree or off the picture, too few or too many numbers, a letter, more than a tree holds.
        val over = "1;0" + ";0,500,500".repeat(MOST + 1)
        for (wrong in listOf("", "1", "2;0;3,500,500", "1;2;3,500,500", "1;;3,500,500", "1;0;10,500,500", "1;0;-1,500,500", "1;0;3,20,100", "1;0;3,500,1000", "1;0;3,500", "1;0;3,500,500,1", "1;0;3,x,500", "1;0;3,500,500;", over))
            assertEquals(wrong.take(40), "1;0", Tree(wrong).log)
        assertEquals(MOST, Tree("1;0" + ";0,500,500".repeat(MOST)).hung.size)
    }
}

package com.jeiel85.teuri.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.jeiel85.teuri.core.*

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and time stands still in all of them. */
@Composable
private fun Screen(tree: () -> Tree, open: String = "") {
    val sound = remember { object : Sounds { override fun hang(kind: Int) {}; override fun top() {}; override fun off() {}; override fun lights(on: Boolean) {}; override fun full() {} } }
    MaterialTheme(lightColorScheme(primary = RED, onPrimary = PANEL, surface = PANEL, onSurface = INK)) { Room(remember { tree() }, sound, true, {}, {}, open = open, frozen = true) }
}

/** A tree with so many ornaments, spread over it in a way that is the same every time, a star on its tip, its lights on or off. */
private fun decked(count: Int, lit: Boolean = false, star: Boolean = true): Tree {
    val tree = Tree(); if (star && count > 0) tree.hang(STAR, TIP_X, TIP_Y)
    val spots = FIR.indices.flatMap { j -> FIR[j].indices.filter { FIR[j][it] == '#' }.map { i -> (i * WHOLE + WHOLE / 2) / FIR[j].length to (j * WHOLE + WHOLE / 2) / FIR.size } }.filter { it.second > 90 }
    var n = 0; var k = 0
    while (tree.hung.size < count && n < 4000) { val (x, y) = spots[(n * 37 + 11) % spots.size]; n++; if (tree.at(x, y, if (count > 40) 40 else 95) < 0 && onTree(x - 30, y) && onTree(x + 30, y)) tree.hang(listOf(0, 1, 2, 3, 4, 6, 7, 8, 9)[k++ % 9], x, y) }
    tree.lit = lit; return tree
}

@Preview(widthDp = 411, heightDp = 914) @Composable fun Bare() = Screen({ Tree() })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Some() = Screen({ decked(14) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Lit() = Screen({ decked(22, lit = true) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun BareLit() = Screen({ decked(0, lit = true) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Full() = Screen({ decked(MOST) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Clear() = Screen({ decked(14) }, open = "clear")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen({ decked(8) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen({ decked(16, lit = true) })
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Screen({ decked(10) })

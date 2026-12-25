package com.jeiel85.teuri.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import com.jeiel85.teuri.R
import com.jeiel85.teuri.core.*

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    /** In a build that can be debugged, what happens to the tree is also written to the log (tag "teuri"), for tools/play.py. */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("teuri", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val tree = Tree(kept.getString("tree", "").orEmpty())
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        setContent {
            var on by remember { mutableStateOf(kept.getBoolean("sound", true)) }
            sound.on = on
            MaterialTheme(lightColorScheme(primary = RED, onPrimary = PANEL, surface = PANEL, onSurface = INK)) {
                // (The marks of the system's bars are dark on the light room and light on the dark one, whatever the phone's own theme is.)
                Room(tree, sound, on, setSound = { on = !on; kept.edit { putBoolean("sound", on) } }, save = { kept.edit { putString("tree", tree.log) } }, tell = tell,
                    dark = { dark -> WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } })
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private const val RULES = "아래에서 장식을 고르고 나무를 누르면 그 자리에 달려요.\n\n" +
    "달아 놓은 장식은 끌어서 옮길 수 있어요. 나무 밖으로 끌어내면 떼어져요.\n\n" +
    "별은 나무 꼭대기 가까이에 달면 꼭대기로 올라가요.\n\n" +
    "전구 단추를 누르면 불이 켜지고 방이 어두워져요.\n\n" +
    "되돌리기 단추는 방금 한 일을 하나씩 물러요.\n\n" +
    "장식은 예순 개까지 달 수 있어요. 꾸민 나무는 다음에 열어도 그대로 있어요."
/** How near to the middle of an ornament a finger takes hold of it, in thousandths of the picture. */
private const val REACH = 62
/** Places for a screen reader to hang things at, which cannot point at a place itself: spread over the tree, from the top down and from the middle out. */
private val SPOTS = FIR.indices.flatMap { j -> FIR[j].indices.filter { FIR[j][it] == '#' }.map { i -> (i * WHOLE + WHOLE / 2) / FIR[j].length to (j * WHOLE + WHOLE / 2) / FIR.size } }
    .filter { (x, y) -> (x / 42 + y / 31) % 3 == 0 && onTree(x - 40, y) && onTree(x + 40, y) }

/**
 * The whole room: a line of buttons on top, the tree, the tray of ornaments below.
 * `open` and `frozen` are for drawing it as a picture: a panel that is open ("rules", "clear" or none), and time standing still.
 * `dark` is told whether the room is dark (its lights on), for the marks of the system's bars.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "box x0 y0 x1 y1" (where the tree's picture is on the screen),
 * "pick 3", "hang 3 512 640 7" (kind, place in thousandths of the picture, how many hang now), "miss 20 100", "full",
 * "move 512 640 7" (where the moved one hangs now), "drop 6" (how many hang now), "swing 4", "undo 5", "clear", "lit 1".
 */
@Composable
fun Room(tree: Tree, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, open: String = "", frozen: Boolean = false, tell: ((String) -> Unit)? = null, dark: (Boolean) -> Unit = {}) {
    var beat by remember { mutableIntStateOf(0) }
    var pick by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    // What moves, read only where things are drawn: the time in seconds, the ornament last set swinging and when, and the one a finger holds with the place it is held at.
    var clock by remember { mutableFloatStateOf(0f) }
    val swung = remember { floatArrayOf(-1f, -9f) }
    var lifted by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    /** Counted up by everything that sets something moving, so that the pictures go on being drawn for a while after it. */
    var stir by remember { mutableIntStateOf(0) }
    val art = Art(
        ImageBitmap.imageResource(R.drawable.tree),
        listOf(R.drawable.ball_red, R.drawable.ball_gold, R.drawable.ball_blue, R.drawable.bell, R.drawable.cane, R.drawable.star, R.drawable.cookie, R.drawable.sock, R.drawable.flake, R.drawable.bow).map { ImageBitmap.imageResource(it) },
    )

    // (The tree is not something Compose watches: whatever changes what is shown as words counts `beat` up, and it is read here, after it.)
    val count = beat.let { tree.hung.size }; val lit = beat.let { tree.lit }; val steps = beat.let { tree.steps }
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(if (frozen) 0 else 700), label = "glow")
    val words = lerp(INK, CREAM, glow)
    LaunchedEffect(lit) { dark(lit) }

    // Time goes while the lights flicker, and for a few seconds after something was hung or touched (while it swings).
    LaunchedEffect(lit, stir, frozen) {
        if (frozen) return@LaunchedEffect
        var last = 0L; val until = clock + 3.2f
        while (lit || clock < until) { val now = withFrameNanos { it }; if (last != 0L) clock += ((now - last) / 1e9f).coerceAtMost(.1f); last = now }
    }

    fun changed(swing: Int) { swung[0] = swing.toFloat(); swung[1] = clock; stir++; save(); beat++ }
    val hangAt by rememberUpdatedState { x: Int, y: Int ->
        val n = tree.hang(pick, x, y)
        if (n >= 0) { val h = tree.hung[n]; if (h.kind == STAR && h.x == TIP_X && h.y == TIP_Y) sound.top() else sound.hang(h.kind); tell?.invoke("hang ${h.kind} ${h.x} ${h.y} ${tree.hung.size}"); changed(n) }
        else if (tree.place(pick, x, y) != null) { sound.full(); tell?.invoke("full") }
        else tell?.invoke("miss $x $y")
    }
    val letGo by rememberUpdatedState { i: Int, x: Int, y: Int ->
        if (tree.move(i, x, y)) { val h = tree.hung.last(); if (h.kind == STAR && h.x == TIP_X && h.y == TIP_Y) sound.top() else sound.hang(h.kind); tell?.invoke("move ${h.x} ${h.y} ${tree.hung.size}"); changed(tree.hung.size - 1) }
        else if (tree.drop(i)) { sound.off(); tell?.invoke("drop ${tree.hung.size}"); changed(-1) }
    }
    val touch by rememberUpdatedState { i: Int -> swung[0] = i.toFloat(); swung[1] = clock; stir++; sound.hang(tree.hung[i].kind); tell?.invoke("swing $i") }
    /** (For `tell` only: where a thing is in the window, which is the whole screen.) */
    fun Modifier.told(what: (androidx.compose.ui.geometry.Rect) -> String) = if (tell == null) this else onGloballyPositioned { c -> tell(what(c.boundsInWindow())) }

    BackHandler(sheet != "") { sheet = "" }

    Box(Modifier.fillMaxSize().background(lerp(WALL, lerp(WALL, NIGHT, DARK), glow))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val across = if (maxWidth >= 600.dp) 10 else 5; val low = maxHeight < 560.dp; val narrow = maxWidth < 360.dp
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 8.dp).height(if (low) 48.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (narrow) "${count}개" else "장식 ${count}개", Modifier.weight(1f).padding(start = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (count >= MOST) lerp(RED, GOLD, glow) else words, maxLines = 1, softWrap = false)
                    Round(if (lit) Icons.Filled.Lightbulb else Icons.Outlined.Lightbulb, if (lit) "전구 끄기" else "전구 켜기", if (lit) GOLD else words) { tree.lit = !tree.lit; sound.lights(tree.lit); tell?.invoke("lit ${if (tree.lit) 1 else 0}"); save(); beat++ }
                    Round(Icons.AutoMirrored.Outlined.Undo, "되돌리기", words.copy(alpha = if (steps > 0) 1f else .35f), steps > 0) { if (tree.undo()) { tell?.invoke("undo ${tree.hung.size}"); changed(-1) } }
                    Round(Icons.Outlined.DeleteSweep, "모두 떼기", words.copy(alpha = if (count > 0) 1f else .35f), count > 0) { sheet = "clear" }
                    Round(Icons.AutoMirrored.Outlined.HelpOutline, "놀이 방법", words) { sheet = "rules" }
                    Round(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", words, onClick = setSound)
                }
                // The tree. A press where there is tree hangs the ornament picked below; an ornament already there is taken hold of and dragged, and let go beside the tree it comes off.
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(
                        Modifier.fillMaxSize().told { r -> Lay(r.size).box.let { "box ${(r.left + it.left).toInt()} ${(r.top + it.top).toInt()} ${(r.left + it.right).toInt()} ${(r.top + it.bottom).toInt()}" } }
                            .semantics {
                                contentDescription = "트리, 장식 ${count}개"
                                // (A screen reader cannot point at a place: its press hangs the ornament at the next free place of a list.)
                                onClick("고른 장식 달기") { SPOTS.firstOrNull { (x, y) -> tree.at(x, y, 70) < 0 }?.let { (x, y) -> hangAt(x, y) }; true }
                            }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(); val lay = Lay(size.toSize()); val (x, y) = lay.back(down.position); val i = tree.at(x, y, REACH)
                                    // A bare place: the ornament hangs when the finger is lifted there, not when it comes down (a swipe from the edge of the screen, for going back, is not a press).
                                    if (i < 0) { if (waitForUpOrCancellation() != null) hangAt(x, y); return@awaitEachGesture }
                                    // An ornament is under the finger. It is lifted once the finger moves; let go without moving, it only swings.
                                    // (It is held as the thing itself, not as its place in the list: a step back or a clearing by another finger changes the list meanwhile.)
                                    val held = tree.hung[i]; val grab = down.position - Offset(lay.x(held.x), lay.y(held.y)); var moved = false; var at = down.position; var let = false
                                    try {
                                        while (true) {
                                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                            // (A touch that is taken away, by the system or another finger's gesture, comes as lifted and already used: it is not a letting go.)
                                            if (!c.pressed) { let = !c.isConsumed; break }
                                            at = c.position
                                            if (!moved && (at - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                            if (moved) { finger = at - grab; lifted = tree.hung.indexOf(held); c.consume() }
                                        }
                                        val now = tree.hung.indexOf(held)
                                        if (let && now >= 0) { if (moved) lay.back(at - grab).let { (tx, ty) -> letGo(now, tx, ty) } else touch(now) }
                                    } finally { lifted = -1 }
                                }
                            },
                    ) { room(art, tree, Look(clock, glow, swung[0].toInt(), swung[1], lifted, finger)) }
                    if (count == 0 && sheet == "") Text(
                        "아래에서 장식을 고르고\n나무를 누르면 달려요",
                        Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .94f)).padding(horizontal = 16.dp, vertical = 9.dp),
                        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
                    )
                    if (count >= MOST) Text(
                        "가득 찼어요. 장식을 떼면 더 달 수 있어요",
                        Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .94f)).padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
                    )
                }
                // The tray: the ornaments to pick from, lying on the floor.
                Column(Modifier.fillMaxWidth().background(lerp(FLOOR, lerp(FLOOR, NIGHT, DARK), glow)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 10.dp, vertical = if (low) 4.dp else 8.dp)) {
                    for (line in NAMES.indices.chunked(across)) Row(Modifier.fillMaxWidth()) {
                        for (k in line) {
                            val name = NAMES[k]
                            Box(
                                Modifier.weight(1f).padding(3.dp).height(if (low) 50.dp else 60.dp).clip(RoundedCornerShape(16.dp))
                                    .background(if (pick == k) PANEL else PANEL.copy(alpha = .32f)).then(if (pick == k) Modifier.border(3.dp, RED, RoundedCornerShape(16.dp)) else Modifier)
                                    .selectable(pick == k, role = Role.RadioButton) { pick = k; tell?.invoke("pick $k") }.semantics { contentDescription = name },
                                contentAlignment = Alignment.Center,
                            ) { Image(art.kinds[k], null, Modifier.fillMaxSize().padding(if (low) 6.dp else 8.dp)) }
                        }
                    }
                }
            }
        }

        if (sheet == "clear") Panel("모두 뗄까요?", { sheet = "" }) {
            Text("달아 놓은 장식 ${count}개를 모두 떼요. 되돌리기로 무를 수 있어요.", fontSize = 15.sp, lineHeight = 22.sp, color = INK, textAlign = TextAlign.Center)
            Button({ if (tree.clear()) { sound.off(); tell?.invoke("clear"); changed(-1) }; sheet = "" }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("모두 떼기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            TextButton({ sheet = "" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("그만두기", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "rules") Panel("놀이 방법", { sheet = "" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            TextButton({ sheet = "" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, says: String, tint: Color, enabled: Boolean = true, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp), enabled = enabled) { Icon(icon, says, tint = tint) }

/** A panel over the room. A touch beside it closes it. */
@Composable
private fun Panel(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x8A1A1410)).pointerInput(close) { detectTapGestures { close() } }.safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}

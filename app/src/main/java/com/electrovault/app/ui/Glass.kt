package com.electrovault.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalDark = compositionLocalOf { true }
val LocalTilt = compositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }
val Blue = Color(0xFF6C7BFF)
val Cyan = Color(0xFF3DDCFF)
val Violet = Color(0xFFA06BFF)

@Composable fun ink() = if (LocalDark.current) Color.White else Color(0xFF0B1020)

@Composable
fun GText(t: String, size: Int = 15, w: FontWeight = FontWeight.Normal, alpha: Float = 1f, mod: Modifier = Modifier) =
    Text(t, modifier = mod, color = ink().copy(alpha), fontSize = size.sp, fontWeight = w)

/** Phone tilt (-1..1 on each axis), smoothed. Drives the moving light on every glass surface. */
@Composable
fun rememberTilt(): State<Offset> {
    val ctx = LocalContext.current
    val st = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = (-e.values[0] / 9.8f).coerceIn(-1f, 1f)
                val y = (e.values[1] / 9.8f).coerceIn(-1f, 1f)
                val o = st.value
                st.value = Offset(o.x + (x - o.x) * .15f, o.y + (y - o.y) * .15f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    return st
}

/** A water ripple: an expanding ring that fades out. */
class Ripple(val o: Offset) { val p = Animatable(0f) }

fun spawnRipple(list: SnapshotStateList<Ripple>, scope: CoroutineScope, o: Offset) {
    val r = Ripple(o)
    list.add(r)
    if (list.size > 6) list.removeAt(0)
    scope.launch {
        r.p.animateTo(1f, tween(1000, easing = LinearOutSlowInEasing))
        list.remove(r)
    }
}

fun DrawScope.drawRipples(list: List<Ripple>, maxR: Float, strength: Float) {
    list.forEach { r ->
        val p = r.p.value
        if (p < 1f) {
            val a = (1f - p) * strength
            drawCircle(Color.White.copy(a * .9f), radius = maxR * p, center = r.o, style = Stroke(2.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Cyan.copy(a * .35f), Color.Transparent), r.o, maxR * p + 1f),
                radius = maxR * p, center = r.o)
            val p2 = (p - .18f).coerceAtLeast(0f)
            if (p2 > 0f) drawCircle(Color.White.copy(a * .5f), maxR * p2 * .9f, r.o, style = Stroke(1.dp.toPx()))
        }
    }
}

/** Deep background with slowly drifting light orbs that shift as the phone tilts. */
@Composable
fun Ambient(content: @Composable BoxScope.() -> Unit) {
    val dark = LocalDark.current
    val tilt = LocalTilt.current
    val t = rememberInfiniteTransition(label = "amb")
    val ph = t.animateFloat(initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "ph")
    val bg = if (dark) listOf(Color(0xFF05060A), Color(0xFF0E1220)) else listOf(Color(0xFFEAF0FA), Color(0xFFD9E2F5))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg)).drawBehind {
        val p = ph.value
        val o = tilt.value
        fun orb(c: Color, x: Float, y: Float, r: Float) {
            val ctr = Offset(size.width * x + o.x * 70f, size.height * y + o.y * 70f)
            drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), ctr, r), r, ctr)
        }
        orb(Blue.copy(if (dark) .38f else .28f), .15f + .08f * sin(p), .12f + .05f * cos(p), size.width * .8f)
        orb(Violet.copy(if (dark) .30f else .22f), .9f + .06f * cos(p * 1.3f), .45f + .08f * sin(p * .8f), size.width * .7f)
        orb(Cyan.copy(if (dark) .26f else .22f), .2f + .1f * sin(p * .6f), .9f + .04f * cos(p), size.width * .75f)
    }, content = content)
}

/**
 * Liquid glass surface: clear water-like body, top sheen, a light that moves with phone tilt, a finger-following
 * highlight, touch ripples, and jelly physics (tilts toward the touch, squashes, wobbles back on release).
 */
fun Modifier.liquid(dark: Boolean, r: Dp = 24.dp, soft: Boolean = false, onClick: (() -> Unit)? = null): Modifier = composed {
    val tilt = LocalTilt.current
    val scope = rememberCoroutineScope()
    val ripples = remember { mutableStateListOf<Ripple>() }
    var down by remember { mutableStateOf(false) }
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }
    var sz by remember { mutableStateOf(IntSize(1, 1)) }
    val press by animateFloatAsState(if (down) 1f else 0f, spring(0.45f, 380f), label = "press")
    val fx by animateFloatAsState(tx, spring(0.7f, 300f), label = "fx")
    val fy by animateFloatAsState(ty, spring(0.7f, 300f), label = "fy")
    val shape = RoundedCornerShape(r)
    val a = if (dark) 0.07f else 0.5f
    var m: Modifier = this
        .onSizeChanged { sz = it }
        .graphicsLayer {
            if (!soft) {
                val w = sz.width.coerceAtLeast(1).toFloat()
                val h = sz.height.coerceAtLeast(1).toFloat()
                rotationY = ((fx / w) - .5f) * 16f * press
                rotationX = -((fy / h) - .5f) * 16f * press
                scaleX = 1f - .05f * press
                scaleY = 1f - .08f * press
                cameraDistance = 14f * density
            }
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull() ?: continue
                    if (c.pressed) {
                        tx = c.position.x; ty = c.position.y
                        if (!down) { down = true; spawnRipple(ripples, scope, c.position) }
                    } else if (down) down = false
                }
            }
        }
    if (onClick != null) m = m.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    m.clip(shape)
        .background(Brush.linearGradient(listOf(Color.White.copy(a + .05f), Color.White.copy(a * .35f))))
        .drawWithContent {
            drawContent()
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(.20f), Color.Transparent), endY = h * .5f))
            val t = tilt.value
            val c = Offset(w * (.25f + t.x * .25f), h * (.12f + t.y * .25f))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(.16f), Color.Transparent), c, w * .7f), w * .7f, c)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Cyan.copy(.07f)), startY = h * .55f, endY = h))
            if (press > .01f) {
                val p = Offset(fx, fy)
                val rr = 110.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(.30f * press), Color.Transparent), p, rr), rr, p)
            }
            drawRipples(ripples, maxOf(w, h), .55f)
        }
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.75f), Violet.copy(.2f), Cyan.copy(.55f))), shape)
}

/** Plain spring squish for small things (nav items, FAB). */
fun Modifier.squish(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.9f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "sq")
    this.graphicsLayer { scaleX = s; scaleY = s }.clickable(src, null, onClick = onClick)
}

@Composable
fun Glass(mod: Modifier = Modifier, r: Dp = 24.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(mod.liquid(LocalDark.current, r, false, onClick).padding(16.dp), content = content)
}

@Composable
fun Pill(text: String, sel: Boolean, onClick: () -> Unit) {
    val fill = if (sel) Modifier.background(Brush.linearGradient(listOf(Blue, Violet))) else Modifier
    Box(Modifier.liquid(LocalDark.current, 50.dp, false, onClick).then(fill).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(text, fontSize = 13.sp, color = if (sel) Color.White else ink().copy(.85f))
    }
}

@Composable
fun GField(v: String, onChange: (String) -> Unit, label: String, mod: Modifier = Modifier, kb: KeyboardType = KeyboardType.Text) {
    Box(mod.liquid(LocalDark.current, 16.dp, true, null)) {
        TextField(v, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = kb),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = ink(), unfocusedTextColor = ink(),
                focusedLabelColor = Cyan, unfocusedLabelColor = ink().copy(.6f), cursorColor = Cyan))
    }
}

@Composable
fun Bar(frac: Float, color: Color) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "bar")
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(.1f))) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun MoneyText(v: Double, cur: String, size: Int) {
    val a by animateFloatAsState(v.toFloat(), spring(stiffness = Spring.StiffnessLow), label = "money")
    GText(cur + "%,.2f".format(a.toDouble()), size, FontWeight.Bold)
}

/** Floating glass bar with a liquid blob indicator that stretches as it slides between tabs. */
@Composable
fun NavBar(tab: Int, mod: Modifier, onTab: (Int) -> Unit) {
    val tabs = listOf("Home" to Icons.Default.Home, "Parts" to Icons.Default.List, "Categories" to Icons.Default.Menu,
        "Activity" to Icons.Default.Refresh, "Settings" to Icons.Default.Settings)
    val h = remember { intArrayOf(tab, 1) }
    if (tab != h[0]) { h[1] = if (tab > h[0]) 1 else -1; h[0] = tab }
    BoxWithConstraints(mod.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)
        .liquid(LocalDark.current, 32.dp, true, null)) {
        val itemW = (maxWidth - 16.dp) / tabs.size
        val left by animateDpAsState(itemW * tab, spring(0.6f, if (h[1] > 0) 150f else 700f), label = "l")
        val right by animateDpAsState(itemW * (tab + 1), spring(0.6f, if (h[1] > 0) 700f else 150f), label = "r")
        Box(Modifier.padding(start = 8.dp + left, top = 8.dp).width((right - left).coerceAtLeast(24.dp)).height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(Brush.linearGradient(listOf(Cyan.copy(.35f), Violet.copy(.35f))))
            .border(1.dp, Color.White.copy(.5f), RoundedCornerShape(27.dp)))
        Row(Modifier.padding(8.dp)) {
            tabs.forEachIndexed { i, (l, ic) ->
                val sel = i == tab
                val s by animateFloatAsState(if (sel) 1.2f else 1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium), label = "ni")
                Column(Modifier.weight(1f).height(54.dp).squish { onTab(i) }, verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, l, Modifier.size(24.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = if (sel) Color.White else ink().copy(.6f))
                    Text(l, fontSize = 10.sp, color = if (sel) Color.White else ink().copy(.6f))
                }
            }
        }
    }
}

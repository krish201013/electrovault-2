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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Phone tilt (-1..1), smoothed. Only moves the background orbs, so it is cheap. */
@Composable
fun rememberTilt(enabled: Boolean = true): State<Offset> {
    val ctx = LocalContext.current
    val st = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = (-e.values[0] / 9.8f).coerceIn(-1f, 1f)
                val y = (e.values[1] / 9.8f).coerceIn(-1f, 1f)
                val o = st.value
                st.value = Offset(o.x + (x - o.x) * .12f, o.y + (y - o.y) * .12f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (enabled && sm != null && sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    return st
}

/** One drifting light orb. It is drawn once and only moved by the GPU, so it costs almost nothing per frame. */
@Composable
private fun Orb(c: Color, x: Float, y: Float, r: Float, ph: State<Float>, tilt: State<Offset>, speed: Int, shift: Float) {
    Box(Modifier.fillMaxSize()
        .graphicsLayer {
            translationX = sin(ph.value * speed + shift) * size.width * .08f + tilt.value.x * 70f
            translationY = cos(ph.value * speed + shift) * size.height * .04f + tilt.value.y * 70f
        }
        .drawBehind {
            val ctr = Offset(size.width * x, size.height * y)
            val rad = size.width * r
            drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), ctr, rad), rad, ctr)
        })
}

@Composable
fun Ambient(content: @Composable BoxScope.() -> Unit) {
    val dark = LocalDark.current
    val tilt = LocalTilt.current
    val t = rememberInfiniteTransition(label = "amb")
    val ph = t.animateFloat(initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "ph")
    val bg = if (dark) listOf(Color(0xFF05060A), Color(0xFF0E1220)) else listOf(Color(0xFFEAF0FA), Color(0xFFD9E2F5))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg))) {
        Orb(Blue.copy(if (dark) .38f else .28f), .15f, .12f, .8f, ph, tilt, 1, 0f)
        Orb(Violet.copy(if (dark) .30f else .22f), .9f, .45f, .7f, ph, tilt, 2, 1.5f)
        Orb(Cyan.copy(if (dark) .26f else .22f), .2f, .9f, .75f, ph, tilt, 1, 3.1f)
        content()
    }
}

/** Static clear-water glass body: translucent fill, top sheen, soft bottom glow, bright rim. No per-frame work. */
fun Modifier.glassBody(dark: Boolean, r: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(r)
    val a = if (dark) 0.07f else 0.5f
    return clip(shape)
        .background(Brush.linearGradient(listOf(Color.White.copy(a + .05f), Color.White.copy(a * .35f))))
        .drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.White.copy(.18f), .45f to Color.Transparent,
                .75f to Color.Transparent, 1f to Cyan.copy(.07f)))
        }
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.75f), Violet.copy(.2f), Cyan.copy(.55f))), shape)
}

/** Squishy press: compress on touch, spring back with a bounce. */
fun Modifier.squish(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.93f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "sq")
    this.graphicsLayer { scaleX = s; scaleY = s }.clickable(src, null, onClick = onClick)
}

fun Modifier.liquid(dark: Boolean, r: Dp = 24.dp, soft: Boolean = false, onClick: (() -> Unit)? = null): Modifier =
    (if (onClick != null) squish(onClick) else this).glassBody(dark, r)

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
    Box(mod.glassBody(LocalDark.current, 16.dp)) {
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
        .glassBody(LocalDark.current, 32.dp)) {
        val itemW = ((maxWidth - 16.dp) / tabs.size).coerceAtLeast(1.dp)
        val left by animateDpAsState(itemW * tab, spring(0.6f, if (h[1] > 0) 150f else 700f), label = "l")
        val right by animateDpAsState(itemW * (tab + 1), spring(0.6f, if (h[1] > 0) 700f else 150f), label = "r")
        Box(Modifier.padding(start = (8.dp + left).coerceAtLeast(0.dp), top = 8.dp)
            .width((right - left).coerceAtLeast(24.dp)).height(54.dp)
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

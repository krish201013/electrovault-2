package com.electrovault.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions

val LocalDark = compositionLocalOf { true }
val Blue = Color(0xFF6C7BFF); val Cyan = Color(0xFF3DDCFF); val Violet = Color(0xFFA06BFF)
@Composable fun ink() = if (LocalDark.current) Color.White else Color(0xFF0B1020)

@Composable
fun GText(t: String, size: Int = 15, w: FontWeight = FontWeight.Normal, alpha: Float = 1f, mod: Modifier = Modifier) =
    Text(t, modifier = mod, color = ink().copy(alpha), fontSize = size.sp, fontWeight = w)

/** Ambient background: deep gradient + soft blue/violet/cyan glows that the glass sits on. */
@Composable
fun Ambient(content: @Composable BoxScope.() -> Unit) {
    val dark = LocalDark.current
    val bg = if (dark) listOf(Color(0xFF05060A), Color(0xFF0E1220)) else listOf(Color(0xFFEAF0FA), Color(0xFFD9E2F5))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg)).drawBehind {
        fun glow(c: Color, x: Float, y: Float) = drawCircle(
            Brush.radialGradient(listOf(c, Color.Transparent), Offset(size.width * x, size.height * y), size.width * .75f),
            size.width * .75f, Offset(size.width * x, size.height * y))
        glow(Blue.copy(if (dark) .35f else .25f), .1f, .12f)
        glow(Violet.copy(if (dark) .28f else .2f), .95f, .5f)
        glow(Cyan.copy(if (dark) .22f else .2f), .2f, .95f)
    }, content = content)
}

/** Translucent frosted surface with a light-catching gradient and thin glowing rim. */
fun Modifier.glass(dark: Boolean, r: Dp = 24.dp): Modifier {
    val s = RoundedCornerShape(r)
    val a = if (dark) 0.10f else 0.55f
    return clip(s)
        .background(Brush.linearGradient(listOf(Color.White.copy(a + .08f), Color.White.copy(a * .4f))))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.7f), Blue.copy(.25f), Cyan.copy(.5f))), s)
}

/** Squishy press: compress on touch, bounce back on release with a spring. */
fun Modifier.squish(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.93f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "squish")
    this.graphicsLayer { scaleX = s; scaleY = s }.clickable(src, null, onClick = onClick)
}

@Composable
fun Glass(mod: Modifier = Modifier, r: Dp = 24.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = if (onClick != null) mod.squish(onClick) else mod
    Column(m.glass(LocalDark.current, r).padding(16.dp), content = content)
}

@Composable
fun Pill(text: String, sel: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val fill = if (sel) Brush.linearGradient(listOf(Blue, Violet)) else Brush.linearGradient(listOf(Color.White.copy(.08f), Color.White.copy(.08f)))
    Box(Modifier.squish(onClick).clip(shape).background(fill).border(1.dp, Color.White.copy(.25f), shape)
        .padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, fontSize = 13.sp, color = if (sel) Color.White else ink().copy(.85f))
    }
}

@Composable
fun GField(v: String, onChange: (String) -> Unit, label: String, mod: Modifier = Modifier, kb: KeyboardType = KeyboardType.Text) {
    Box(mod.glass(LocalDark.current, 16.dp)) {
        TextField(v, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = kb),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = ink(), unfocusedTextColor = ink(),
                focusedLabelColor = Cyan, unfocusedLabelColor = ink().copy(.6f), cursorColor = Cyan))
    }
}

package com.electrovault.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.electrovault.app.data.Category
import com.electrovault.app.data.Component
import com.electrovault.app.data.DefaultCats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private val utc = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
private fun d(l: Long?) = l?.let { utc.format(Date(it)) } ?: ""
private fun money(cur: String, v: Double) = cur + "%,.2f".format(v)
private val STATUS = linkedMapOf("WITH_ME" to "With me", "LENT" to "Lent out", "BORROWED" to "Borrowed")
private val PAD = PaddingValues(16.dp, 16.dp, 16.dp, 130.dp)
private val RED = Color(0xFFFF6B6B)
private fun isOverdue(c: Component) = c.status != "WITH_ME" && c.dueDate != null && c.dueDate + 86_400_000L < System.currentTimeMillis()
private fun isLow(c: Component) = c.minQty > 0 && c.quantity <= c.minQty

@Composable
fun ElectroVaultApp(vm: VM) {
    val items by vm.items.collectAsState()
    val cats by vm.cats.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Component?>(null) }
    val open = { c: Component -> detailId = c.id }
    val add = { editing = null; showEditor = true }
    BackHandler(showEditor || detailId != null || tab != 0) {
        when { showEditor -> showEditor = false; detailId != null -> detailId = null; else -> tab = 0 }
    }
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !vm.dark }
    }
    val tilt = rememberTilt()
    val still = remember { mutableStateOf(Offset.Zero) }
    val ripples = remember { mutableStateListOf<Ripple>() }
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalDark provides vm.dark, LocalTilt provides (if (vm.motion) tilt else still)) {
        Ambient {
            Box(Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var down = false
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull() ?: continue
                            if (c.pressed && !down) { down = true; spawnRipple(ripples, scope, c.position) }
                            else if (!c.pressed) down = false
                        }
                    }
                }
                .drawWithContent { drawContent(); drawRipples(ripples, size.maxDimension, .3f) }
                .statusBarsPadding()) {
                Crossfade(tab, label = "tab") { t ->
                    when (t) {
                        0 -> HomeScreen(items, cats, vm.currency, query, { query = it; if (it.isNotEmpty()) tab = 1 }, open)
                        1 -> PartsScreen(items, vm.currency, query, { query = it }, open)
                        2 -> CategoriesScreen(items, cats, vm.currency, vm::addCategory, vm::removeCategory)
                        3 -> ActivityScreen(items, vm::markReturned, open)
                        else -> SettingsScreen(vm, items)
                    }
                }
                NavBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
                Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 100.dp)
                    .squish { add() }.size(58.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Blue, Violet, Cyan))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, "Quick add", tint = Color.White)
                }
                val cur = items.firstOrNull { it.id == detailId }
                AnimatedVisibility(cur != null, enter = fadeIn() + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = .88f),
                    exit = fadeOut() + scaleOut(targetScale = .92f)) {
                    cur?.let { c ->
                        DetailScreen(c, vm.currency, { detailId = null }, { editing = c; showEditor = true },
                            { vm.delete(c); detailId = null }, { vm.markReturned(c) }, { vm.toggleFav(c) },
                            { vm.adjustQty(c, it) }, { vm.duplicate(c) })
                    }
                }
                AnimatedVisibility(showEditor, enter = fadeIn() + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = .9f),
                    exit = fadeOut() + scaleOut(targetScale = .92f)) {
                    EditorScreen(editing, cats, vm.currency, { vm.save(it); showEditor = false }, { showEditor = false })
                }
                vm.message?.let { m ->
                    LaunchedEffect(m) { delay(2600); vm.dismissMessage() }
                    Glass(Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) { GText(m, 14) }
                }
            }
        }
    }
}

@Composable
fun Thumb(c: Component, size: Int) {
    val m = Modifier.size(size.dp).clip(RoundedCornerShape(16.dp))
    if (c.photoUri != null) AsyncImage(c.photoUri, c.name, m, contentScale = ContentScale.Crop)
    else Box(m.background(Brush.linearGradient(listOf(Blue.copy(.6f), Violet.copy(.6f)))), contentAlignment = Alignment.Center) {
        Text(c.name.take(1).uppercase(), color = Color.White, fontSize = (size / 2.5).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ItemRow(c: Component, cur: String, open: (Component) -> Unit) {
    Glass(Modifier.fillMaxWidth(), onClick = { open(c) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(c, 52); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GText(c.name, 16, FontWeight.SemiBold)
                    if (c.favorite) { Spacer(Modifier.width(6.dp)); Icon(Icons.Default.Star, null, Modifier.size(14.dp), tint = Color(0xFFFFD166)) }
                }
                GText("${c.category} · qty ${c.quantity}" + if (isLow(c)) " · low stock" else "", 12, alpha = .6f)
            }
            Column(horizontalAlignment = Alignment.End) {
                GText(money(cur, c.price * c.quantity), 13, FontWeight.SemiBold)
                GText(STATUS[c.status] ?: "", 11, alpha = .6f)
            }
        }
    }
}

@Composable
fun Empty(text: String) {
    val t = rememberInfiniteTransition(label = "e")
    val s by t.animateFloat(initialValue = .92f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Search, null, Modifier.size(56.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = Cyan)
        Spacer(Modifier.height(12.dp)); GText(text, 14, alpha = .6f)
    }
}

@Composable
fun Stat(label: String, n: Int, mod: Modifier) = Glass(mod) {
    val v by animateIntAsState(n, spring(stiffness = Spring.StiffnessLow), label = "n")
    GText("$v", 30, FontWeight.Bold); GText(label, 12, alpha = .65f)
}

@Composable
fun HomeScreen(items: List<Component>, cats: List<Category>, cur: String, query: String, onQuery: (String) -> Unit, open: (Component) -> Unit) {
    val totalCost = items.sumOf { it.price * it.quantity }
    val units = items.sumOf { it.quantity }
    val low = items.filter { isLow(it) }
    val late = items.filter { isOverdue(it) }
    val favs = items.filter { it.favorite }
    val top = items.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.take(4)
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Column { GText("ElectroVault", 32, FontWeight.Bold); GText("Your lab, in liquid glass.", 14, alpha = .6f) } }
        item { GField(query, onQuery, "Search components") }
        item {
            Glass(Modifier.fillMaxWidth(), r = 28.dp) {
                GText("Total value", 13, alpha = .65f)
                MoneyText(totalCost, cur, 38)
                GText("${items.size} parts · $units units", 13, alpha = .65f)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Components", items.size, Modifier.weight(1f)); Stat("Categories", cats.size, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("With me", items.count { it.status == "WITH_ME" }, Modifier.weight(1f))
                Stat("Lent", items.count { it.status == "LENT" }, Modifier.weight(1f))
                Stat("Borrowed", items.count { it.status == "BORROWED" }, Modifier.weight(1f))
            }
        }
        if (late.isNotEmpty()) item {
            Glass(Modifier.fillMaxWidth()) {
                Text("Overdue returns", color = RED, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                late.forEach { GText("${it.name} · ${it.person} · due ${d(it.dueDate)}", 13, alpha = .8f) }
            }
        }
        if (low.isNotEmpty()) item {
            Glass(Modifier.fillMaxWidth()) {
                Text("Running low", color = Color(0xFFFFB86B), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                low.forEach { GText("${it.name} · ${it.quantity} left", 13, alpha = .8f) }
            }
        }
        if (favs.isNotEmpty()) item {
            Column {
                GText("Favorites", 18, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    favs.forEach { c ->
                        Glass(Modifier.width(120.dp), onClick = { open(c) }) { Thumb(c, 48); Spacer(Modifier.height(8.dp)); GText(c.name, 13) }
                    }
                }
            }
        }
        if (top.isNotEmpty()) item {
            Column {
                GText("Frequently used", 18, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    top.forEach { Pill("${it.key} · ${it.value}", false) {} }
                }
            }
        }
        item { GText("Recently added", 18, FontWeight.SemiBold) }
        if (items.isEmpty()) item { Empty("Nothing here yet. Tap + to add your first part.") }
        lazyItems(items.take(5), key = { it.id }) { ItemRow(it, cur, open) }
    }
}

@Composable
fun PartsScreen(items: List<Component>, cur: String, query: String, onQuery: (String) -> Unit, open: (Component) -> Unit) {
    var filter by remember { mutableStateOf<String?>(null) }   // null = all, "FAV" = favorites, else status
    var sort by remember { mutableIntStateOf(1) }
    val q = query.trim().lowercase()
    val list = items.filter {
        (filter == null || (filter == "FAV" && it.favorite) || it.status == filter) &&
            (q.isEmpty() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q) ||
                it.specs.lowercase().contains(q) || it.location.lowercase().contains(q))
    }.let { l ->
        when (sort) {
            0 -> l.sortedBy { c -> c.name.lowercase() }
            2 -> l.sortedByDescending { c -> c.purchaseDate ?: 0L }
            3 -> l.sortedByDescending { c -> c.price * c.quantity }
            4 -> l.sortedByDescending { c -> c.quantity }
            else -> l
        }
    }
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GText("Components", 28, FontWeight.Bold) }
        item { GField(query, onQuery, "Search name, category, specs, location") }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All", filter == null) { filter = null }
                Pill("Favorites", filter == "FAV") { filter = "FAV" }
                STATUS.forEach { (k, v) -> Pill(v, filter == k) { filter = k } }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("A–Z", "Recent", "Purchased", "Value", "Quantity").forEachIndexed { i, s -> Pill(s, sort == i) { sort = i } }
            }
        }
        item { GText("${list.size} shown · ${money(cur, list.sumOf { it.price * it.quantity })}", 13, alpha = .6f) }
        if (list.isEmpty()) item { Empty("No matching components.") }
        lazyItems(list, key = { it.id }) { ItemRow(it, cur, open) }
    }
}

@Composable
fun CategoriesScreen(items: List<Component>, cats: List<Category>, cur: String, add: (String) -> Unit, remove: (Category) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Category?>(null) }
    val values = cats.associate { c -> c.name to items.filter { it.category == c.name }.sumOf { it.price * it.quantity } }
    val maxV = (values.values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GText("Categories", 28, FontWeight.Bold) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GField(name, { name = it }, "New category", Modifier.weight(1f)); Spacer(Modifier.width(10.dp))
                Pill("Add", true) { add(name); name = "" }
            }
        }
        lazyItems(cats, key = { it.id }) { c ->
            val v = values[c.name] ?: 0.0
            Glass(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        GText(c.name, 16, FontWeight.SemiBold)
                        GText("${items.count { it.category == c.name }} parts · ${money(cur, v)}", 12, alpha = .65f)
                    }
                    if (c.name !in DefaultCats) Pill("Remove", false) { pending = c }
                }
                Spacer(Modifier.height(8.dp))
                Bar((v / maxV).toFloat(), Cyan)
            }
        }
    }
    pending?.let { c ->
        AlertDialog(onDismissRequest = { pending = null },
            confirmButton = { TextButton({ remove(c); pending = null }) { Text("Remove") } },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } },
            title = { Text("Remove ${c.name}?") }, text = { Text("Its parts move to Other electronics.") })
    }
}

@Composable
fun ActivityScreen(items: List<Component>, ret: (Component) -> Unit, open: (Component) -> Unit) {
    @Composable fun section(title: String, key: String) {
        val l = items.filter { it.status == key }
        GText(title, 18, FontWeight.SemiBold)
        if (l.isEmpty()) GText("Nothing here.", 13, alpha = .5f)
        l.forEach { c ->
            Glass(Modifier.fillMaxWidth(), onClick = { open(c) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        GText(c.name, 16, FontWeight.SemiBold)
                        GText((if (key == "LENT") "To " else "From ") + c.person, 13, alpha = .7f)
                        Text("Due ${d(c.dueDate).ifEmpty { "—" }}" + if (isOverdue(c)) " · overdue" else "", fontSize = 12.sp,
                            color = if (isOverdue(c)) RED else ink().copy(.6f))
                    }
                    Pill("Returned", true) { ret(c) }
                }
            }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GText("Activity", 28, FontWeight.Bold); section("Lent out", "LENT"); section("Borrowed", "BORROWED")
    }
}

@Composable
fun SettingsScreen(vm: VM, items: List<Component>) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val exp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u: Uri? -> if (u != null) vm.exportTo(u) }
    val imp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> if (u != null) vm.importFrom(u) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GText("Settings", 28, FontWeight.Bold)
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { GText("Dark theme", 16, mod = Modifier.weight(1f)); Switch(vm.dark, vm::changeDark) }
        }
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { GText("Motion effects", 16); GText("Glass light follows phone tilt, drifting orbs", 12, alpha = .6f) }
                Switch(vm.motion, vm::changeMotion)
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            GText("Currency", 16); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("\$", "€", "£", "₹", "¥").forEach { Pill(it, vm.currency == it) { vm.changeCurrency(it) } }
            }
        }
        Glass(Modifier.fillMaxWidth(), onClick = { exp.launch("electrovault-backup.json") }) {
            GText("Back up data", 16); GText("Save all parts and categories to a file (photos stay on this phone)", 12, alpha = .6f)
        }
        Glass(Modifier.fillMaxWidth(), onClick = { imp.launch(arrayOf("*/*")) }) {
            GText("Restore from backup", 16); GText("Adds the parts from a backup file", 12, alpha = .6f)
        }
        Glass(Modifier.fillMaxWidth(), onClick = {
            val csv = "name,category,qty,unit price,total,status,person,location\n" + items.joinToString("\n") { c ->
                listOf(c.name, c.category, c.quantity, c.price, c.price * c.quantity, c.status, c.person, c.location)
                    .joinToString(",") { "\"" + it.toString().replace("\"", "\"\"") + "\"" } }
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_TEXT, csv), "Export inventory"))
        }) { GText("Export inventory (CSV)", 16); GText("Share as text via any app", 12, alpha = .6f) }
        Glass(Modifier.fillMaxWidth(), onClick = { confirm = true }) { Text("Erase all local data", fontSize = 16.sp, color = RED) }
        Glass(Modifier.fillMaxWidth()) { GText("ElectroVault 2.0", 16); GText("All data stays on this device.", 12, alpha = .6f) }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ vm.clearAll(); confirm = false }) { Text("Erase") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        title = { Text("Erase everything?") }, text = { Text("This removes every component and custom category.") })
}

@Composable
fun DetailScreen(c: Component, cur: String, onClose: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
                 onReturn: () -> Unit, onFav: () -> Unit, onQty: (Int) -> Unit, onDup: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(if (LocalDark.current) .75f else .35f))
        .clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Back", false, onClose); Spacer(Modifier.weight(1f))
                Pill(if (c.favorite) "★" else "☆", c.favorite, onFav); Spacer(Modifier.width(8.dp))
                Pill("Edit", false, onEdit); Spacer(Modifier.width(8.dp)); Pill("Delete", false) { confirm = true }
            }
            Box(Modifier.fillMaxWidth().height(260.dp).liquid(LocalDark.current, 28.dp, true, null)) {
                if (c.photoUri != null) AsyncImage(c.photoUri, c.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GText(c.name.take(1).uppercase(), 80, FontWeight.Bold, .5f) }
            }
            Glass(Modifier.fillMaxWidth()) {
                GText(c.name, 26, FontWeight.Bold); GText(c.category, 14, alpha = .7f)
                if (c.location.isNotBlank()) GText("Stored in ${c.location}", 13, alpha = .7f)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("−", false) { onQty(-1) }
                    GText("${c.quantity}", 26, FontWeight.Bold, mod = Modifier.padding(horizontal = 18.dp))
                    Pill("+", true) { onQty(1) }
                }
                if (isLow(c)) Text("Low stock (alert at ${c.minQty})", color = Color(0xFFFFB86B), fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                GText("Price each: ${money(cur, c.price)}", 15)
                GText("Total value: ${money(cur, c.price * c.quantity)}", 15, FontWeight.SemiBold)
                if (c.purchaseDate != null) GText("Purchased: ${d(c.purchaseDate)}", 15)
            }
            Glass(Modifier.fillMaxWidth()) {
                GText(STATUS[c.status] ?: "", 18, FontWeight.SemiBold)
                if (c.status != "WITH_ME") {
                    GText((if (c.status == "LENT") "Lent to " else "Borrowed from ") + c.person, 15)
                    GText("Since ${d(c.fromDate).ifEmpty { "—" }} · due ${d(c.dueDate).ifEmpty { "—" }}", 13, alpha = .7f)
                    Spacer(Modifier.height(8.dp)); Pill("Mark returned", true, onReturn)
                }
            }
            if (c.specs.isNotBlank()) Glass(Modifier.fillMaxWidth()) { GText("Specifications", 16, FontWeight.SemiBold); GText(c.specs, 14, alpha = .85f) }
            if (c.notes.isNotBlank()) Glass(Modifier.fillMaxWidth()) { GText("Notes", 16, FontWeight.SemiBold); GText(c.notes, 14, alpha = .85f) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Duplicate", false, onDup)
                Pill("Share", false) {
                    val t = "${c.name} (${c.category}) x${c.quantity}" + if (c.specs.isNotBlank()) "\n${c.specs}" else ""
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Share part"))
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ confirm = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        title = { Text("Delete ${c.name}?") })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: Long?, mod: Modifier, onPick: (Long?) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Glass(mod, 16.dp, onClick = { show = true }) {
        GText(label, 11, alpha = .6f); GText(if (value == null) "Select" else d(value), 15)
    }
    if (show) {
        val st = rememberDatePickerState(initialSelectedDateMillis = value)
        DatePickerDialog(onDismissRequest = { show = false },
            confirmButton = { TextButton({ onPick(st.selectedDateMillis); show = false }) { Text("OK") } },
            dismissButton = { TextButton({ onPick(null); show = false }) { Text("Clear") } }) { DatePicker(state = st) }
    }
}

@Composable
fun EditorScreen(init: Component?, cats: List<Category>, cur: String, onSave: (Component) -> Unit, onClose: () -> Unit) {
    var name by remember(init) { mutableStateOf(init?.name ?: "") }
    var category by remember(init) { mutableStateOf(init?.category ?: "Other electronics") }
    var qty by remember(init) { mutableStateOf((init?.quantity ?: 1).toString()) }
    var minQty by remember(init) { mutableStateOf(if ((init?.minQty ?: 0) == 0) "" else init!!.minQty.toString()) }
    var price by remember(init) { mutableStateOf(if (init == null || init.price == 0.0) "" else init.price.toString()) }
    var specs by remember(init) { mutableStateOf(init?.specs ?: "") }
    var notes by remember(init) { mutableStateOf(init?.notes ?: "") }
    var location by remember(init) { mutableStateOf(init?.location ?: "") }
    var status by remember(init) { mutableStateOf(init?.status ?: "WITH_ME") }
    var person by remember(init) { mutableStateOf(init?.person ?: "") }
    var purchase by remember(init) { mutableStateOf(init?.purchaseDate) }
    var from by remember(init) { mutableStateOf(init?.fromDate) }
    var due by remember(init) { mutableStateOf(init?.dueDate) }
    var photo by remember(init) { mutableStateOf(init?.photoUri) }
    var error by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u: Uri? ->
        if (u != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(ctx.filesDir, "img_${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    Uri.fromFile(f).toString()
                }.getOrNull()
            }
            if (saved != null) photo = saved else error = "Couldn't read that image."
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.6f)).clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GText(if (init == null) "Add component" else "Edit component", 26, FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(84.dp).liquid(LocalDark.current, 20.dp, false) { pick.launch("image/*") }, contentAlignment = Alignment.Center) {
                    if (photo != null) AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.Add, "Photo", tint = Cyan)
                }
                Spacer(Modifier.width(12.dp)); GField(name, { name = it }, "Name", Modifier.weight(1f))
            }
            GText("Category", 14, alpha = .7f)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { Pill(it.name, category == it.name) { category = it.name } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GField(qty, { qty = it }, "Quantity", Modifier.weight(1f), KeyboardType.Number)
                GField(price, { price = it }, "Price each ($cur)", Modifier.weight(1f), KeyboardType.Decimal)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GField(minQty, { minQty = it }, "Low-stock alert at", Modifier.weight(1f), KeyboardType.Number)
                GField(location, { location = it }, "Storage location", Modifier.weight(1f))
            }
            DateField("Purchase date", purchase, Modifier.fillMaxWidth()) { purchase = it }
            GField(specs, { specs = it }, "Specifications")
            GText("Ownership", 14, alpha = .7f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { STATUS.forEach { (k, v) -> Pill(v, status == k) { status = k } } }
            if (status != "WITH_ME") {
                GField(person, { person = it }, if (status == "LENT") "Lent to" else "Borrowed from")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("Date", from, Modifier.weight(1f)) { from = it }
                    DateField("Return by", due, Modifier.weight(1f)) { due = it }
                }
            }
            GField(notes, { notes = it }, "Notes")
            error?.let { Text(it, color = RED, fontSize = 13.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Cancel", false, onClose)
                Pill("Save", true) {
                    val q = qty.toIntOrNull()
                    val pr = if (price.isBlank()) 0.0 else price.toDoubleOrNull()
                    val mq = if (minQty.isBlank()) 0 else minQty.toIntOrNull()
                    error = when {
                        name.isBlank() -> "Name is required."
                        q == null || q < 0 -> "Quantity must be a whole number."
                        mq == null || mq < 0 -> "Low-stock alert must be a whole number."
                        pr == null || pr < 0 -> "Price must be a number."
                        status != "WITH_ME" && person.isBlank() -> "Enter the person's name."
                        else -> null
                    }
                    if (error == null) onSave((init ?: Component(name = name)).copy(
                        name = name.trim(), photoUri = photo, category = category, quantity = q!!, specs = specs.trim(),
                        price = pr!!, purchaseDate = purchase, notes = notes.trim(), status = status,
                        person = if (status == "WITH_ME") "" else person.trim(),
                        fromDate = if (status == "WITH_ME") null else from, dueDate = if (status == "WITH_ME") null else due,
                        minQty = mq!!, location = location.trim()))
                }
            }
        }
    }
}

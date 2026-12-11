package com.electrovault.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.electrovault.app.data.Category
import com.electrovault.app.data.Component
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
private fun d(l: Long?) = l?.let { fmt.format(Date(it)) } ?: ""
private fun p(s: String): Long? = runCatching { fmt.parse(s.trim())!!.time }.getOrNull()
private val STATUS = linkedMapOf("WITH_ME" to "With me", "LENT" to "Lent out", "BORROWED" to "Borrowed")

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

    CompositionLocalProvider(LocalDark provides vm.dark) {
        Ambient {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                Crossfade(tab, label = "tab") { t ->
                    when (t) {
                        0 -> Home(items, cats, query, { query = it; if (it.isNotEmpty()) tab = 1 }, open, add)
                        1 -> Parts(items, query, { query = it }, open)
                        2 -> Categories(items, cats, vm::addCategory)
                        3 -> Activity(items, vm::markReturned, open)
                        else -> Settings(vm, items)
                    }
                }
                NavBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
                val s by animateFloatAsState(1f, spring(Spring.DampingRatioMediumBouncy), label = "fab")
                Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 96.dp)
                    .graphicsLayer { scaleX = s; scaleY = s }.squish { add() }.size(58.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Blue, Violet, Cyan))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, "Quick add", tint = Color.White)
                }
                val cur = items.firstOrNull { it.id == detailId }
                AnimatedVisibility(cur != null, enter = fadeIn() + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = .88f),
                    exit = fadeOut() + scaleOut(targetScale = .92f)) {
                    cur?.let { c ->
                        Detail(c, vm.currency, { detailId = null }, { editing = c; showEditor = true },
                            { vm.delete(c); detailId = null }, { vm.markReturned(c) })
                    }
                }
                AnimatedVisibility(showEditor, enter = fadeIn() + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = .9f),
                    exit = fadeOut() + scaleOut(targetScale = .92f)) {
                    Editor(editing, cats, vm.currency, { vm.save(it); showEditor = false }, { showEditor = false })
                }
            }
        }
    }
}

@Composable
fun NavBar(tab: Int, mod: Modifier, onTab: (Int) -> Unit) {
    val tabs = listOf("Home" to Icons.Default.Home, "Parts" to Icons.Default.List, "Categories" to Icons.Default.Menu,
        "Activity" to Icons.Default.Refresh, "Settings" to Icons.Default.Settings)
    Row(mod.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
        .glass(LocalDark.current, 32.dp).padding(8.dp)) {
        tabs.forEachIndexed { i, (l, ic) ->
            val sel = i == tab
            val s by animateFloatAsState(if (sel) 1.25f else 1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium), label = "ni")
            Column(Modifier.weight(1f).squish { onTab(i) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(ic, l, Modifier.size(24.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = if (sel) Cyan else ink().copy(.6f))
                Text(l, fontSize = 10.sp, color = if (sel) Cyan else ink().copy(.6f))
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
fun ItemRow(c: Component, open: (Component) -> Unit) {
    Glass(Modifier.fillMaxWidth(), onClick = { open(c) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(c, 52); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GText(c.name, 16, FontWeight.SemiBold)
                GText("${c.category} · qty ${c.quantity}", 12, alpha = .6f)
            }
            GText(STATUS[c.status] ?: "", 12, alpha = .8f)
        }
    }
}

@Composable
fun Empty(text: String) {
    val t = rememberInfiniteTransition(label = "e")
    val s by t.animateFloat(.92f, 1.08f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Search, null, Modifier.size(56.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = Cyan)
        Spacer(Modifier.height(12.dp)); GText(text, 14, alpha = .6f)
    }
}

@Composable
fun Stat(label: String, n: Int, mod: Modifier) = Glass(mod) {
    val v by animateIntAsState(n, spring(stiffness = Spring.StiffnessLow), label = "n")
    GText("$v", 32, FontWeight.Bold); GText(label, 12, alpha = .65f)
}

private val PAD = PaddingValues(16.dp, 16.dp, 16.dp, 130.dp)

@Composable
fun Home(items: List<Component>, cats: List<Category>, query: String, onQuery: (String) -> Unit, open: (Component) -> Unit, add: () -> Unit) {
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { GText("ElectroVault", 32, FontWeight.Bold); GText("Your lab, in glass.", 14, alpha = .6f) }
        item { GField(query, onQuery, "Search components") }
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
        val top = items.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.take(4)
        if (top.isNotEmpty()) item {
            GText("Frequently used", 18, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                top.forEach { Pill("${it.key} · ${it.value}", false) {} }
            }
        }
        item { GText("Recently added", 18, FontWeight.SemiBold) }
        if (items.isEmpty()) item { Empty("Nothing here yet. Tap + to add your first part.") }
        lazyItems(items.take(5), key = { it.id }) { ItemRow(it, open) }
    }
}

@Composable
fun Parts(items: List<Component>, query: String, onQuery: (String) -> Unit, open: (Component) -> Unit) {
    var status by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableIntStateOf(1) }
    val q = query.trim().lowercase()
    val list = items.filter { (status == null || it.status == status) &&
        (q.isEmpty() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q) || it.specs.lowercase().contains(q)) }
        .let { when (sort) { 0 -> it.sortedBy { c -> c.name.lowercase() }; 2 -> it.sortedByDescending { c -> c.purchaseDate ?: 0L }; else -> it } }
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GText("Components", 28, FontWeight.Bold) }
        item { GField(query, onQuery, "Search name, category, specs") }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All", status == null) { status = null }
                STATUS.forEach { (k, v) -> Pill(v, status == k) { status = k } }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("A–Z", "Recent", "Purchased").forEachIndexed { i, s -> Pill(s, sort == i) { sort = i } }
            }
        }
        if (list.isEmpty()) item { Empty("No matching components.") }
        lazyItems(list, key = { it.id }) { ItemRow(it, open) }
    }
}

@Composable
fun Categories(items: List<Component>, cats: List<Category>, add: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GText("Categories", 28, FontWeight.Bold) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GField(name, { name = it }, "New category", Modifier.weight(1f)); Spacer(Modifier.width(10.dp))
                Pill("Add", true) { add(name); name = "" }
            }
        }
        lazyItems(cats, key = { it.id }) { c ->
            Glass(Modifier.fillMaxWidth()) {
                Row { GText(c.name, 16, mod = Modifier.weight(1f)); GText("${items.count { it.category == c.name }}", 16, alpha = .6f) }
            }
        }
    }
}

@Composable
fun Activity(items: List<Component>, ret: (Component) -> Unit, open: (Component) -> Unit) {
    val now = System.currentTimeMillis()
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
                        val late = c.dueDate != null && c.dueDate < now
                        Text("Due ${d(c.dueDate).ifEmpty { "—" }}", fontSize = 12.sp, color = if (late) Color(0xFFFF6B6B) else ink().copy(.6f))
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
fun Settings(vm: VM, items: List<Component>) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GText("Settings", 28, FontWeight.Bold)
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GText("Dark theme", 16, mod = Modifier.weight(1f)); Switch(vm.dark, vm::changeDark)
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            GText("Currency", 16); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("\$", "€", "£", "₹").forEach { Pill(it, vm.currency == it) { vm.changeCurrency(it) } }
            }
        }
        Glass(Modifier.fillMaxWidth(), onClick = {
            val csv = "name,category,qty,price,status,person\n" + items.joinToString("\n") { c ->
                listOf(c.name, c.category, c.quantity, c.price, c.status, c.person).joinToString(",") { "\"" + it.toString().replace("\"", "\"\"") + "\"" } }
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_TEXT, csv), "Export inventory"))
        }) { GText("Export inventory (CSV)", 16); GText("Share as text via any app", 12, alpha = .6f) }
        Glass(Modifier.fillMaxWidth(), onClick = { confirm = true }) {
            Text("Erase all local data", fontSize = 16.sp, color = Color(0xFFFF6B6B))
        }
        Glass(Modifier.fillMaxWidth()) { GText("ElectroVault 1.0", 16); GText("All data stays on this device.", 12, alpha = .6f) }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ vm.clearAll(); confirm = false }) { Text("Erase") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        title = { Text("Erase everything?") }, text = { Text("This removes every component and custom category.") })
}

@Composable
fun Detail(c: Component, cur: String, onClose: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onReturn: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(if (LocalDark.current) .75f else .35f))
        .clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(PAD), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Back", false, onClose); Spacer(Modifier.weight(1f))
                Pill("Edit", false, onEdit); Spacer(Modifier.width(8.dp)); Pill("Delete", false) { confirm = true }
            }
            Box(Modifier.fillMaxWidth().height(260.dp).glass(LocalDark.current, 28.dp)) {
                if (c.photoUri != null) AsyncImage(c.photoUri, c.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GText(c.name.take(1).uppercase(), 80, FontWeight.Bold, .5f) }
            }
            Glass(Modifier.fillMaxWidth()) {
                GText(c.name, 26, FontWeight.Bold); GText(c.category, 14, alpha = .7f)
                Spacer(Modifier.height(10.dp))
                GText("Quantity: ${c.quantity}", 15)
                GText("Price: $cur${"%.2f".format(c.price)}", 15)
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
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ confirm = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        title = { Text("Delete ${c.name}?") })
}

@Composable
fun Editor(init: Component?, cats: List<Category>, cur: String, onSave: (Component) -> Unit, onClose: () -> Unit) {
    var name by remember(init) { mutableStateOf(init?.name ?: "") }
    var category by remember(init) { mutableStateOf(init?.category ?: "Other electronics") }
    var qty by remember(init) { mutableStateOf((init?.quantity ?: 1).toString()) }
    var price by remember(init) { mutableStateOf(if (init == null || init.price == 0.0) "" else init.price.toString()) }
    var specs by remember(init) { mutableStateOf(init?.specs ?: "") }
    var notes by remember(init) { mutableStateOf(init?.notes ?: "") }
    var status by remember(init) { mutableStateOf(init?.status ?: "WITH_ME") }
    var person by remember(init) { mutableStateOf(init?.person ?: "") }
    var bought by remember(init) { mutableStateOf(d(init?.purchaseDate)) }
    var from by remember(init) { mutableStateOf(d(init?.fromDate)) }
    var due by remember(init) { mutableStateOf(d(init?.dueDate)) }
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
                Box(Modifier.size(84.dp).squish { pick.launch("image/*") }.glass(LocalDark.current, 20.dp), contentAlignment = Alignment.Center) {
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
                GField(price, { price = it }, "Price ($cur)", Modifier.weight(1f), KeyboardType.Decimal)
            }
            GField(bought, { bought = it }, "Purchase date (yyyy-MM-dd)")
            GField(specs, { specs = it }, "Specifications")
            GText("Ownership", 14, alpha = .7f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { STATUS.forEach { (k, v) -> Pill(v, status == k) { status = k } } }
            if (status != "WITH_ME") {
                GField(person, { person = it }, if (status == "LENT") "Lent to" else "Borrowed from")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GField(from, { from = it }, "Date (yyyy-MM-dd)", Modifier.weight(1f))
                    GField(due, { due = it }, "Return by", Modifier.weight(1f))
                }
            }
            GField(notes, { notes = it }, "Notes")
            error?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Cancel", false, onClose)
                Pill("Save", true) {
                    val q = qty.toIntOrNull(); val pr = if (price.isBlank()) 0.0 else price.toDoubleOrNull()
                    error = when {
                        name.isBlank() -> "Name is required."
                        q == null || q < 0 -> "Quantity must be a whole number."
                        pr == null || pr < 0 -> "Price must be a number."
                        status != "WITH_ME" && person.isBlank() -> "Enter the person's name."
                        listOf(bought, from, due).any { it.isNotBlank() && p(it) == null } -> "Dates must look like 2026-12-31."
                        else -> null
                    }
                    if (error == null) onSave((init ?: Component(name = name)).copy(
                        name = name.trim(), photoUri = photo, category = category, quantity = q!!, specs = specs.trim(),
                        price = pr!!, purchaseDate = p(bought), notes = notes.trim(), status = status,
                        person = if (status == "WITH_ME") "" else person.trim(),
                        fromDate = if (status == "WITH_ME") null else p(from), dueDate = if (status == "WITH_ME") null else p(due)))
                }
            }
        }
    }
}

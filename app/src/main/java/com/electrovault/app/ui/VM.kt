package com.electrovault.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.electrovault.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class VM(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, Db::class.java, "electrovault.db").addMigrations(MIGRATION_1_2).build()
    private val dao = db.dao()
    private val prefs = app.getSharedPreferences("ev", 0)

    val items = dao.components().catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cats = dao.categories().catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var dark by mutableStateOf(prefs.getBoolean("dark", true)); private set
    var motion by mutableStateOf(prefs.getBoolean("motion", true)); private set
    var currency by mutableStateOf(prefs.getString("cur", "\$") ?: "\$"); private set
    var message by mutableStateOf<String?>(null); private set

    init { viewModelScope.launch { runCatching { seed() } } }
    private suspend fun seed() { if (dao.catCount() == 0) DefaultCats.forEach { dao.addCategory(Category(name = it)) } }

    fun save(c: Component) { viewModelScope.launch { runCatching { dao.save(c) }.onFailure { message = "Couldn't save" } } }
    fun delete(c: Component) { viewModelScope.launch { runCatching { dao.delete(c) }.onFailure { message = "Couldn't delete" } } }
    fun markReturned(c: Component) = save(c.copy(status = "WITH_ME", person = "", fromDate = null, dueDate = null))
    fun toggleFav(c: Component) = save(c.copy(favorite = !c.favorite))
    fun adjustQty(c: Component, delta: Int) = save(c.copy(quantity = (c.quantity + delta).coerceAtLeast(0)))
    fun duplicate(c: Component) = save(c.copy(id = 0, name = c.name + " copy", addedAt = System.currentTimeMillis()))
    fun addCategory(n: String) { if (n.isNotBlank()) viewModelScope.launch { dao.addCategory(Category(name = n.trim())) } }
    fun removeCategory(cat: Category) {
        viewModelScope.launch { dao.moveCategory(cat.name, "Other electronics"); dao.deleteCategory(cat) }
    }
    fun changeDark(v: Boolean) { dark = v; prefs.edit().putBoolean("dark", v).apply() }
    fun changeMotion(v: Boolean) { motion = v; prefs.edit().putBoolean("motion", v).apply() }
    fun changeCurrency(v: String) { currency = v; prefs.edit().putString("cur", v).apply() }
    fun dismissMessage() { message = null }
    fun clearAll() { viewModelScope.launch(Dispatchers.IO) { db.clearAllTables(); seed(); message = "All data erased" } }

    fun exportTo(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val root = JSONObject()
                root.put("app", "ElectroVault")
                root.put("categories", JSONArray(dao.catList().map { it.name }))
                val arr = JSONArray()
                dao.allComponents().forEach { c ->
                    arr.put(JSONObject().put("name", c.name).put("photoUri", c.photoUri ?: JSONObject.NULL)
                        .put("category", c.category).put("quantity", c.quantity).put("specs", c.specs)
                        .put("price", c.price).put("purchaseDate", c.purchaseDate ?: JSONObject.NULL)
                        .put("notes", c.notes).put("status", c.status).put("person", c.person)
                        .put("fromDate", c.fromDate ?: JSONObject.NULL).put("dueDate", c.dueDate ?: JSONObject.NULL)
                        .put("favorite", c.favorite).put("minQty", c.minQty).put("location", c.location))
                }
                root.put("components", arr)
                getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { it.write(root.toString(2).toByteArray()) }
            }.onSuccess { message = "Backup saved" }.onFailure { message = "Backup failed" }
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val txt = getApplication<Application>().contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                val root = JSONObject(txt)
                root.optJSONArray("categories")?.let { a ->
                    for (i in 0 until a.length()) dao.addCategory(Category(name = a.getString(i)))
                }
                val arr = root.getJSONArray("components")
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val photo = o.optString("photoUri", "").takeIf { it.isNotEmpty() && it != "null" && File(Uri.parse(it).path ?: "").exists() }
                    Component(name = o.getString("name"), photoUri = photo, category = o.optString("category", "Other electronics"),
                        quantity = o.optInt("quantity", 1), specs = o.optString("specs", ""), price = o.optDouble("price", 0.0),
                        purchaseDate = if (o.isNull("purchaseDate")) null else o.getLong("purchaseDate"),
                        notes = o.optString("notes", ""), status = o.optString("status", "WITH_ME"), person = o.optString("person", ""),
                        fromDate = if (o.isNull("fromDate")) null else o.getLong("fromDate"),
                        dueDate = if (o.isNull("dueDate")) null else o.getLong("dueDate"),
                        favorite = o.optBoolean("favorite", false), minQty = o.optInt("minQty", 0), location = o.optString("location", ""))
                }
                dao.insertAll(list)
                list.size
            }.onSuccess { message = "Restored $it items" }.onFailure { message = "Couldn't read that backup file" }
        }
    }
}

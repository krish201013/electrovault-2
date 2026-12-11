package com.electrovault.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.electrovault.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VM(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, Db::class.java, "electrovault.db").build()
    private val dao = db.dao()
    private val prefs = app.getSharedPreferences("ev", 0)
    private val defaults = listOf("Microcontrollers", "Sensors", "Displays", "Modules", "Motors", "Batteries",
        "Cables", "Resistors and capacitors", "Tools", "Other electronics")

    val items = dao.components().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cats = dao.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var dark by mutableStateOf(prefs.getBoolean("dark", true)); private set
    var currency by mutableStateOf(prefs.getString("cur", "\$") ?: "\$"); private set

    init { viewModelScope.launch { seed() } }
    private suspend fun seed() { if (dao.catCount() == 0) defaults.forEach { dao.addCategory(Category(name = it)) } }

    fun save(c: Component) { viewModelScope.launch { dao.save(c) } }
    fun delete(c: Component) { viewModelScope.launch { dao.delete(c) } }
    fun markReturned(c: Component) = save(c.copy(status = "WITH_ME", person = "", fromDate = null, dueDate = null))
    fun addCategory(n: String) { if (n.isNotBlank()) viewModelScope.launch { dao.addCategory(Category(name = n.trim())) } }
    fun changeDark(v: Boolean) { dark = v; prefs.edit().putBoolean("dark", v).apply() }
    fun changeCurrency(v: String) { currency = v; prefs.edit().putString("cur", v).apply() }
    fun clearAll() { viewModelScope.launch(Dispatchers.IO) { db.clearAllTables(); seed() } }
}

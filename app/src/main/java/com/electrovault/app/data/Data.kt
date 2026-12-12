package com.electrovault.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

val DefaultCats = listOf("Microcontrollers", "Sensors", "Displays", "Modules", "Motors", "Batteries",
    "Cables", "Resistors and capacitors", "Tools", "Other electronics")

@Entity(indices = [Index(value = ["name"], unique = true)])
data class Category(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity
data class Component(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val photoUri: String? = null,
    val category: String = "Other electronics",
    val quantity: Int = 1,
    val specs: String = "",
    val price: Double = 0.0,           // price per unit
    val purchaseDate: Long? = null,    // UTC millis
    val notes: String = "",
    val status: String = "WITH_ME",    // WITH_ME, LENT, BORROWED
    val person: String = "",
    val fromDate: Long? = null,
    val dueDate: Long? = null,
    val addedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    @ColumnInfo(defaultValue = "0") val minQty: Int = 0,      // low-stock alert threshold
    @ColumnInfo(defaultValue = "''") val location: String = ""
)

@Dao
interface InvDao {
    @Query("SELECT * FROM Component ORDER BY addedAt DESC") fun components(): Flow<List<Component>>
    @Query("SELECT * FROM Component") suspend fun allComponents(): List<Component>
    @Upsert suspend fun save(c: Component)
    @Insert suspend fun insertAll(list: List<Component>)
    @Delete suspend fun delete(c: Component)
    @Query("SELECT * FROM Category ORDER BY name") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM Category") suspend fun catList(): List<Category>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCategory(c: Category)
    @Delete suspend fun deleteCategory(c: Category)
    @Query("UPDATE Component SET category = :to WHERE category = :from") suspend fun moveCategory(from: String, to: String)
    @Query("SELECT COUNT(*) FROM Category") suspend fun catCount(): Int
}

@Database(entities = [Category::class, Component::class], version = 2, exportSchema = false)
abstract class Db : RoomDatabase() { abstract fun dao(): InvDao }

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Component ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Component ADD COLUMN minQty INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Component ADD COLUMN location TEXT NOT NULL DEFAULT ''")
    }
}

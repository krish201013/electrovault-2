package com.electrovault.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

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
    val price: Double = 0.0,
    val purchaseDate: Long? = null,
    val notes: String = "",
    val status: String = "WITH_ME", // WITH_ME, LENT, BORROWED
    val person: String = "",
    val fromDate: Long? = null,
    val dueDate: Long? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Dao
interface InvDao {
    @Query("SELECT * FROM Component ORDER BY addedAt DESC") fun components(): Flow<List<Component>>
    @Upsert suspend fun save(c: Component)
    @Delete suspend fun delete(c: Component)
    @Query("SELECT * FROM Category ORDER BY name") fun categories(): Flow<List<Category>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCategory(c: Category)
    @Query("SELECT COUNT(*) FROM Category") suspend fun catCount(): Int
}

@Database(entities = [Category::class, Component::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() { abstract fun dao(): InvDao }

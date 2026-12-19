package com.dayflow.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.*

@Entity
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isTask: Boolean = false, val title: String = "",
    val date: String = LocalDate.now().toString(),
    val start: String = "", val leave: String = "",
    val travel: Int = 0, val prep: Int = 15,
    val memo: String = "", val done: Boolean = false
) {
    /** 직접 입력한 출발 시각이 자동 계산보다 우선 */
    fun leaveAt(): LocalDateTime? = runCatching {
        val d = LocalDate.parse(date)
        if (leave.isNotBlank()) d.atTime(LocalTime.parse(leave))
        else d.atTime(LocalTime.parse(start)).minusMinutes(travel.toLong())
    }.getOrNull()
}

@Dao interface ItemDao {
    @Query("SELECT * FROM Item ORDER BY done, date, start") fun all(): Flow<List<Item>>
    @Query("SELECT * FROM Item WHERE done = 0") suspend fun open(): List<Item>
    @Query("SELECT * FROM Item WHERE id = :id") suspend fun get(id: Long): Item?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(item: Item): Long
    @Delete suspend fun delete(item: Item)
}

@Database(entities = [Item::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun items(): ItemDao
    companion object {
        @Volatile private var db: Db? = null
        fun dao(c: Context) = (db ?: synchronized(this) {
            db ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "dayflow").build().also { db = it }
        }).items()
    }
}

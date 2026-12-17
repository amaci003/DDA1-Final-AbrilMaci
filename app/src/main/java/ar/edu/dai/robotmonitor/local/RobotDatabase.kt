package ar.edu.dai.robotmonitor.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "robots")
data class RobotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

/**
 * Una sola fila con la última consulta exitosa. Sin ella, una tabla vacía no permitiría saber
 * si la flota está vacía de verdad o si nunca se pudo consultar.
 */
@Entity(tableName = "sincronizacion")
data class SincronizacionEntity(
    @PrimaryKey val id: Int = 0,
    val cantidad: Int,
    val sincronizadaEn: Long
)

@Dao
interface RobotDao {
    @Query("SELECT * FROM robots ORDER BY id")
    fun observarTodos(): Flow<List<RobotEntity>>

    @Query("DELETE FROM robots")
    suspend fun eliminarTodos()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarTodos(robots: List<RobotEntity>)

    @Query("SELECT * FROM sincronizacion WHERE id = 0")
    fun observarSincronizacion(): Flow<SincronizacionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarSincronizacion(sincronizacion: SincronizacionEntity)

    /** Reemplazo atómico: si algo falla se deshace todo y queda la flota anterior. */
    @Transaction
    suspend fun reemplazarTodos(robots: List<RobotEntity>, sincronizadaEn: Long) {
        eliminarTodos()
        insertarTodos(robots)
        guardarSincronizacion(
            SincronizacionEntity(cantidad = robots.size, sincronizadaEn = sincronizadaEn)
        )
    }
}

@Database(entities = [RobotEntity::class, SincronizacionEntity::class], version = 1, exportSchema = false)
abstract class RobotDatabase : RoomDatabase() {
    abstract fun robotDao(): RobotDao

    companion object {
        @Volatile private var instance: RobotDatabase? = null
        fun get(context: Context): RobotDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                RobotDatabase::class.java, "robots.db").build().also { instance = it }
        }
    }
}

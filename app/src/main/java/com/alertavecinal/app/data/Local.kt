package com.alertavecinal.app.data

import android.content.Context
import androidx.room.*
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.alertavecinal.app.domain.*
import kotlinx.coroutines.flow.map

@Entity(tableName="incidents")
data class IncidentEntity(@PrimaryKey val id: String, val authorId: String, val title: String, val description: String,
    val category: String, val latitude: Double, val longitude: Double, val status: String,
    val photo: String, val votes: Int, val createdAt: Long, val pending: Boolean)
fun IncidentEntity.toDomain() = IncidentReport(id, authorId, title, description, Category.valueOf(category), Coordinates(latitude, longitude), Status.valueOf(status), photo, votes, createdAt, pending)
fun IncidentReport.toEntity() = IncidentEntity(id, authorId, title, description, category.name, coordinates.latitude, coordinates.longitude, status.name, photo, votes, createdAt, pending)
@Dao interface IncidentDao {
    @Query("SELECT * FROM incidents ORDER BY createdAt DESC") fun observe(): kotlinx.coroutines.flow.Flow<List<IncidentEntity>>
    @Query("SELECT * FROM incidents WHERE pending = 1 AND authorId = :uid") suspend fun pending(uid: String): List<IncidentEntity>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsert(item: IncidentEntity)
    @Query("DELETE FROM incidents WHERE id = :id AND pending = 0") suspend fun deleteRemote(id: String)
}
@Database(entities=[IncidentEntity::class], version=1, exportSchema=false)
abstract class AppDatabase : RoomDatabase() { abstract fun incidents(): IncidentDao }
private val Context.store by preferencesDataStore("user_preferences")
class DataStorePreferences(private val context: Context) : PreferencesRepository {
    private val radius = intPreferencesKey("radius")
    private val categories = stringSetPreferencesKey("categories")
    private val dark = booleanPreferencesKey("dark")
    override val preferences = context.store.data.map { p ->
        UserPreferences(p[radius] ?: 5, p[categories]?.mapNotNull { n -> Category.entries.find { it.name == n } }?.toSet() ?: Category.entries.toSet(), p[dark] ?: false)
    }
    override suspend fun save(prefs: UserPreferences) { context.store.edit { p ->
        p[radius] = prefs.radiusKm.coerceIn(1,50); p[categories] = prefs.categories.map { it.name }.toSet(); p[dark] = prefs.dark
    } }
}

package com.alertavecinal.app.data

import android.content.Context
import androidx.work.*
import com.alertavecinal.app.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

// El nombre de las columnas remotas coincide con el esquema PostgreSQL.
private fun JSONObject.toEntity(): IncidentEntity = IncidentEntity(
    getString("id"), getString("author_id"), getString("title"), getString("description"),
    getString("category"), getDouble("latitude"), getDouble("longitude"), getString("status"),
    getString("photo"), getInt("votes"), getLong("created_at"), false
)
private fun IncidentEntity.toRemote(path: String) = JSONObject()
    .put("id",id).put("author_id",authorId).put("title",title).put("description",description)
    .put("category",category).put("latitude",latitude).put("longitude",longitude)
    .put("status","PENDIENTE").put("photo",path).put("votes",0).put("created_at",createdAt)

class HybridIncidentRepository(
    private val context: Context,
    private val dao: IncidentDao,
    private val auth: SupabaseAuthRepository,
    private val api: SupabaseApi
): IncidentRepository {
    private val mutex = Mutex()
    private fun uid() = requireNotNull(auth.user.value) { "Inicia sesión" }
    override fun observe() = combine(dao.observe(),auth.user) { rows, user ->
        if (user == null) emptyList() else rows.filter { !it.pending || it.authorId == user }.map { it.toDomain() }
    }
    override suspend fun create(draft: ReportDraft) {
        val user = uid()
        val file = File(draft.photo)
        require(file.isFile && file.length() in 1L..(5L*1024*1024)) { "Fotografía inválida o superior a 5 MB" }
        dao.upsert(IncidentReport(UUID.randomUUID().toString(), user, draft.title, draft.description,
            draft.category, draft.coordinates, photo=draft.photo, createdAt=System.currentTimeMillis(), pending=true).toEntity())
        scheduleSync()
    }
    fun scheduleSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("supabase_upload", ExistingWorkPolicy.KEEP, request)
    }
    private suspend fun remoteById(user: String, id: String): IncidentEntity? {
        val rows = JSONArray(auth.authorized(user) { token ->
            api.json("GET", "/rest/v1/incidents?id=eq.${UUID.fromString(id)}&select=*", token)
        })
        return if (rows.length()==0) null else rows.getJSONObject(0).toEntity()
    }
    suspend fun uploadPending() = mutex.withLock {
        val user = auth.user.value ?: return@withLock
        for (row in dao.pending(user)) {
            check(auth.user.value == user) { "La sesión cambió" }
            val existing = remoteById(user,row.id)
            if (existing != null) {
                check(existing.authorId == user) { "El reporte pertenece a otro usuario" }
                dao.upsert(existing)
                keepLocalPhoto(user,existing.photo,row.photo)
                continue
            }
            val path = "$user/${row.id}.jpg"
            val bytes = withContext(Dispatchers.IO) {
                val file = File(row.photo)
                require(file.isFile && file.length() in 1L..(5L*1024*1024)) { "No se encontró una fotografía válida" }
                file.readBytes()
            }
            auth.authorized(user) { token ->
                api.request("POST", "/storage/v1/object/evidence/$path", token, bytes,
                    "image/jpeg", mapOf("x-upsert" to "true"))
            }
            // Si se perdió la respuesta de una escritura anterior, no reiniciar votos ni estado.
            try {
                auth.authorized(user) { token ->
                    api.json("POST", "/rest/v1/incidents", token, row.toRemote(path), mapOf("Prefer" to "return=minimal"))
                }
            } catch (e: ApiException) { if (e.status != 409) throw e }
            val confirmed = requireNotNull(remoteById(user,row.id)) { "No se confirmó la escritura remota" }
            check(confirmed.authorId == user) { "El reporte pertenece a otro usuario" }
            dao.upsert(confirmed)
            keepLocalPhoto(user,confirmed.photo,row.photo)
        }
    }
    override suspend fun syncNearby(center: Coordinates, radiusKm: Int) {
        val user = uid()
        if (dao.pending(user).isNotEmpty()) scheduleSync()
        mutex.withLock {
            val delta = radiusKm / 110.5
            val min = (center.latitude-delta).coerceAtLeast(-90.0)
            val max = (center.latitude+delta).coerceAtMost(90.0)
            val limit = 200
            var offset = 0
            while (true) {
                val rows = JSONArray(auth.authorized(user) { token ->
                    api.json("GET", "/rest/v1/incidents?select=*&latitude=gte.$min&latitude=lte.$max&order=id.asc&limit=$limit&offset=$offset", token)
                })
                for (i in 0 until rows.length()) dao.upsert(rows.getJSONObject(i).toEntity())
                if (rows.length() < limit) break
                offset += limit
            }
        }
    }
    override suspend fun vote(id: String) {
        val user = uid()
        mutex.withLock {
            val result = auth.authorized(user) { token ->
                api.json("POST", "/rest/v1/rpc/confirm_incident", token, JSONObject().put("p_incident_id",UUID.fromString(id).toString()))
            }
            remoteById(user,id)?.let { dao.upsert(it) }
            check(result.trim()=="true") { "Ya confirmaste este reporte" }
        }
    }
    override suspend fun changeStatus(id: String, status: Status) {
        val user = uid()
        mutex.withLock {
            val rows = JSONArray(auth.authorized(user) { token ->
                api.json("PATCH", "/rest/v1/incidents?id=eq.${UUID.fromString(id)}&author_id=eq.$user", token,
                    JSONObject().put("status",status.name), mapOf("Prefer" to "return=representation"))
            })
            check(rows.length()==1) { "Solo el autor puede actualizar el reporte" }
            dao.upsert(rows.getJSONObject(0).toEntity())
        }
    }
    private fun cacheFile(user: String, path: String): File {
        val parts = path.split('/')
        require(parts.size==2 && parts[1].endsWith(".jpg")) { "Ruta de fotografía inválida" }
        val owner = UUID.fromString(parts[0]).toString()
        val report = UUID.fromString(parts[1].removeSuffix(".jpg")).toString()
        require(path == "$owner/$report.jpg") { "Ruta de fotografía inválida" }
        return File(context.cacheDir, "supabase_photos/${UUID.fromString(user)}/$owner/$report.jpg")
    }
    private suspend fun keepLocalPhoto(user: String, path: String, source: String) = withContext(Dispatchers.IO) {
        // La copia caché es opcional; no invalida una sincronización ya confirmada.
        runCatching {
            val file = File(source)
            if (file.isFile) {
                val dest = cacheFile(user,path)
                dest.parentFile?.mkdirs()
                file.copyTo(dest,overwrite=true)
                file.delete()
            }
        }
        Unit
    }
    suspend fun photoFile(path: String, user: String): File {
        check(auth.user.value == user) { "Inicia sesión" }
        return withContext(Dispatchers.IO) {
            val dest = cacheFile(user,path)
            if (!dest.isFile || dest.length()==0L) {
                val bytes = auth.authorized(user) { token ->
                    api.request("GET", "/storage/v1/object/authenticated/evidence/$path", token)
                }
                require(bytes.isNotEmpty() && bytes.size <= 5*1024*1024) { "Fotografía inválida" }
                dest.parentFile?.mkdirs()
                val temp = File.createTempFile("photo_", ".tmp", dest.parentFile)
                try { temp.writeBytes(bytes); if (!temp.renameTo(dest)) temp.copyTo(dest,overwrite=true) }
                finally { temp.delete() }
            }
            check(auth.user.value == user) { "La sesión cambió" }
            dest
        }
    }
}

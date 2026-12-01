package com.alertavecinal.app.data

import android.content.Context
import android.net.Uri
import androidx.work.*
import com.alertavecinal.app.domain.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import kotlin.math.*

data class IncidentDto(val id: String = "", val authorId: String = "", val title: String = "", val description: String = "", val category: String = "OTRO", val latitude: Double = 0.0, val longitude: Double = 0.0, val status: String = "PENDIENTE", val photo: String = "", val votes: Int = 0, val createdAt: Long = 0) {
    fun toDomain() = IncidentReport(id, authorId, title, description, Category.valueOf(category), Coordinates(latitude,longitude), Status.valueOf(status), photo, votes, createdAt)
}
class FirebaseAuthRepository(private val auth: FirebaseAuth): AuthRepository {
    override val user = callbackFlow { val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }; auth.addAuthStateListener(l); awaitClose { auth.removeAuthStateListener(l) } }.distinctUntilChanged()
    override suspend fun signIn(email: String,password: String) { auth.signInWithEmailAndPassword(email,password).await() }
    override suspend fun signUp(email: String,password: String) { auth.createUserWithEmailAndPassword(email,password).await() }
    override fun signOut() { auth.signOut() }
}
class HybridIncidentRepository(private val context: Context, private val dao: IncidentDao, private val auth: FirebaseAuth, private val db: FirebaseFirestore, private val storage: FirebaseStorage): IncidentRepository {
    private val mutex = Mutex()
    private val reports = db.collection("incidents")
    override fun observe() = combine(dao.observe(), FirebaseAuthRepository(auth).user) { rows, uid -> if (uid == null) emptyList() else rows.filter { !it.pending || it.authorId == uid }.map { it.toDomain() } }
    override suspend fun create(draft: ReportDraft) {
        val uid = requireNotNull(auth.currentUser?.uid) { "Inicia sesión" }
        val id = UUID.randomUUID().toString()
        dao.upsert(IncidentReport(id,uid,draft.title,draft.description,draft.category,draft.coordinates,photo=draft.photo,createdAt=System.currentTimeMillis(),pending=true).toEntity())
        scheduleSync()
    }
    fun scheduleSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueue(request)
    }
    suspend fun uploadPending() = mutex.withLock {
        val uid = auth.currentUser?.uid ?: return@withLock
        for (row in dao.pending(uid)) {
            val ref = reports.document(row.id)
            // A retry after a successful cloud commit must not reset votes or status.
            val existing = ref.get(com.google.firebase.firestore.Source.SERVER).await()
            if (existing.exists()) {
                existing.toObject(IncidentDto::class.java)?.let { dao.upsert(it.toDomain().toEntity()) }
                File(row.photo).delete(); continue
            }
            val photoRef = storage.reference.child("evidence/$uid/${row.id}.jpg")
            photoRef.putFile(Uri.fromFile(File(row.photo)), com.google.firebase.storage.StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
            val url = photoRef.downloadUrl.await().toString()
            val dto = IncidentDto(row.id,uid,row.title,row.description,row.category,row.latitude,row.longitude,row.status,url,0,row.createdAt)
            ref.set(dto).await()
            dao.upsert(dto.toDomain().toEntity())
            File(row.photo).delete()
        }
    }
    override suspend fun syncNearby(center: Coordinates, radiusKm: Int) {
        scheduleSync()
        val delta = radiusKm / 110.5
        val query = reports.whereGreaterThanOrEqualTo("latitude", (center.latitude-delta).coerceAtLeast(-90.0)).whereLessThanOrEqualTo("latitude", (center.latitude+delta).coerceAtMost(90.0))
        callbackFlow {
            val registration = query.addSnapshotListener { snap, err -> if (err != null) close(err) else if (snap != null) trySend(snap) }
            awaitClose { registration.remove() }
        }.collect { snap ->
            for (change in snap.documentChanges) {
                if (change.type == DocumentChange.Type.REMOVED) dao.deleteRemote(change.document.id)
                else change.document.toObject(IncidentDto::class.java).let { dao.upsert(it.toDomain().toEntity()) }
            }
        }
    }
    override suspend fun vote(id: String) {
        val uid = requireNotNull(auth.currentUser?.uid)
        val report = reports.document(id); val vote = report.collection("votes").document(uid)
        db.runTransaction { tx ->
            val voted = tx.get(vote).exists(); val snap = tx.get(report)
            check(snap.exists()) { "Reporte inexistente" }; check(!voted) { "Ya confirmaste este reporte" }
            tx.set(vote, mapOf("uid" to uid)); tx.update(report,"votes",FieldValue.increment(1)); Unit
        }.await()
    }
    override suspend fun changeStatus(id: String, status: Status) { reports.document(id).update("status",status.name).await() }
}

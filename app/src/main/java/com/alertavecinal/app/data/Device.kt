package com.alertavecinal.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alertavecinal.app.domain.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.util.UUID
class GpsTracker(private val context: Context): LocationTracker {
    private val client = LocationServices.getFusedLocationProviderClient(context)
    @SuppressLint("MissingPermission") override suspend fun current(): Coordinates {
        val token = CancellationTokenSource()
        val loc = try { client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token).await() } finally { token.cancel() }
        requireNotNull(loc) { "No se obtuvo ubicación. Activa el GPS." }
        return Coordinates(loc.latitude,loc.longitude)
    }
}
suspend fun compressPhoto(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds=true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
    require(options.outWidth > 0 && options.outHeight > 0) { "Imagen inválida" }
    var sample=1; while (maxOf(options.outWidth,options.outHeight)/sample > 1600) sample*=2
    val bitmap = requireNotNull(context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize=sample }) })
    val file = File(context.filesDir,"evidence/${UUID.randomUUID()}.jpg"); file.parentFile?.mkdirs()
    try { file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG,75,it)) } } finally { bitmap.recycle() }
    file.absolutePath
}
class SyncWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params), KoinComponent {
    private val repo: HybridIncidentRepository by inject()
    override suspend fun doWork(): Result = try { repo.uploadPending(); Result.success() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.retry() }
}

package com.example.notilogger

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

private const val NOTIFICATION_SYNC_WORK_NAME = "notification-cloud-sync"

object NotificationSyncScheduler {
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            NOTIFICATION_SYNC_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }
}

class NotificationSyncWorker(
    context: Context,
    parameters: WorkerParameters
) : Worker(context, parameters) {
    override fun doWork(): Result {
        return try {
            val pendingNotifications = NotificationRepository.getPendingNotifications(applicationContext)
            if (pendingNotifications.isEmpty()) return Result.success()

            val firebaseApp = FirebaseApp.initializeApp(applicationContext)
            if (firebaseApp == null) {
                Log.e(TAG, "Firebase is not configured; add app/google-services.json to enable cloud sync.")
                return Result.failure()
            }

            val auth = FirebaseAuth.getInstance(firebaseApp)
            if (auth.currentUser == null) {
                Tasks.await(auth.signInAnonymously())
            }

            val userId = auth.currentUser?.uid
                ?: throw IllegalStateException("Anonymous Firebase sign-in completed without a user.")
            val firestore = FirebaseFirestore.getInstance(firebaseApp)
                .collection("users")
                .document(userId)

            pendingNotifications.forEach { pending ->
                val notification = pending.notification
                val appNameDocumentId = Uri.encode(notification.appName)
                val document = mapOf(
                    "appName" to notification.appName,
                    "senderTitle" to notification.senderTitle,
                    "content" to notification.content,
                    "fullContent" to notification.fullContent,
                    "timestamp" to Timestamp(Date(notification.timestamp)),
                    "syncedAt" to FieldValue.serverTimestamp()
                )
                val collection = firestore
                    .collection("appName")
                    .document(appNameDocumentId)
                    .collection("notifications")
                Tasks.await(collection.document(pending.id).set(document))
                NotificationRepository.markSynced(applicationContext, pending.id)
            }

            Result.success()
        } catch (exception: Exception) {
            Log.e(TAG, "Notification cloud sync failed; WorkManager will retry.", exception)
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "NotificationSync"
    }
}

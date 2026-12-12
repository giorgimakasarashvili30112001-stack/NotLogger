package com.example.notilogger

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import java.util.concurrent.Executors

object NotificationCloudSync {
    private val executor = Executors.newSingleThreadExecutor()

    fun syncPendingOnNotification(context: Context) {
        val appContext = context.applicationContext
        executor.execute {
            try {
                if (!hasValidatedInternet(appContext)) return@execute

                val pendingNotifications = NotificationRepository.getPendingNotifications(appContext)
                if (pendingNotifications.isEmpty()) return@execute

                val firebaseApp = FirebaseApp.initializeApp(appContext)
                if (firebaseApp == null) {
                    Log.e(TAG, "Firebase is not configured; add app/google-services.json to enable cloud sync.")
                    return@execute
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
                    val appCollection = firestore.collection(appNameDocumentId)
                    Tasks.await(appCollection.document(notification.timestamp.toString()).set(document))
                    NotificationRepository.markSynced(appContext, pending.id)
                }
            } catch (exception: Exception) {
                Log.e(TAG, "Notification cloud sync failed; pending notifications will remain until the next notification.", exception)
            }
        }
    }

    private fun hasValidatedInternet(context: Context): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private const val TAG = "NotificationSync"
}

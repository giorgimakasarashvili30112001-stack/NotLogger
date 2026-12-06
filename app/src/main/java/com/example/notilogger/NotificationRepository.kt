package com.example.notilogger

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class PendingNotification(
    val id: String,
    val notification: NotificationEntry
)

object NotificationRepository {
    private const val PENDING_NOTIFICATIONS_KEY = "pending_notifications"
    private val lock = Any()
    private val gson = Gson()
    private val notificationsType = object : TypeToken<MutableList<NotificationEntry>>() {}.type
    private val pendingType = object : TypeToken<MutableList<PendingNotification>>() {}.type

    fun saveNotification(context: Context, notification: NotificationEntry) {
        val preferences = context.getSharedPreferences(PREF_KEY_NOTIFICATIONS, Context.MODE_PRIVATE)
        synchronized(lock) {
            val notifications = preferences.getString(PREF_KEY_NOTIFICATIONS, null)
                ?.let { gson.fromJson<MutableList<NotificationEntry>>(it, notificationsType) }
                ?: mutableListOf()
            val pending = preferences.getString(PENDING_NOTIFICATIONS_KEY, null)
                ?.let { gson.fromJson<MutableList<PendingNotification>>(it, pendingType) }
                ?: mutableListOf()

            notifications.add(0, notification)
            pending.add(PendingNotification(UUID.randomUUID().toString(), notification))

            preferences.edit {
                putString(PREF_KEY_NOTIFICATIONS, gson.toJson(notifications))
                putString(PENDING_NOTIFICATIONS_KEY, gson.toJson(pending))
            }
        }
    }

    fun getNotifications(context: Context): List<NotificationEntry> {
        val preferences = context.getSharedPreferences(PREF_KEY_NOTIFICATIONS, Context.MODE_PRIVATE)
        val json = preferences.getString(PREF_KEY_NOTIFICATIONS, null) ?: return emptyList()
        return gson.fromJson(json, notificationsType)
    }

    fun getPendingNotifications(context: Context): List<PendingNotification> {
        val preferences = context.getSharedPreferences(PREF_KEY_NOTIFICATIONS, Context.MODE_PRIVATE)
        val json = preferences.getString(PENDING_NOTIFICATIONS_KEY, null) ?: return emptyList()
        return gson.fromJson(json, pendingType)
    }

    fun markSynced(context: Context, id: String) {
        val preferences = context.getSharedPreferences(PREF_KEY_NOTIFICATIONS, Context.MODE_PRIVATE)
        synchronized(lock) {
            val pending = preferences.getString(PENDING_NOTIFICATIONS_KEY, null)
                ?.let { gson.fromJson<MutableList<PendingNotification>>(it, pendingType) }
                ?: return
            pending.removeAll { it.id == id }
            preferences.edit {
                putString(PENDING_NOTIFICATIONS_KEY, gson.toJson(pending))
            }
        }
    }
}

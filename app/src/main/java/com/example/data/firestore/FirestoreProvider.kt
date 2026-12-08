package com.example.data.firestore

import android.annotation.SuppressLint
import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Centralized, thread-safe provider for the named Firestore database instance
 * configured with a 100 MB persistent local SQLite cache so previously loaded
 * audit data renders immediately on cold app launch while syncing deltas in the background.
 */
object FirebaseBootstrapFlags {
    val authWarmedUp = AtomicBoolean(false)
    val firestoreWarmedUp = AtomicBoolean(false)
}

object FirestoreProvider {
    private const val CACHE_SIZE_BYTES = 100L * 1024L * 1024L
    private val settingsApplied = AtomicBoolean(false)

    @SuppressLint("StaticFieldLeak")
    @Volatile
    private var cachedInstance: FirebaseFirestore? = null

    fun isWarmedUp(): Boolean = cachedInstance != null

    fun getInstance(context: Context): FirebaseFirestore {
        cachedInstance?.let { return it }
        synchronized(this) {
            cachedInstance?.let { return it }
            val appContext = context.applicationContext
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            if (settingsApplied.compareAndSet(false, true)) {
                runCatching {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(CACHE_SIZE_BYTES)
                                .build()
                        )
                        .build()
                    db.firestoreSettings = settings
                }
            }
            cachedInstance = db
            return db
        }
    }
}

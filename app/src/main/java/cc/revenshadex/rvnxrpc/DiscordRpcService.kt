package cc.revenshadex.rvnxrpc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder

class DiscordRpcService : Service() {
    companion object {
        const val ACTION_START = "cc.revenshadex.rvnxrpc.START_RPC"
        const val ACTION_STOP = "cc.revenshadex.rvnxrpc.STOP_RPC"
        const val EXTRA_APP_ID = "application_id"
        const val EXTRA_NAME = "activity_name"
        const val EXTRA_DETAILS = "activity_details"
        const val EXTRA_STATE = "activity_state"
        const val EXTRA_START_MS = "start_timestamp_ms"
        const val EXTRA_LARGE_IMAGE = "large_image"
        const val EXTRA_LARGE_TEXT = "large_text"
        const val EXTRA_SMALL_IMAGE = "small_image"
        const val EXTRA_SMALL_TEXT = "small_text"
        const val EXTRA_DETAILS_URL = "details_url"
        const val EXTRA_STATE_URL = "state_url"
        const val EXTRA_LARGE_URL = "large_url"
        const val EXTRA_SMALL_URL = "small_url"
        const val EXTRA_BUTTON1_LABEL = "button1_label"
        const val EXTRA_BUTTON1_URL = "button1_url"
        const val EXTRA_BUTTON2_LABEL = "button2_label"
        const val EXTRA_BUTTON2_URL = "button2_url"
        const val EXTRA_PRESENCE_STATUS = "presence_status"
        const val ACTION_PRESENCE_STATUS = "cc.revenshadex.rvnxrpc.PRESENCE_STATUS"
        const val EXTRA_STATUS_RESULT = "presence_status_result"
        const val ACTION_STATUS = "cc.revenshadex.rvnxrpc.RPC_STATUS"
        const val EXTRA_STATUS = "rpc_status"
        private const val CHANNEL_ID = "rvnx_rpc_status"
        private const val NOTIFICATION_ID = 4711
        private const val PREFS = "rvnx_rpc_state"
        private const val KEY_ACTIVE = "service_active"
        private val persistedKeys = listOf(
            EXTRA_APP_ID, EXTRA_NAME, EXTRA_DETAILS, EXTRA_STATE, EXTRA_START_MS,
            EXTRA_LARGE_IMAGE, EXTRA_LARGE_TEXT, EXTRA_SMALL_IMAGE, EXTRA_SMALL_TEXT,
            EXTRA_DETAILS_URL, EXTRA_STATE_URL, EXTRA_LARGE_URL, EXTRA_SMALL_URL,
            EXTRA_BUTTON1_LABEL, EXTRA_BUTTON1_URL, EXTRA_BUTTON2_LABEL,
            EXTRA_BUTTON2_URL, EXTRA_PRESENCE_STATUS
        )
    }

    private var workerThread: HandlerThread? = null
    private var worker: Handler? = null
    @Volatile private var active = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopRpc()
            ACTION_START -> startRpc(intent, startId, persist = true)
            null -> {
                val restored = restoreIntent()
                if (restored != null) startRpc(restored, startId, persist = false)
                else stopSelf(startId)
            }
            else -> stopSelf(startId)
        }
        // Android can recreate this foreground service after reclaiming the process.
        return if (active) START_STICKY else START_NOT_STICKY
    }

    private fun startRpc(intent: Intent, startId: Int, persist: Boolean) {
        if (active) return

        if (persist) persistIntent(intent)
        val appId = intent.getLongExtra(EXTRA_APP_ID, 0L)
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val details = intent.getStringExtra(EXTRA_DETAILS)
        val state = intent.getStringExtra(EXTRA_STATE)
        val startMs = intent.getLongExtra(EXTRA_START_MS, System.currentTimeMillis())
        val largeImage = intent.getStringExtra(EXTRA_LARGE_IMAGE)
        val largeText = intent.getStringExtra(EXTRA_LARGE_TEXT)
        val smallImage = intent.getStringExtra(EXTRA_SMALL_IMAGE)
        val smallText = intent.getStringExtra(EXTRA_SMALL_TEXT)
        val detailsUrl = intent.getStringExtra(EXTRA_DETAILS_URL)
        val stateUrl = intent.getStringExtra(EXTRA_STATE_URL)
        val largeUrl = intent.getStringExtra(EXTRA_LARGE_URL)
        val smallUrl = intent.getStringExtra(EXTRA_SMALL_URL)
        val button1Label = intent.getStringExtra(EXTRA_BUTTON1_LABEL)
        val button1Url = intent.getStringExtra(EXTRA_BUTTON1_URL)
        val button2Label = intent.getStringExtra(EXTRA_BUTTON2_LABEL)
        val button2Url = intent.getStringExtra(EXTRA_BUTTON2_URL)
        val presenceStatus = intent.getIntExtra(EXTRA_PRESENCE_STATUS, 0)

        active = true
        sendStatus("STARTING")
        startForeground(NOTIFICATION_ID, notification("Connecting to Discord…"))
        workerThread = HandlerThread("RVNX-Discord-RPC").also { it.start() }
        worker = Handler(workerThread!!.looper)

        DiscordNative.statusListener = { success, message ->
            sendBroadcast(Intent(ACTION_PRESENCE_STATUS).setPackage(packageName)
                .putExtra(EXTRA_STATUS_RESULT, if (success) "OK" else message))
        }
        DiscordNative.resultListener = { success, message ->
            val status = if (success) "SDK WORKING" else "SDK ERROR"
            val diagnostic = "$status | $message"
            sendStatus(diagnostic)
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, notification(diagnostic))
        }

        worker?.post {
            android.util.Log.i("RVNXDiscord", "RPC start app_id=$appId large_image=${largeImage ?: "<none>"} small_image=${smallImage ?: "<none>"}")
            val initialized = runCatching { DiscordNative.nativeInitialize(appId) }.getOrDefault(false)
            if (!initialized) {
                val diagnostic = "Discord RPC initialization failed | app_id=$appId"
                android.util.Log.e("RVNXDiscord", diagnostic)
                sendStatus(diagnostic)
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, notification(diagnostic))
                worker?.postDelayed({ stopRpc() }, 1200)
                return@post
            }

            runCatching { DiscordNative.nativeSetOnlineStatus(presenceStatus) }
            runCatching {
                DiscordNative.nativeUpdatePresence(
                    name, details, state, startMs,
                    largeImage, largeText, smallImage, smallText,
                    detailsUrl, stateUrl, largeUrl, smallUrl,
                    button1Label, button1Url, button2Label, button2Url
                )
            }.onFailure {
                val diagnostic = "Presence update threw: ${it.message ?: "unknown error"}"
                android.util.Log.e("RVNXDiscord", diagnostic, it)
                sendStatus(diagnostic)
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, notification(diagnostic))
            }
            pumpCallbacks()
        }
    }

    private fun persistIntent(intent: Intent) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val editor = prefs.edit().putBoolean(KEY_ACTIVE, true)
        for (key in persistedKeys) {
            when (val value = intent.extras?.get(key)) {
                is String -> editor.putString(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putInt(key, value)
                else -> editor.remove(key)
            }
        }
        editor.apply()
    }

    private fun restoreIntent(): Intent? {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val appId = prefs.getLong(EXTRA_APP_ID, 0L)
        val name = prefs.getString(EXTRA_NAME, null) ?: return null
        if (appId <= 0L || name.isBlank()) return null
        return Intent(this, DiscordRpcService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_APP_ID, appId)
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_DETAILS, prefs.getString(EXTRA_DETAILS, null))
            putExtra(EXTRA_STATE, prefs.getString(EXTRA_STATE, null))
            putExtra(EXTRA_START_MS, prefs.getLong(EXTRA_START_MS, System.currentTimeMillis()))
            putExtra(EXTRA_LARGE_IMAGE, prefs.getString(EXTRA_LARGE_IMAGE, null))
            putExtra(EXTRA_LARGE_TEXT, prefs.getString(EXTRA_LARGE_TEXT, null))
            putExtra(EXTRA_SMALL_IMAGE, prefs.getString(EXTRA_SMALL_IMAGE, null))
            putExtra(EXTRA_SMALL_TEXT, prefs.getString(EXTRA_SMALL_TEXT, null))
            putExtra(EXTRA_DETAILS_URL, prefs.getString(EXTRA_DETAILS_URL, null))
            putExtra(EXTRA_STATE_URL, prefs.getString(EXTRA_STATE_URL, null))
            putExtra(EXTRA_LARGE_URL, prefs.getString(EXTRA_LARGE_URL, null))
            putExtra(EXTRA_SMALL_URL, prefs.getString(EXTRA_SMALL_URL, null))
            putExtra(EXTRA_BUTTON1_LABEL, prefs.getString(EXTRA_BUTTON1_LABEL, null))
            putExtra(EXTRA_BUTTON1_URL, prefs.getString(EXTRA_BUTTON1_URL, null))
            putExtra(EXTRA_BUTTON2_LABEL, prefs.getString(EXTRA_BUTTON2_LABEL, null))
            putExtra(EXTRA_BUTTON2_URL, prefs.getString(EXTRA_BUTTON2_URL, null))
            putExtra(EXTRA_PRESENCE_STATUS, prefs.getInt(EXTRA_PRESENCE_STATUS, 0))
        }
    }

    private fun pumpCallbacks() {
        if (!active) return
        worker?.post {
            if (!active) return@post
            runCatching { DiscordNative.nativeRunCallbacks() }
            worker?.postDelayed({ pumpCallbacks() }, 250)
        }
    }

    private fun stopRpc() {
        active = false
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, false).remove("status").apply()
        val handler = worker
        if (handler == null) {
            sendStatus("STOPPED")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        handler.removeCallbacksAndMessages(null)
        handler.post {
            runCatching { DiscordNative.nativeClearPresence() }
            runCatching { DiscordNative.nativeRunCallbacks() }
            runCatching { DiscordNative.nativeShutdown() }
            DiscordNative.resultListener = null
            DiscordNative.statusListener = null
            sendStatus("STOPPED")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        active = false
        DiscordNative.resultListener = null
        DiscordNative.statusListener = null
        workerThread?.quitSafely()
        workerThread = null
        worker = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun sendStatus(value: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("status", value).apply()
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, value))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Discord Rich Presence", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Shows whether RVNX RPC is publishing an activity." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("RVNX RPC")
                .setContentText(message)
                .setContentIntent(openApp)
                .setOngoing(active)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("RVNX RPC")
                .setContentText(message)
                .setContentIntent(openApp)
                .setOngoing(active)
                .build()
        }
    }
}

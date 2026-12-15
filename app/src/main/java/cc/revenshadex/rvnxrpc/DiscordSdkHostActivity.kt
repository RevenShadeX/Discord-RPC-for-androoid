package cc.revenshadex.rvnxrpc

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context

/**
 * Keeps Discord's SDK engine context attached to the application process,
 * rather than to the screen that the user closes.
 *
 * install() must be called on the main thread before nativeInitialize().
 */
@SuppressLint("Registered")
internal class DiscordSdkHostActivity private constructor(appContext: Context) : Activity() {
    init {
        attachBaseContext(appContext)
    }

    companion object {
        @Volatile
        private var installed = false

        fun install(context: Context) {
            if (installed) return
            val host = DiscordSdkHostActivity(context.applicationContext)
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, host)
            installed = true
        }
    }
}

package cc.revenshadex.rvnxrpc

/**
 * Small JNI boundary for Discord Social SDK's Android RPC transport.
 *
 * The native library is built only when app/libs/discord_partner_sdk.aar is supplied.
 * This class never handles Discord passwords, passkeys, or user tokens.
 */
internal object DiscordNative {
    private const val OP_UPDATE_PRESENCE = 1
    private const val OP_SET_STATUS = 2

    val isAvailable: Boolean = try {
        System.loadLibrary("rvnxdiscord")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    @Volatile
    var resultListener: ((Boolean, String) -> Unit)? = null

    @Volatile
    var statusListener: ((Boolean, String) -> Unit)? = null

    external fun nativeInitialize(applicationId: Long): Boolean
    external fun nativeUpdatePresence(
        name: String,
        details: String?,
        state: String?,
        startTimestampMs: Long,
        largeImage: String?,
        largeText: String?,
        smallImage: String?,
        smallText: String?,
        detailsUrl: String?,
        stateUrl: String?,
        largeUrl: String?,
        smallUrl: String?,
        button1Label: String?,
        button1Url: String?,
        button2Label: String?,
        button2Url: String?
    )
    external fun nativeSetOnlineStatus(status: Int)
    external fun nativeRunCallbacks()
    external fun nativeClearPresence()
    external fun nativeShutdown()

    @JvmStatic
    fun onNativeResult(operation: Int, success: Boolean, message: String?) {
        when (operation) {
            OP_UPDATE_PRESENCE -> resultListener?.invoke(success, message.orEmpty())
            OP_SET_STATUS -> statusListener?.invoke(success, message.orEmpty())
        }
    }
}

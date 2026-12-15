package cc.revenshadex.rvnxrpc

import android.content.Context
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

internal object DiscordAssetsRepository {
    fun fetch(context: Context, applicationId: String): Result<List<String>> = runCatching {
        val connection = URL("https://discord.com/api/v10/oauth2/applications/$applicationId/assets?nocache=true")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "RVNX-RPC-Android")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Discord asset request failed (HTTP $code). Check the Application ID.")
            }
            val array = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            val names = linkedSetOf<String>()
            for (i in 0 until array.length()) {
                val name = array.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotEmpty()) names.add(name.lowercase())
            }
            val result = names.toList().sorted()
            context.getSharedPreferences("rvnx_rpc_assets", Context.MODE_PRIVATE)
                .edit().putString(applicationId, result.joinToString("\n")).apply()
            result
        } finally {
            connection.disconnect()
        }
    }
}

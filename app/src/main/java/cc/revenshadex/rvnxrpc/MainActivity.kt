package cc.revenshadex.rvnxrpc

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class MainActivity : Activity() {
    private val backgroundColor = Color.rgb(8, 8, 10)
    private val panelColor = Color.rgb(25, 19, 25)
    private val accentColor = Color.rgb(174, 24, 67)
    private val mutedColor = Color.rgb(177, 164, 177)
    private val whiteColor = Color.WHITE

    private val fields = linkedMapOf<String, EditText>()
    private val timeButtons = linkedMapOf<String, Button>()
    private lateinit var statusText: TextView
    private lateinit var playingPanel: LinearLayout
    private lateinit var streamingPanel: LinearLayout
    private lateinit var typeSpinner: Spinner
    private lateinit var presetSlotSpinner: Spinner
    private lateinit var presetNameInput: EditText
    private lateinit var presenceSpinner: Spinner
    private var sdkHostReady = false
    private val presenceStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val result = intent?.getStringExtra(DiscordRpcService.EXTRA_STATUS_RESULT).orEmpty()
            if (result.isNotBlank() && result != "OK") {
                Toast.makeText(this@MainActivity, "Discord status could not be changed: $result", Toast.LENGTH_LONG).show()
            }
        }
    }
    private val rpcStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            statusText.text = intent?.getStringExtra(DiscordRpcService.EXTRA_STATUS) ?: "STOPPED"
        }
    }

    override fun onResume() {
        super.onResume()
        // Discord's Android SDK must be attached to a real, resumed Activity.
        sdkHostReady = bindDiscordSdkHost()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(rpcStatusReceiver, IntentFilter(DiscordRpcService.ACTION_STATUS), Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(presenceStatusReceiver, IntentFilter(DiscordRpcService.ACTION_PRESENCE_STATUS), Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(rpcStatusReceiver, IntentFilter(DiscordRpcService.ACTION_STATUS))
            registerReceiver(presenceStatusReceiver, IntentFilter(DiscordRpcService.ACTION_PRESENCE_STATUS))
        }
    }

    override fun onPause() {
        runCatching { unregisterReceiver(rpcStatusReceiver) }
        runCatching { unregisterReceiver(presenceStatusReceiver) }
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bind the real Android Activity before the native SDK is initialized.
        sdkHostReady = bindDiscordSdkHost()

        val scroll = ScrollView(this).apply { setBackgroundColor(backgroundColor) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(30))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("RVNX", 12f, Color.rgb(226, 91, 132), true))
        root.addView(label("RPC CONTROL", 30f, whiteColor, true))
        root.addView(label("DISCORD ACTIVITY CONTROLLER", 11f, mutedColor, true).apply {
            setPadding(0, dp(4), 0, dp(20))
        })

        val statusPanel = panel()
        statusPanel.addView(label("CONNECTION / BUILD STATUS", 11f, mutedColor, true))
        val savedRpcStatus = getSharedPreferences("rvnx_rpc_state", MODE_PRIVATE)
            .getString("status", null)
        statusText = label(
            if (!DiscordNative.isAvailable) "SDK MISSING"
            else if (!sdkHostReady) "SDK ERROR"
            else savedRpcStatus ?: "STOPPED",
            14f, Color.rgb(255, 190, 90), true
        )
        statusPanel.addView(statusText)
        statusPanel.addView(label("DISCORD ONLINE STATUS", 11f, mutedColor, true))
        presenceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Online", "Idle", "Do Not Disturb (Busy)", "Invisible"))
            setSelection(getSharedPreferences("rvnx_rpc_state", MODE_PRIVATE).getInt("presence_status", 0).coerceIn(0, 3))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    getSharedPreferences("rvnx_rpc_state", MODE_PRIVATE).edit().putInt("presence_status", position).apply()
                }
            }
        }
        statusPanel.addView(presenceSpinner, marginParams(bottom = 4))
        root.addView(statusPanel, marginParams(bottom = 12))

        root.addView(actionButton("OPEN DISCORD WEB SESSION") {
            startActivity(Intent(this, DiscordBrowserActivity::class.java))
        }, marginParams(bottom = 18))

        root.addView(label("ACTIVITY MODE", 12f, mutedColor, true))
        typeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Playing", "Streaming (compatibility dependent)")
            )
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    playingPanel.visibility = if (position == 0) View.VISIBLE else View.GONE
                    streamingPanel.visibility = if (position == 1) View.VISIBLE else View.GONE
                    loadPreset(if (position == 0) "playing" else "streaming")
                }
            }
        }
        root.addView(typeSpinner, marginParams(bottom = 16))

        val presetPanel = panel()
        presetPanel.addView(label("PRESET LIBRARY", 12f, Color.rgb(226, 91, 132), true))
        presetPanel.addView(label("5 slots per activity mode · saved only on this device", 12f, mutedColor, false))
        presetSlotSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                (1..5).map { "PRESET SLOT 0$it" })
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (::presetNameInput.isInitialized) loadPreset(selectedMode())
                }
            }
        }
        presetPanel.addView(presetSlotSpinner, marginParams(bottom = 8))
        presetNameInput = EditText(this).apply {
            hint = "Preset name (e.g. Working, Gaming, Live)"
            setHintTextColor(mutedColor)
            setTextColor(whiteColor)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedFill(Color.rgb(35, 27, 36), 12, Color.rgb(72, 48, 63))
        }
        presetPanel.addView(presetNameInput, marginParams(bottom = 10))
        val presetActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presetActions.addView(actionButton("SAVE") {
            savePreset(selectedMode())
            Toast.makeText(this, "Preset saved in slot " + (presetSlotSpinner.selectedItemPosition + 1) + ".", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(5) })
        presetActions.addView(actionButton("LOAD") {
            loadPreset(selectedMode())
            Toast.makeText(this, "Preset loaded.", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
        presetActions.addView(actionButton("DELETE") {
            deletePreset(selectedMode())
            Toast.makeText(this, "Preset slot cleared.", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5) })
        presetPanel.addView(presetActions)
        root.addView(presetPanel, marginParams(bottom = 16))

        playingPanel = panel()
        streamingPanel = panel()
        buildPlayingForm(playingPanel)
        buildStreamingForm(streamingPanel)
        root.addView(playingPanel, marginParams(bottom = 16))
        root.addView(streamingPanel, marginParams(bottom = 16))
        streamingPanel.visibility = View.GONE

        root.addView(actionButton("START PLAYING RPC") { startPlayingRpc() }, marginParams(bottom = 8))
        root.addView(actionButton("STOP RPC") { stopRpc() }, marginParams(bottom = 12))

        root.addView(label(
            "No Discord password, passkey, or user token is requested. The official SDK and a valid Application ID are required to publish.",
            12f, mutedColor, false
        ))
        loadPreset("playing")
    }

    private fun buildPlayingForm(container: LinearLayout) {
        section(container, "PLAYING — APPLICATION")
        addField(container, "playing.application_id", "Discord Application ID (required)")
        addField(container, "playing.name", "Activity title / application name")
        addField(container, "playing.details", "Details — main description")
        addField(container, "playing.details_url", "Details link (https://...)")
        addField(container, "playing.state", "State — secondary description")
        addField(container, "playing.state_url", "State link (https://...)")

        section(container, "PLAYING — TIMESTAMPS")
        addTimeField(container, "playing.start", "Start date & time (required)", false)
        addTimeField(container, "playing.end", "End date & time (optional)", true)

        section(container, "PLAYING — LARGE ARTWORK")
        addField(container, "playing.large_image", "Large image asset key or supported image URL")
        addAssetPicker(container, "playing.large_image", "SELECT LARGE IMAGE ASSET")
        addField(container, "playing.large_text", "Large image tooltip")
        addField(container, "playing.large_url", "Large image click URL (https://...)")

        section(container, "PLAYING — SMALL ARTWORK")
        addField(container, "playing.small_image", "Small image asset key or supported image URL")
        addAssetPicker(container, "playing.small_image", "SELECT SMALL IMAGE ASSET")
        addField(container, "playing.small_text", "Small image tooltip")
        addField(container, "playing.small_url", "Small image click URL (https://...)")

        section(container, "PLAYING — BUTTONS (UP TO 2)")
        addField(container, "playing.button1_label", "Button 1 title (max 32 characters)")
        addField(container, "playing.button1_url", "Button 1 URL")
        addField(container, "playing.button2_label", "Button 2 title (max 32 characters)")
        addField(container, "playing.button2_url", "Button 2 URL")

        section(container, "PLAYING — PARTY (OPTIONAL)")
        addField(container, "playing.party_id", "Party ID")
        addField(container, "playing.party_current", "Party current size (number)")
        addField(container, "playing.party_max", "Party maximum size (number)")
        addField(container, "playing.party_privacy", "Party privacy (private / public)")

        section(container, "PLAYING — INVITE SECRETS (OPTIONAL)")
        addField(container, "playing.join_secret", "Join secret")
        addField(container, "playing.spectate_secret", "Spectate secret")
        addField(container, "playing.match_secret", "Match secret")
        addField(container, "playing.instance", "Instance flag (true / false)")
        addField(container, "playing.supported_platforms", "Supported platforms (SDK-defined)")
        addField(container, "playing.status_display_type", "Status display (name / state / details)")
    }

    private fun buildStreamingForm(container: LinearLayout) {
        section(container, "STREAMING — APPLICATION")
        addField(container, "streaming.application_id", "Discord Application ID (required)")
        addField(container, "streaming.name", "Activity / stream title")
        addField(container, "streaming.details", "Stream details / description")
        addField(container, "streaming.details_url", "Details link (https://...)")
        addField(container, "streaming.state", "Channel name or current state")
        addField(container, "streaming.state_url", "State link (https://...)")

        section(container, "STREAMING — STREAM")
        addField(container, "streaming.url", "Stream URL (Twitch / YouTube / supported URL)")
        addField(container, "streaming.platform", "Platform (e.g. Twitch, YouTube)")
        addField(container, "streaming.channel", "Channel / creator name")

        section(container, "STREAMING — TIMESTAMPS")
        addTimeField(container, "streaming.start", "Start date & time (required)", false)
        addTimeField(container, "streaming.end", "End date & time (optional)", true)

        section(container, "STREAMING — THUMBNAIL")
        addField(container, "streaming.large_image", "Thumbnail / large image asset key or URL")
        addAssetPicker(container, "streaming.large_image", "SELECT LARGE IMAGE ASSET")
        addField(container, "streaming.large_text", "Thumbnail tooltip")
        addField(container, "streaming.large_url", "Thumbnail click URL")
        addField(container, "streaming.small_image", "Small image asset key or URL")
        addAssetPicker(container, "streaming.small_image", "SELECT SMALL IMAGE ASSET")
        addField(container, "streaming.small_text", "Small image tooltip")
        addField(container, "streaming.small_url", "Small image click URL")

        section(container, "STREAMING — OPTIONAL BUTTONS")
        addField(container, "streaming.button1_label", "Button 1 title (max 32 characters)")
        addField(container, "streaming.button1_url", "Button 1 URL")
        addField(container, "streaming.button2_label", "Button 2 title (max 32 characters)")
        addField(container, "streaming.button2_url", "Button 2 URL")

        container.addView(label(
            "Compatibility note: Discord's standard RPC SET_ACTIVITY currently documents Playing, Listening, Watching and Competing types, not Streaming. These streaming fields are saved as a separate profile but cannot be promised to publish through Android RPC.",
            12f, Color.rgb(255, 190, 90), false
        ))
    }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(label(title, 12f, Color.rgb(226, 91, 132), true).apply {
            setPadding(0, dp(14), 0, dp(8))
        })
    }

    private fun addField(parent: LinearLayout, key: String, hint: String) {
        val edit = EditText(this).apply {
            this.hint = hint
            setHintTextColor(mutedColor)
            setTextColor(whiteColor)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = roundedFill(Color.rgb(35, 27, 36), 12, Color.rgb(72, 48, 63))
        }
        fields[key] = edit
        parent.addView(edit, marginParams(bottom = 9))
    }

    private fun addAssetPicker(parent: LinearLayout, key: String, title: String) {
        lateinit var pickerButton: Button
        pickerButton = actionButton(title) {
            val mode = if (key.startsWith("playing.")) "playing" else "streaming"
            val appId = fields["$mode.application_id"]?.text?.toString()?.trim()
            if (appId.isNullOrBlank() || appId.toLongOrNull() == null) {
                Toast.makeText(this, "Enter the Application ID first.", Toast.LENGTH_SHORT).show()
                return@actionButton
            }
            pickerButton.isEnabled = false
            Thread {
                val result = DiscordAssetsRepository.fetch(this, appId)
                runOnUiThread {
                    pickerButton.isEnabled = true
                    result.fold(
                        onSuccess = { assets ->
                            if (assets.isEmpty()) Toast.makeText(this, "No uploaded assets found.", Toast.LENGTH_LONG).show()
                            else AlertDialog.Builder(this).setTitle("Choose Discord asset")
                                .setItems(assets.toTypedArray()) { _, index -> fields[key]?.setText(assets[index]) }
                                .setNegativeButton("Cancel", null).show()
                        },
                        onFailure = { error -> Toast.makeText(this, error.message ?: "Could not load assets.", Toast.LENGTH_LONG).show() }
                    )
                }
            }.start()
        }
        parent.addView(pickerButton, marginParams(bottom = 9))
    }

    private fun addTimeField(parent: LinearLayout, key: String, title: String, optional: Boolean) {
        val button = Button(this).apply {
            text = if (optional) "$title — Not set" else "$title — Select"
            isAllCaps = false
            setTextColor(whiteColor)
            background = roundedFill(Color.rgb(35, 27, 36), 12, Color.rgb(72, 48, 63))
            setOnClickListener { chooseDateTime(key, title, optional) }
        }
        timeButtons[key] = button
        parent.addView(button, marginParams(bottom = 9))
    }

    private fun chooseDateTime(key: String, title: String, optional: Boolean) {
        val now = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, day ->
                TimePickerDialog(
                    this,
                    { _, hour, minute ->
                        val selected = Calendar.getInstance().apply {
                            set(year, month, day, hour, minute, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        fields[key] = EditText(this).apply {
                            setText((selected.timeInMillis / 1000L).toString())
                        }
                        timeButtons[key]?.text =
                            "$title — ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(selected.timeInMillis))}"
                    },
                    now.get(Calendar.HOUR_OF_DAY),
                    now.get(Calendar.MINUTE),
                    true
                ).show()
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setButton(DatePickerDialog.BUTTON_NEUTRAL, if (optional) "Clear" else "Today") { _, _ ->
                if (optional) {
                    fields.remove(key)
                    timeButtons[key]?.text = "$title — Not set"
                }
            }
        }.show()
    }

    private fun presetPrefix(mode: String): String =
        "preset." + mode + "." + (presetSlotSpinner.selectedItemPosition + 1) + "."

    private fun savePreset(mode: String) {
        val prefs = getSharedPreferences("rvnx_rpc_presets", MODE_PRIVATE)
        val prefix = presetPrefix(mode)
        val editor = prefs.edit()
            .putBoolean(prefix + "saved", true)
            .putString(prefix + "label", presetNameInput.text.toString().trim().ifBlank { "Preset " + (presetSlotSpinner.selectedItemPosition + 1) })
        fields.filterKeys { it.startsWith("$mode.") }.forEach { (key, value) ->
            editor.putString(prefix + key.removePrefix("$mode."), value.text.toString())
        }
        timeButtons.keys.filter { it.startsWith("$mode.") }.forEach { key ->
            editor.putString(prefix + key.removePrefix("$mode."), fields[key]?.text?.toString() ?: "")
        }
        editor.apply()
    }

    private fun loadPreset(mode: String) {
        if (!::presetSlotSpinner.isInitialized || !::presetNameInput.isInitialized) return
        val prefs = getSharedPreferences("rvnx_rpc_presets", MODE_PRIVATE)
        val prefix = presetPrefix(mode)
        presetNameInput.setText(prefs.getString(prefix + "label", "") ?: "")
        fields.filterKeys { it.startsWith("$mode.") }.forEach { (key, value) ->
            value.setText(prefs.getString(prefix + key.removePrefix("$mode."), "") ?: "")
        }
        timeButtons.keys.filter { it.startsWith("$mode.") }.forEach { key ->
            val saved = prefs.getString(prefix + key.removePrefix("$mode."), "") ?: ""
            if (saved.isNotBlank()) {
                fields[key] = EditText(this).apply { setText(saved) }
                val date = saved.toLongOrNull()?.times(1000L)
                timeButtons[key]?.text = date?.let {
                    (if (key.endsWith(".start")) "Start: " else "End: ") +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                } ?: key
            } else {
                fields.remove(key)
                timeButtons[key]?.text = if (key.endsWith(".end")) "End date & time (optional) — Not set" else "Start date & time (required) — Select"
            }
        }
    }

    private fun deletePreset(mode: String) {
        val prefs = getSharedPreferences("rvnx_rpc_presets", MODE_PRIVATE)
        val prefix = presetPrefix(mode)
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
        loadPreset(mode)
    }

    private fun bindDiscordSdkHost(): Boolean = runCatching {
        Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            .getMethod("setEngineActivity", Activity::class.java)
            .invoke(null, this)
        true
    }.getOrDefault(false)

    private fun startPlayingRpc() {
        if (selectedMode() != "playing") {
            Toast.makeText(this, "Only Playing is supported by the current Android RPC transport.", Toast.LENGTH_LONG).show()
            return
        }
        if (!DiscordNative.isAvailable) {
            statusText.text = "DISCORD SDK NOT INCLUDED — CANNOT PUBLISH"
            Toast.makeText(this, "The official Discord Android SDK is missing from this build. No activity was sent.", Toast.LENGTH_LONG).show()
            return
        }
        if (!sdkHostReady) {
            statusText.text = "DISCORD SDK INITIALIZATION FAILED"
            Toast.makeText(this, "Discord's Android SDK could not initialize its host context. No activity was sent.", Toast.LENGTH_LONG).show()
            return
        }

        val appId = fields["playing.application_id"]?.text?.toString()?.trim()?.toLongOrNull()
        if (appId == null || appId <= 0L) {
            Toast.makeText(this, "Enter a valid Discord Application ID first.", Toast.LENGTH_LONG).show()
            return
        }
        val name = fields["playing.name"]?.text?.toString()?.trim().orEmpty()
        if (name.length !in 2..128) {
            Toast.makeText(this, "Activity title must be 2–128 characters.", Toast.LENGTH_LONG).show()
            return
        }
        val details = fields["playing.details"]?.text?.toString()?.trim().orEmpty()
        val state = fields["playing.state"]?.text?.toString()?.trim().orEmpty()
        if ((details.isNotEmpty() && details.length !in 2..128) ||
            (state.isNotEmpty() && state.length !in 2..128)) {
            Toast.makeText(this, "Details and State must be empty or 2–128 characters.", Toast.LENGTH_LONG).show()
            return
        }

        val largeImageRaw = fields["playing.large_image"]?.text?.toString().orEmpty()
        val smallImageRaw = fields["playing.small_image"]?.text?.toString().orEmpty()
        val largeImage = normalizeImageReference(largeImageRaw)
        if (largeImageRaw.isNotBlank() && largeImage == null) return
        val smallImage = normalizeImageReference(smallImageRaw)
        if (smallImageRaw.isNotBlank() && smallImage == null) return

        savePreset("playing")
        val startSeconds = fields["playing.start"]?.text?.toString()?.toLongOrNull()
            ?: (System.currentTimeMillis() / 1000L)
        val intent = Intent(this, DiscordRpcService::class.java).apply {
            action = DiscordRpcService.ACTION_START
            putExtra(DiscordRpcService.EXTRA_APP_ID, appId)
            putExtra(DiscordRpcService.EXTRA_NAME, name)
            putExtra(DiscordRpcService.EXTRA_DETAILS, details)
            putExtra(DiscordRpcService.EXTRA_STATE, state)
            putExtra(DiscordRpcService.EXTRA_START_MS, startSeconds * 1000L)
            putExtra(DiscordRpcService.EXTRA_LARGE_IMAGE, largeImage)
            putExtra(DiscordRpcService.EXTRA_LARGE_TEXT, fields["playing.large_text"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_SMALL_IMAGE, smallImage)
            putExtra(DiscordRpcService.EXTRA_SMALL_TEXT, fields["playing.small_text"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_DETAILS_URL, fields["playing.details_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_STATE_URL, fields["playing.state_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_LARGE_URL, fields["playing.large_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_SMALL_URL, fields["playing.small_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_BUTTON1_LABEL, fields["playing.button1_label"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_BUTTON1_URL, fields["playing.button1_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_BUTTON2_LABEL, fields["playing.button2_label"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_BUTTON2_URL, fields["playing.button2_url"]?.text?.toString()?.trim())
            putExtra(DiscordRpcService.EXTRA_PRESENCE_STATUS, presenceSpinner.selectedItemPosition)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        statusText.text = "STARTING"
    }

    private fun stopRpc() {
        val intent = Intent(this, DiscordRpcService::class.java).apply {
            action = DiscordRpcService.ACTION_STOP
        }
        startService(intent)
        statusText.text = "STOPPED"
    }

    private fun selectedMode(): String =
        if (typeSpinner.selectedItemPosition == 0) "playing" else "streaming"

    /**
     * Discord accepts an uploaded Rich Presence asset key or a direct HTTPS image URL
     * in the image field. A click-through URL belongs in the separate *Url field.
     */
    private fun normalizeImageReference(rawValue: String): String? {
        val value = rawValue.trim()
        if (value.isEmpty()) return null

        if (value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)) {
            val uri = android.net.Uri.parse(value)
            if (!value.startsWith("https://", ignoreCase = true) || uri.host.isNullOrBlank()) {
                Toast.makeText(this, "Image links must be direct HTTPS URLs.", Toast.LENGTH_LONG).show()
                return null
            }
            if (uri.host.equals("discord.com", ignoreCase = true) &&
                uri.path?.startsWith("/channels/") == true) {
                Toast.makeText(this, "That is a Discord message link, not an image link. Use an uploaded asset key instead.", Toast.LENGTH_LONG).show()
                return null
            }
            if (value.length > 300) {
                Toast.makeText(this, "Image URL is over Discord's 300-character limit. Use the asset picker instead.", Toast.LENGTH_LONG).show()
                return null
            }
            return value
        }

        if (value.length > 300) {
            Toast.makeText(this, "Discord asset keys must be 300 characters or fewer.", Toast.LENGTH_LONG).show()
            return null
        }
        return value.lowercase()
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(12), dp(15), dp(16))
        background = roundedFill(panelColor, 18, Color.rgb(66, 39, 54))
    }

    private fun actionButton(title: String, action: () -> Unit): Button =
        Button(this).apply {
            text = title
            isAllCaps = false
            setTextColor(whiteColor)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(128, 15, 51), Color.rgb(190, 28, 75))
            ).apply { cornerRadius = dp(13).toFloat() }
            setOnClickListener { action() }
        }

    private fun roundedFill(fill: Int, radiusDp: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), stroke)
        }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(5))
        }

    private fun marginParams(bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(bottom) }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

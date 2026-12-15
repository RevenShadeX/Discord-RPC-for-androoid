package cc.revenshadex.rvnxrpc

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView

class MainActivity : Activity() {
    private val backgroundColor = Color.rgb(8, 8, 10)
    private val panelColor = Color.rgb(25, 19, 25)
    private val accentColor = Color.rgb(174, 24, 67)
    private val mutedColor = Color.rgb(177, 164, 177)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(backgroundColor)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("RVNX RPC", 30f, Color.WHITE, true))
        root.addView(label("DISCORD ACTIVITY CONTROLLER", 11f, mutedColor, true).apply {
            setPadding(0, dp(4), 0, dp(22))
        })

        val statusPanel = panel()
        statusPanel.addView(label("CONNECTION", 11f, mutedColor, true))
        statusPanel.addView(label("SDK NOT CONFIGURED", 16f, Color.rgb(255, 190, 90), true))
        statusPanel.addView(label(
            "This is the initial build scaffold. Rich Presence will activate after the official Discord Android SDK is integrated.",
            13f, mutedColor, false
        ))
        root.addView(statusPanel, marginParams(bottom = 18))

        root.addView(label("ACTIVITY TYPE", 12f, mutedColor, true))
        val typeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Playing", "Streaming")
            )
        }
        root.addView(typeSpinner, marginParams(bottom = 14))

        val nameField = field("Activity name")
        val detailsField = field("Details")
        val stateField = field("State")
        val startField = field("Start time (required)")
        val endField = field("End time (optional)")

        listOf(nameField, detailsField, stateField, startField, endField).forEach {
            root.addView(it, marginParams(bottom = 12))
        }

        val saveButton = Button(this).apply {
            text = "SAVE LOCAL PRESET"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(accentColor)
            setOnClickListener {
                getSharedPreferences("rvnx_rpc", MODE_PRIVATE).edit()
                    .putString("activity_type", typeSpinner.selectedItem.toString())
                    .putString("activity_name", nameField.text.toString())
                    .putString("details", detailsField.text.toString())
                    .putString("state", stateField.text.toString())
                    .putString("start_time", startField.text.toString())
                    .putString("end_time", endField.text.toString())
                    .apply()
                statusPanel.removeViews(1, statusPanel.childCount - 1)
                statusPanel.addView(label("PRESET SAVED LOCALLY", 14f, Color.rgb(120, 220, 150), true))
                statusPanel.addView(label(
                    "This saves the form only. It does not publish Discord activity yet.",
                    12f, mutedColor, false
                ))
            }
        }
        root.addView(saveButton, marginParams(bottom = 12))

        root.addView(label(
            "RPC Start / Stop controls, OAuth account linking (if needed), official SDK transport, artwork picker and background service are scheduled for the next implementation stages.",
            12f, mutedColor, false
        ))
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setBackgroundColor(panelColor)
    }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(mutedColor)
        setTextColor(Color.WHITE)
        textSize = 14f
        setSingleLine(true)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setBackgroundColor(panelColor)
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.START
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(5))
        }

    private fun marginParams(bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

package org.brahmikeyboard

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.provider.Settings
import android.text.Html
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView

/** Setup, language, script, theme and the user guide. Also the launcher screen. */
class SettingsActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = Prefs(this); val t = Data.tables(this)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        fun label(s: String) = TextView(this).apply { text = s; textSize = 15f; setPadding(0, pad / 2, 0, 0) }
        fun spinner(items: List<String>, cur: String, onPick: (String) -> Unit) = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, items)
            setSelection(items.indexOf(cur).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = onPick(items[pos])
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

        col.addView(TextView(this).apply { text = "Brahmi Keyboard"; textSize = 22f })
        col.addView(TextView(this).apply { text = "1. Enable the keyboard, then 2. choose it as your input method."; setPadding(0, pad / 2, 0, 0) })
        col.addView(Button(this).apply { text = "Enable in system settings"; setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } })
        col.addView(Button(this).apply { text = "Choose keyboard"; setOnClickListener { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } })

        col.addView(TextView(this).apply { text = "Custom mode (cus)"; textSize = 18f; setPadding(0, pad, 0, 0) })
        col.addView(TextView(this).apply { text = "Custom mode turns what you type into another script. Type with English letters (phonetic) or with a language's own keys, and choose the script that comes out. English to English leaves the text unchanged. Hold the Mode key on the keyboard for quick English."; textSize = 13f })
        col.addView(label("Type with"))
        col.addView(spinner(listOf("English") + BrahmiEngine(t).nativeLanguages(), prefs.lcIn) { prefs.lcIn = it })
        col.addView(label("Output script"))
        col.addView(spinner(listOf("English") + t.languages, prefs.lcOut) { prefs.lcOut = it })

        col.addView(TextView(this).apply { text = "Brahmi modes"; textSize = 18f; setPadding(0, pad, 0, 0) })
        col.addView(label("Preferred language"))
        col.addView(spinner(t.languages, prefs.lang) { if (it != prefs.lang) { prefs.lang = it; prefs.script = "" } })
        col.addView(label("Script (leave on Default to use the language's usual script)"))
        col.addView(spinner(listOf("Default") + t.scriptNames.sorted(), prefs.script.ifEmpty { "Default" }) { prefs.script = if (it == "Default") "" else it })
        col.addView(TextView(this).apply { text = "Size and position"; textSize = 18f; setPadding(0, pad, 0, 0) })
        fun seek(title: String, lo: Int, hi: Int, cur: Int, unit: String, set: (Int) -> Unit) {
            val tv = label("$title: $cur$unit")
            col.addView(tv)
            col.addView(SeekBar(this).apply {
                max = hi - lo; progress = cur - lo
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { tv.text = "$title: ${p + lo}$unit"; if (fromUser) set(p + lo) }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })
        }
        seek("Key height", 34, 72, prefs.keyH, " dp") { prefs.keyH = it }
        seek("Space under the keys (lifts the keyboard)", 0, 96, prefs.gap, " dp") { prefs.gap = it }
        seek("Keyboard width", 60, 100, prefs.widthPct, " %") { prefs.widthPct = it }
        col.addView(label("Position when narrower than the screen"))
        col.addView(spinner(listOf("center", "left", "right"), prefs.align) { prefs.align = it })
        col.addView(CheckBox(this).apply {
            text = "Keep clear of the phone's back / home buttons automatically"
            isChecked = prefs.autoInset; setOnCheckedChangeListener { _, c -> prefs.autoInset = c }
        })
        col.addView(TextView(this).apply { text = "Changes show the next time the keyboard opens."; textSize = 12f })
        col.addView(TextView(this).apply { text = "Colours"; textSize = 18f; setPadding(0, pad, 0, 0) })
        val swatches = listOf("#FFFFFF", "#F4F1EA", "#DCD6C6", "#B9B2A0", "#1D1B16", "#000000", "#2D2A21", "#8A4B14", "#E0A458", "#1E3A5F", "#1B5E3A", "#B3261E", "#5B3A8C", "#006D77")
        fun colorRow(title: String, cur: () -> String, set: (String) -> Unit) {
            col.addView(label(title))
            val hex = EditText(this).apply { setText(cur()); hint = "#RRGGBB or empty for the theme"; setSingleLine(); textSize = 14f }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in swatches) row.addView(TextView(this).apply {
                setBackgroundColor(Color.parseColor(c))
                setOnClickListener { set(c); hex.setText(c) }
            }, LinearLayout.LayoutParams((36 * resources.displayMetrics.density).toInt(), (36 * resources.displayMetrics.density).toInt()).apply { setMargins(0, 0, (6 * resources.displayMetrics.density).toInt(), 0) })
            col.addView(HorizontalScrollView(this).apply { addView(row) })
            col.addView(hex)
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(Button(this@SettingsActivity).apply { text = "Apply"; setOnClickListener {
                    val v = hex.text.toString().trim()
                    try { if (v.isNotEmpty()) Color.parseColor(v); set(v) } catch (e: Exception) { hex.error = "Use #RRGGBB" }
                } })
                addView(Button(this@SettingsActivity).apply { text = "Theme default"; setOnClickListener { set(""); hex.setText("") } })
            })
        }
        colorRow("Keyboard colour", { prefs.kbColor }) { prefs.kbColor = it }
        colorRow("Preview strip colour", { prefs.stripColor }) { prefs.stripColor = it }
        colorRow("Preview letter colour", { prefs.stripText }) { prefs.stripText = it }
        colorRow("Key colour", { prefs.keyColor }) { prefs.keyColor = it }
        colorRow("Letter colour", { prefs.textColor }) { prefs.textColor = it }
        col.addView(label("Theme"))
        col.addView(spinner(listOf("system", "light", "dark"), prefs.theme) { prefs.theme = it })
        col.addView(CheckBox(this).apply {
            text = "Word suggestions: offer words you typed before (learned and kept only on this phone, never in password fields)"
            isChecked = prefs.suggest; setOnCheckedChangeListener { _, c -> prefs.suggest = c }
        })
        col.addView(Button(this).apply {
            text = "Forget all learned words"
            setOnClickListener { prefs.clearStamp = System.currentTimeMillis(); text = "Learned words will be forgotten" }
        })
        col.addView(CheckBox(this).apply {
            text = "Preview strip: show the waiting word and its conversion above the keys (when off, the converted word appears in the app while you type; password fields always keep it)"
            isChecked = prefs.showPreview; setOnCheckedChangeListener { _, c -> prefs.showPreview = c }
        })
        col.addView(CheckBox(this).apply {
            text = "Show the waiting word in the app while typing (so the app's Send button never loses it)"
            isChecked = prefs.liveWord; setOnCheckedChangeListener { _, c -> prefs.liveWord = c }
        })
        col.addView(CheckBox(this).apply {
            text = "Smart vowels: consonant + vowel joins into one syllable (Pure Brahmi)"
            isChecked = prefs.smart; setOnCheckedChangeListener { _, c -> prefs.smart = c }
        })
        col.addView(TextView(this).apply { text = "User guide and Ashokan notes"; textSize = 18f; setPadding(0, pad, 0, pad / 2) })
        val guide = assets.open("guide.html").bufferedReader().use { it.readText() }
        col.addView(TextView(this).apply { text = Html.fromHtml(guide, Html.FROM_HTML_MODE_COMPACT); textSize = 14f })
        // Edge-to-edge (Android 15 and later): keep the first lines out from under the title and status bar.
        setContentView(ScrollView(this).apply {
            addView(col)
            clipToPadding = false
            if (android.os.Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { v, ins ->
                val i = ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom); ins
            }
        })
    }
}

package com.voiceasistanttv.stt

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Settings screen for the remote's D-pad + OK: the sections are on the left, the settings of the selected section on the right,
 * one line each, so a section fits on the screen without scrolling. Moving over a section shows it; Right or OK goes in,
 * Left or Back comes out. The line under the list explains the focused setting.
 */
class MainActivity : Activity() {
    /** One setting: [value] is shown at the end of the line, [help] under the list while the row is focused. */
    private class Row(
        val title: String, val value: String, val help: String, val tone: Int = Ink.DIM, val onClick: () -> Unit
    )

    private enum class Cat(val icon: Int, val title: Int, val desc: Int) {
        STATUS(R.drawable.ic_status, R.string.hdr_status, R.string.desc_status),
        SPEECH(R.drawable.ic_speech, R.string.cat_speech, R.string.desc_speech),
        LISTENING(R.drawable.ic_mic, R.string.hdr_listening, R.string.desc_listening),
        SEARCH(R.drawable.ic_search, R.string.cat_search, R.string.desc_search),
        MUSIC(R.drawable.ic_music, R.string.cat_music, R.string.desc_music),
        APPS(R.drawable.ic_apps, R.string.cat_apps, R.string.desc_apps),
        TESTS(R.drawable.ic_test, R.string.cat_tests, R.string.desc_tests)
    }

    private lateinit var rail: LinearLayout
    private lateinit var heading: TextView
    private lateinit var description: TextView
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var help: TextView
    private lateinit var hint: TextView
    private val railItems = ArrayList<View>()
    private val rows = ArrayList<View>()
    private var cat = Cat.STATUS
    /** Last focused row of each section. */
    private val rowIndex = IntArray(Cat.values().size)
    /** The focus is in the list (right side), not on the sections. */
    private var inList = false
    /** Views are being replaced: focus changes caused by that are not the user's. */
    private var rebuilding = false
    /** The user is in the TV's settings to allow the installation of updates. */
    private var updateWaits = false
    private var phonePage: PhoneSetup? = null
    private var phonePanel: Panels.Progress? = null
    /** The TV asks "Allow USB debugging?" (see [setUpHere]). */
    private var questionOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Config.init(this)
        updateWaits = savedInstanceState?.getBoolean(UPDATE_WAITS) == true
        window.setBackgroundDrawable(
            GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Ink.BG_TOP, Ink.BG))
        )
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL

        rail = LinearLayout(this)
        rail.orientation = LinearLayout.VERTICAL
        rail.setPadding(dp(32), dp(32), dp(12), dp(26))
        root.addView(rail, LinearLayout.LayoutParams(dp(276), MATCH_PARENT))

        val pane = LinearLayout(this)
        pane.orientation = LinearLayout.VERTICAL
        pane.setPadding(dp(20), dp(32), dp(48), dp(20))
        heading = label("", 26f, Ink.TEXT, MEDIUM)
        description = label("", 15f, Ink.DIM)
        pane.addView(heading, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(16) })
        pane.addView(description, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            marginStart = dp(16)
            topMargin = dp(2)
            bottomMargin = dp(14)
        })
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(5), dp(5), dp(5), dp(5))
        list.background = rounded(Ink.SURFACE, 19)
        help = label("", 14.5f, Ink.DIM, null, 3)
        help.setPadding(dp(16), dp(12), dp(16), 0)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        content.addView(help, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        // Every section fits; the scroll view is only a safety net for a large system font.
        scroll = ScrollView(this)
        scroll.isFocusable = false
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(content, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        pane.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(pane, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Config.importFile(this)
        render()
        if (updateWaits) {
            updateWaits = false
            if (Updater.mayInstall(this)) checkForUpdate()
        }
        // Back from the TV's question: if it was allowed, the setup goes on within a moment.
        if (questionOpen) list.postDelayed({ if (questionOpen) SelfSetup.giveUp() }, 5000L)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inList) railItems[cat.ordinal].requestFocus() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ------------------------------------------------------------------ UI

    /** Draws everything again (a setting or the language changed) and puts the focus back where it was. */
    private fun render() {
        val wasInList = inList
        rebuilding = true
        fillRail()
        fillList()
        rebuilding = false
        if (wasInList) enterList() else railItems[cat.ordinal].requestFocus()
    }

    private fun fillRail() {
        rail.removeAllViews()
        railItems.clear()
        rail.addView(label(Lang.s(R.string.app_title), 19f, Ink.TEXT, MEDIUM).apply { setPadding(dp(14), dp(4), 0, 0) })
        rail.addView(label(Updater.installed(this), 13f, Ink.FAINT).apply { setPadding(dp(14), dp(1), 0, dp(18)) })
        for (c in Cat.values()) {
            val item = railItem(c)
            railItems.add(item)
            rail.addView(item, LinearLayout.LayoutParams(MATCH_PARENT, dp(44)).apply { bottomMargin = dp(4) })
        }
        rail.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        hint = label(Lang.s(R.string.settings_hint), 13f, Ink.FAINT)
        hint.setPadding(dp(14), 0, 0, 0)
        rail.addView(hint)
    }

    private fun railItem(c: Cat): View {
        val item = LinearLayout(this)
        item.orientation = LinearLayout.HORIZONTAL
        item.gravity = Gravity.CENTER_VERTICAL
        item.setPadding(dp(14), 0, dp(14), 0)
        item.isFocusable = true
        item.isClickable = true
        item.background = focusDrawable(Color.TRANSPARENT, 22)
        item.isSelected = c == cat
        val icon = ImageView(this)
        icon.setImageResource(c.icon)
        icon.imageTintList = focusText(Ink.DIM, Ink.ON_FOCUS, Ink.ACCENT)
        icon.isDuplicateParentStateEnabled = true
        item.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })
        val t = label(Lang.s(c.title), 16f, Ink.DIM, MEDIUM)
        t.setTextColor(focusText(Ink.DIM, Ink.ON_FOCUS, Ink.TEXT))
        t.isDuplicateParentStateEnabled = true
        item.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (c == Cat.STATUS && !allReady()) {
            // Something in this section needs attention.
            item.addView(View(this).apply { background = rounded(Ink.WARN, 4) }, LinearLayout.LayoutParams(dp(8), dp(8)))
        }
        item.setOnClickListener { enterList() }
        item.setOnFocusChangeListener { _, has ->
            if (!has || rebuilding) return@setOnFocusChangeListener
            inList = false
            if (c != cat) {
                cat = c
                for ((i, v) in railItems.withIndex()) v.isSelected = i == c.ordinal
                rowIndex[c.ordinal] = 0
                fillList()
            }
            hint.text = Lang.s(R.string.settings_hint)
            showHelp(if (c == Cat.STATUS) Lang.s(R.string.main_note) else "")
        }
        item.setOnKeyListener { _, key, e ->
            when (key) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (e.action == KeyEvent.ACTION_DOWN) enterList()
                    true
                }
                // The ends of the list: do not let the focus jump to the other side.
                KeyEvent.KEYCODE_DPAD_UP -> c.ordinal == 0
                KeyEvent.KEYCODE_DPAD_DOWN -> c.ordinal == Cat.values().size - 1
                else -> false
            }
        }
        return item
    }

    private fun enterList() {
        inList = true
        rows.getOrNull(rowIndex[cat.ordinal].coerceIn(0, maxOf(0, rows.size - 1)))?.requestFocus()
    }

    private fun fillList() {
        heading.text = Lang.s(cat.title)
        description.text = Lang.s(cat.desc)
        list.removeAllViews()
        rows.clear()
        val items = rowsOf(cat)
        // Many lines need a little less height each, so that the help under them fits on the screen too.
        val height = if (items.size > 7) 41 else 46
        items.forEachIndexed { i, r -> addRow(r, i, i == items.size - 1, height) }
        scroll.scrollTo(0, 0)
    }

    private fun showHelp(text: String) {
        help.text = text
    }

    private fun addRow(r: Row, index: Int, last: Boolean, height: Int) {
        val section = cat.ordinal
        val v = LinearLayout(this)
        v.orientation = LinearLayout.HORIZONTAL
        v.gravity = Gravity.CENTER_VERTICAL
        v.minimumHeight = dp(height)
        v.setPadding(dp(14), dp(6), dp(16), dp(6))
        v.isFocusable = true
        v.isClickable = true
        v.background = focusDrawable(Color.TRANSPARENT)
        val t = label(r.title, 17f, Ink.TEXT)
        t.setTextColor(focusText(Ink.TEXT))
        t.isDuplicateParentStateEnabled = true
        v.addView(t)
        val value = label(r.value, 15.5f, r.tone)
        value.setTextColor(focusText(r.tone, Ink.ON_FOCUS_DIM))
        value.isDuplicateParentStateEnabled = true
        value.gravity = Gravity.END
        v.addView(value, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(24) })
        v.setOnClickListener { r.onClick() }
        v.setOnFocusChangeListener { _, has ->
            if (!has || rebuilding) return@setOnFocusChangeListener
            inList = true
            rowIndex[section] = index
            hint.text = Lang.s(R.string.settings_hint_list)
            showHelp(r.help)
        }
        v.setOnKeyListener { _, key, e ->
            when (key) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (e.action == KeyEvent.ACTION_DOWN) railItems[section].requestFocus()
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> true
                KeyEvent.KEYCODE_DPAD_UP -> index == 0
                KeyEvent.KEYCODE_DPAD_DOWN -> last
                else -> false
            }
        }
        list.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        rows.add(v)
    }

    // ------------------------------------------------------------------ the settings of each section

    private fun rowsOf(c: Cat): List<Row> = when (c) {
        Cat.STATUS -> statusRows()
        Cat.SPEECH -> speechRows()
        Cat.LISTENING -> listeningRows()
        Cat.SEARCH -> searchRows()
        Cat.MUSIC -> musicRows()
        Cat.APPS -> appRows()
        Cat.TESTS -> testRows()
    }

    private fun tone(ok: Boolean) = if (ok) Ink.ACCENT else Ink.WARN

    private fun statusRows() = listOf(
        Row(
            Lang.s(R.string.row_setup), Lang.s(if (allReady()) R.string.setup_ready else R.string.act_start),
            Lang.s(R.string.help_setup), tone(allReady())
        ) { offerSetup() },
        Row(Lang.s(R.string.row_phone), Lang.s(R.string.act_open), Lang.s(R.string.help_phone)) { enterFromPhone() },
        Row(
            Lang.s(R.string.row_mic_perm), Lang.s(if (micGranted()) R.string.perm_granted else R.string.perm_not_granted),
            Lang.s(R.string.help_mic_perm), tone(micGranted())
        ) { requestMic() },
        Row(
            Lang.s(R.string.row_assist_key), ownerLabel(secure("assistant")), assistantStatus(), tone(isOurs(secure("assistant")))
        ) { showAdbHelp() },
        Row(
            Lang.s(R.string.row_recognizer), ownerLabel(secure(RECOGNIZER)), recognizerStatus(), tone(isOurs(secure(RECOGNIZER)))
        ) { showAdbHelp() },
        Row(
            Lang.s(R.string.row_a11y), Lang.s(if (a11yEnabled()) R.string.on else R.string.off), a11yStatus(), tone(a11yEnabled())
        ) { openAccessibility() },
        Row(Lang.s(R.string.row_ui_language), uiLanguageLabel(), "") { pickUiLanguage() },
        Row(Lang.s(R.string.row_update), Updater.installed(this), Lang.s(R.string.help_update)) { checkForUpdate() }
    )

    private fun speechRows() = listOfNotNull(
        Row(Lang.s(R.string.row_provider), Config.preset(Config.provider).label, Lang.s(R.string.help_provider)) { pickProvider() },
        Row(Lang.s(R.string.row_api_url), Config.baseUrl, Lang.s(R.string.help_api_url)) {
            askText(Lang.s(R.string.dlg_api_url), Config.baseUrl, false) { Config.baseUrl = it }
        },
        if (Config.isDeepgram) neededKeyRow(R.string.row_deepgram_key, R.string.help_deepgram_key, Config.deepgramKey) { Config.deepgramKey = it }
        else neededKeyRow(R.string.row_api_key, R.string.help_api_key, Config.sttKey) { Config.apiKey = it },
        Row("Model", Config.model, Lang.s(R.string.help_model)) { pickModel() },
        Row(Lang.s(R.string.row_refine), refineLabel(Config.refineModel), Lang.s(R.string.help_refine)) { pickRefine() },
        // With Groq as the provider this is the key above.
        if (Config.refineModel == Config.REFINE_OFF || (Config.provider == "groq" && Config.refineKey == Config.sttKey)) null
        else neededKeyRow(R.string.row_groq_key, R.string.help_groq_key, Config.refineKey) { Config.groqKey = it },
        Row(Lang.s(R.string.row_stt_language), languageLabel(), Lang.s(R.string.help_stt_language)) { pickLanguage() },
        // Only Whisper takes a hint text.
        if (Config.isDeepgram) null else Row(Lang.s(R.string.row_prompt), Config.prompt.ifBlank { Lang.s(R.string.optional) }, Lang.s(R.string.dlg_prompt)) {
            askText(Lang.s(R.string.dlg_prompt), Config.prompt, false) { Config.prompt = it }
        },
        Row(Lang.s(R.string.row_test_conn), Lang.s(R.string.act_try), Lang.s(R.string.row_test_conn_sub)) { testConnection() }
    )

    private fun listeningRows() = listOf(
        Row(Lang.s(R.string.row_silence), Lang.s(R.string.fmt_seconds, "${Config.silenceMs / 1000.0}"), Lang.s(R.string.help_silence)) { cycleSilence() },
        Row(Lang.s(R.string.row_max_rec), Lang.s(R.string.fmt_seconds, "${Config.maxSeconds}"), Lang.s(R.string.help_max_rec)) { cycleMax() },
        Row(Lang.s(R.string.row_sensitivity), sensitivityLabel(), Lang.s(R.string.help_sensitivity)) { pickSensitivity() },
        Row(Lang.s(R.string.row_source), sourceLabel(Config.audioSource), Lang.s(R.string.help_source)) { pickSource() },
        Row(Lang.s(R.string.row_mic_device), deviceLabel(), Lang.s(R.string.help_mic_device)) { pickDevice() },
        Row(Lang.s(R.string.row_list_devices), Lang.s(R.string.act_show), Lang.s(R.string.row_list_devices_sub)) { showDevices() }
    )

    private fun searchRows() = listOf(
        Row(Lang.s(R.string.row_target), targetShort(Config.searchTarget), targetLabel(Config.searchTarget)) { pickTarget() },
        packageRow(R.string.row_smarttube_pkg, Config.smartTubePkg, AppLauncher.SMARTTUBE_CHOICES, AppLauncher.smartTubePackage(this)) { pickSmartTube() },
        packageRow(R.string.row_nuvio_pkg, Config.nuvioPkg, AppLauncher.NUVIO_CHOICES, AppLauncher.nuvioPackage(this)) { pickNuvio() },
        keyRow(R.string.row_tmdb, R.string.dlg_tmdb, R.string.help_tmdb, Config.tmdbKey) { Config.tmdbKey = it },
        keyRow(R.string.row_yt_key, R.string.dlg_yt_key, R.string.help_yt, Config.youtubeKey) { Config.youtubeKey = it }
    )

    private fun musicRows() = listOf(
        Row(
            Lang.s(R.string.row_music_app), musicShort(), musicStatus(),
            if (musicReady()) Ink.DIM else Ink.WARN
        ) { pickMusicApp() },
        Row(
            Lang.s(R.string.row_music_screen), screenShort(Config.spotifyBackground),
            Lang.s(if (Config.spotifyBackground) R.string.music_screen_bg else R.string.music_screen_show)
        ) {
            choose(
                Lang.s(R.string.dlg_music_screen),
                listOf(Lang.s(R.string.music_screen_bg), Lang.s(R.string.music_screen_show)),
                if (Config.spotifyBackground) 0 else 1
            ) { Config.spotifyBackground = it == 0 }
        },
        Row(
            Lang.s(R.string.row_bitchord_screen), screenShort(Config.bitchordBackground),
            Lang.s(if (Config.bitchordBackground) R.string.bitchord_screen_bg else R.string.bitchord_screen_show)
        ) {
            choose(
                Lang.s(R.string.dlg_bitchord_screen),
                listOf(Lang.s(R.string.bitchord_screen_bg), Lang.s(R.string.bitchord_screen_show)),
                if (Config.bitchordBackground) 0 else 1
            ) { Config.bitchordBackground = it == 0 }
        },
        keyRow(R.string.row_spotify_id, R.string.dlg_spotify_id, R.string.help_spotify, Config.spotifyId) { Config.spotifyId = it },
        keyRow(R.string.row_spotify_secret, R.string.dlg_spotify_secret, R.string.help_spotify, Config.spotifySecret) { Config.spotifySecret = it },
        keyRow(R.string.row_musiclink, R.string.dlg_musiclink, R.string.help_musiclink, Config.musicLinkKey) { Config.musicLinkKey = it }
    )

    private fun appRows() = listOf(
        Row(Lang.s(R.string.row_apps), appsShort(), Lang.s(R.string.help_apps)) { pickApps() },
        Row(Lang.s(R.string.row_weather_city), Config.weatherCity, Lang.s(R.string.help_weather)) {
            askText(Lang.s(R.string.dlg_weather_city), Config.weatherCity, false) { Config.weatherCity = it }
        },
        Row(
            Lang.s(R.string.row_insert_mode),
            Lang.s(if (Config.insertMode == Config.INSERT_REPLACE) R.string.insert_replace else R.string.insert_append),
            Lang.s(R.string.help_insert)
        ) {
            Config.insertMode = if (Config.insertMode == Config.INSERT_REPLACE) Config.INSERT_APPEND else Config.INSERT_REPLACE
            render()
        },
        Row(
            Lang.s(R.string.row_autosubmit), Lang.s(if (Config.autoSubmit) R.string.on else R.string.off), Lang.s(R.string.help_autosubmit)
        ) {
            Config.autoSubmit = !Config.autoSubmit
            render()
        }
    )

    private fun testRows() = listOf(
        testRow(R.string.row_mic_test, Lang.s(R.string.row_mic_test_sub)) {
            startActivity(Intent(this, AssistActivity::class.java).putExtra(AssistActivity.EXTRA_TEST, true))
        },
        testRow(R.string.row_key_test, Lang.s(R.string.row_key_test_sub)) { startActivity(Intent(this, KeyTestActivity::class.java)) },
        testRow(R.string.row_yt_test, Lang.s(R.string.row_yt_test_sub)) { testYouTubeSearch() },
        testRow(R.string.row_media_test, Lang.s(R.string.row_media_test_sub)) { testMediaSearch() },
        testRow(R.string.row_weather_test, Lang.s(R.string.row_weather_test_sub, Config.weatherCity)) { testWeather() },
        testRow(R.string.row_smarttube_test, Lang.s(R.string.row_smarttube_test_sub)) { testSmartTube() },
        Row(Lang.s(R.string.row_nuvio_open), Lang.s(R.string.act_open), Lang.s(R.string.row_nuvio_open_sub)) { openNuvio() }
    )

    private fun testRow(title: Int, help: String, onClick: () -> Unit) = Row(Lang.s(title), Lang.s(R.string.act_try), help, onClick = onClick)

    /** An optional key, shown masked. */
    private fun keyRow(title: Int, dialogTitle: Int, helpText: Int, current: String, onSet: (String) -> Unit) = Row(
        Lang.s(title), if (current.isBlank()) Lang.s(R.string.optional) else maskKey(current), Lang.s(helpText)
    ) { askText(Lang.s(dialogTitle), current, true, onSet) }

    /** A key without which the feature does not work: stands out while it is missing. */
    private fun neededKeyRow(title: Int, helpText: Int, current: String, onSet: (String) -> Unit) = Row(
        Lang.s(title), maskKey(current), Lang.s(helpText), if (current.isBlank()) Ink.WARN else Ink.DIM
    ) { askText(Lang.s(title), current, true, onSet) }

    private fun packageRow(
        title: Int, chosen: String, choices: List<AppLauncher.AppChoice>, resolved: String?, onClick: () -> Unit
    ) = Row(
        Lang.s(title),
        when {
            resolved == null -> Lang.s(R.string.pkg_missing)
            chosen.isEmpty() -> Lang.s(R.string.pkg_auto)
            else -> choices.firstOrNull { it.pkg == chosen }?.label ?: Lang.s(R.string.pkg_custom)
        },
        pkgStatus(chosen, choices, resolved), if (resolved == null) Ink.WARN else Ink.DIM, onClick
    )

    // ------------------------------------------------------------------ short values

    private fun screenShort(background: Boolean) = Lang.s(if (background) R.string.short_screen_bg else R.string.short_screen_show)

    private fun targetShort(id: String): String = when (id) {
        Config.TARGET_SMARTTUBE -> "SmartTube"
        Config.TARGET_NUVIO -> "Nuvio"
        Config.TARGET_WRITE -> Lang.s(R.string.short_write)
        else -> "SmartTube + Nuvio"
    }

    private fun musicShort(): String {
        val now = MusicApps.chosen(this)
        if (now == null || !musicReady()) return Lang.s(R.string.pkg_missing)
        if (Config.musicApp.isEmpty()) return Lang.s(R.string.pkg_auto_named, now.label)
        return if (MusicApps.KNOWN.any { it.id == now.id }) now.label else Lang.s(R.string.pkg_custom)
    }

    private fun musicReady(): Boolean = MusicApps.chosen(this)?.let { MusicApps.isInstalled(this, it) } == true

    private fun appsShort(): String {
        val all = AppIndex.list(this)
        val off = Config.appsOff
        return Lang.s(R.string.fmt_count, all.count { it.pkg !in off }, all.size)
    }

    // ------------------------------------------------------------------ dialogs

    private fun askText(title: String, initial: String, secret: Boolean, onOk: (String) -> Unit) =
        Panels.input(this, title, initial, secret) {
            onOk(it)
            render()
        }

    private fun choose(title: String, items: List<String>, selected: Int, onPick: (Int) -> Unit) =
        Panels.choose(this, title, items, selected) {
            onPick(it)
            render()
        }

    private fun message(title: String, text: String) = Panels.message(this, title, text)

    // ------------------------------------------------------------------ state

    private val targets get() = listOf(
        Config.TARGET_BOTH to Lang.s(R.string.target_both),
        Config.TARGET_SMARTTUBE to Lang.s(R.string.target_smarttube),
        Config.TARGET_NUVIO to Lang.s(R.string.target_nuvio),
        Config.TARGET_WRITE to Lang.s(R.string.target_write)
    )

    private fun targetLabel(id: String): String = targets.firstOrNull { it.first == id }?.second ?: id

    private fun pickTarget() {
        val sel = targets.indexOfFirst { it.first == Config.searchTarget }.coerceAtLeast(0)
        choose(Lang.s(R.string.dlg_target), targets.map { it.second }, sel) { Config.searchTarget = targets[it].first }
    }

    /** Subtitle of the package-selection row: automatic or which package, installed or not. */
    private fun pkgStatus(chosen: String, choices: List<AppLauncher.AppChoice>, resolved: String?): String =
        if (chosen.isEmpty()) {
            if (resolved != null) Lang.s(R.string.pkg_auto_found, resolved) else Lang.s(R.string.pkg_auto_none)
        } else {
            val name = choices.firstOrNull { it.pkg == chosen }?.label ?: Lang.s(R.string.pkg_custom)
            Lang.s(if (resolved != null) R.string.pkg_chosen_installed else R.string.pkg_chosen_missing, name, chosen)
        }

    private fun smartTubeStatus(): String =
        pkgStatus(Config.smartTubePkg, AppLauncher.SMARTTUBE_CHOICES, AppLauncher.smartTubePackage(this))

    private fun nuvioStatus(): String =
        pkgStatus(Config.nuvioPkg, AppLauncher.NUVIO_CHOICES, AppLauncher.nuvioPackage(this))

    /** Pick from the ready-made list, "Automatic", or type a package name by hand. */
    private fun pickPackage(
        title: String, choices: List<AppLauncher.AppChoice>, current: String, onSet: (String) -> Unit
    ) {
        val items = ArrayList<String>()
        items.add(Lang.s(R.string.pkg_item_auto))
        for (c in choices) {
            items.add(Lang.s(if (AppLauncher.isInstalled(this, c.pkg)) R.string.pkg_item_installed else R.string.pkg_item_missing, c.label, c.pkg))
        }
        items.add(Lang.s(R.string.pkg_item_other))
        val sel = when {
            current.isEmpty() -> 0
            else -> choices.indexOfFirst { it.pkg == current }.let { if (it >= 0) it + 1 else items.size - 1 }
        }
        choose(title, items, sel) { i ->
            when {
                i == 0 -> onSet("")
                i <= choices.size -> onSet(choices[i - 1].pkg)
                else -> askText(Lang.s(R.string.pkg_enter_hint, title), current, false) { onSet(it.replace(" ", "")) }
            }
        }
    }

    /** Subtitle of the music app row: automatic (and which app that is now), or the chosen app and whether it is installed. */
    private fun musicStatus(): String {
        val app = MusicApps.forId(Config.musicApp)
        if (app == null) {
            val found = MusicApps.chosen(this)
            return if (found != null) Lang.s(R.string.pkg_auto_found, found.label) else Lang.s(R.string.pkg_auto_none)
        }
        val pkg = MusicApps.packageOf(this, app) ?: app.packages.first()
        val name = if (MusicApps.KNOWN.any { it.id == app.id }) app.label else Lang.s(R.string.pkg_custom)
        return Lang.s(
            if (MusicApps.isInstalled(this, app)) R.string.pkg_chosen_installed else R.string.pkg_chosen_missing,
            name, pkg
        )
    }

    /** Check list of the installed apps: the checked ones can be opened by voice ("Netflix ac", "open Prime Video"). */
    private fun pickApps() {
        val all = AppIndex.list(this, true)
        if (all.isEmpty()) {
            message(Lang.s(R.string.row_apps), Lang.s(R.string.apps_none_found))
            return
        }
        val off = Config.appsOff
        val checked = BooleanArray(all.size) { all[it].pkg !in off }
        val dup = all.groupingBy { it.label.lowercase() }.eachCount()
        val labels = all.map { e ->
            if ((dup[e.label.lowercase()] ?: 0) > 1) e.label + "  (" + e.pkg + ")" else e.label
        }
        Panels.checkList(this, Lang.s(R.string.dlg_apps), labels, checked) { state ->
            // Keep the choice for apps that are not installed right now (they may come back).
            val installed = all.map { it.pkg }.toSet()
            val newOff = HashSet<String>(Config.appsOff.filter { it !in installed })
            for (i in all.indices) if (!state[i]) newOff.add(all[i].pkg)
            Config.appsOff = newOff
            render()
        }
    }

    /** Music app for general music commands ("duman bal cal"): Automatic, one of the known apps, or a package name. */
    private fun pickMusicApp() {
        val known = MusicApps.KNOWN
        val items = ArrayList<String>()
        items.add(Lang.s(R.string.pkg_item_auto))
        for (a in known) {
            val pkg = MusicApps.packageOf(this, a) ?: a.packages.first()
            items.add(Lang.s(if (MusicApps.isInstalled(this, a)) R.string.pkg_item_installed else R.string.pkg_item_missing, a.label, pkg))
        }
        items.add(Lang.s(R.string.pkg_item_other))
        val cur = Config.musicApp
        val sel = when {
            cur.isEmpty() -> 0
            else -> known.indexOfFirst { it.id == cur }.let { if (it >= 0) it + 1 else items.size - 1 }
        }
        val title = Lang.s(R.string.dlg_music_app)
        val set = { v: String -> Config.musicApp = v }
        choose(title, items, sel) { i ->
            when {
                i == 0 -> set("")
                i <= known.size -> set(known[i - 1].id)
                else -> askText(Lang.s(R.string.pkg_enter_hint, title), if (cur.contains('.')) cur else "", false) {
                    set(it.replace(" ", ""))
                }
            }
        }
    }

    private fun pickSmartTube() =
        pickPackage(Lang.s(R.string.dlg_smarttube_pkg), AppLauncher.SMARTTUBE_CHOICES, Config.smartTubePkg) { Config.smartTubePkg = it }

    private fun pickNuvio() =
        pickPackage(Lang.s(R.string.dlg_nuvio_pkg), AppLauncher.NUVIO_CHOICES, Config.nuvioPkg) { Config.nuvioPkg = it }

    private fun testSmartTube() {
        if (!AppLauncher.searchSmartTube(this, Lang.s(R.string.test_query))) message("SmartTube", Lang.s(R.string.msg_smarttube_not_installed))
    }

    private fun openNuvio() {
        if (!AppLauncher.launchNuvio(this)) message("Nuvio", Lang.s(R.string.msg_nuvio_not_installed))
    }

    private fun testMediaSearch() {
        android.widget.Toast.makeText(this, Lang.s(R.string.toast_trying), android.widget.Toast.LENGTH_SHORT).show()
        val key = Config.tmdbKey
        Thread {
            val out = MediaSearch.search("interstellar", key)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val text = when {
                    out.error != null -> Lang.s(R.string.test_failed, out.error ?: "")
                    out.items.isEmpty() -> Lang.s(R.string.test_no_results)
                    else -> Lang.s(R.string.test_media_ok, out.items.size, out.items[0].title, out.items[0].year) +
                            "\n" + Lang.s(R.string.test_source, if (key.isBlank()) "Cinemeta" else "TMDB")
                }
                message(Lang.s(R.string.row_media_test), text)
            }
        }.start()
    }

    private fun testYouTubeSearch() {
        android.widget.Toast.makeText(this, Lang.s(R.string.toast_trying), android.widget.Toast.LENGTH_SHORT).show()
        val key = Config.youtubeKey
        Thread {
            val out = YouTubeSearch.search(Lang.s(R.string.test_yt_query), key)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val text = when {
                    out.error != null -> Lang.s(R.string.test_failed, out.error ?: "")
                    out.videos.isEmpty() -> Lang.s(R.string.test_no_videos)
                    else -> Lang.s(R.string.test_yt_ok, out.videos.size, out.videos[0].title) +
                            "\n" + Lang.s(R.string.test_source, if (key.isBlank()) Lang.s(R.string.test_src_keyless) else "YouTube Data API")
                }
                message(Lang.s(R.string.row_yt_test), text)
            }
        }.start()
    }

    private fun testWeather() {
        android.widget.Toast.makeText(this, Lang.s(R.string.toast_trying), android.widget.Toast.LENGTH_SHORT).show()
        val city = Config.weatherCity
        Thread {
            val out = WeatherClient.fetch(city, 0)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val r = out.report
                val text = when {
                    r != null -> Lang.s(R.string.test_weather_ok, r.place.label(), r.temp, WeatherClient.describe(r.code))
                    out.notFound -> Lang.s(R.string.test_weather_nf, city)
                    else -> Lang.s(R.string.test_failed, out.error ?: "")
                }
                message(Lang.s(R.string.row_weather_test), text)
            }
        }.start()
    }

    private fun micGranted() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMic() {
        if (micGranted()) message(Lang.s(R.string.row_mic_perm), Lang.s(R.string.perm_already))
        else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    private fun secure(name: String): String = try {
        Settings.Secure.getString(contentResolver, name) ?: ""
    } catch (_: Exception) {
        ""
    }

    /** Is this secure setting (a component name) one of this app's services? */
    private fun isOurs(component: String): Boolean = component.startsWith("$packageName/")

    private fun ownerLabel(component: String): String = Lang.s(
        if (isOurs(component)) R.string.this_app else if (component.isBlank()) R.string.unassigned else R.string.other_app
    )

    /** Microphone, assistant key, recognizer and typing service are all set up. */
    private fun allReady(): Boolean = micGranted() && isOurs(secure("assistant")) && isOurs(secure(RECOGNIZER)) && a11yEnabled()

    private fun assistantStatus(): String {
        val v = secure("assistant")
        return when {
            isOurs(v) -> Lang.s(R.string.assist_this)
            v.isBlank() -> Lang.s(R.string.assist_unassigned)
            else -> Lang.s(R.string.assist_other, v.substringBefore('/'))
        }
    }

    private fun recognizerStatus(): String {
        val v = secure(RECOGNIZER)
        return if (isOurs(v) || v.isBlank()) Lang.s(R.string.help_recognizer) else Lang.s(R.string.recog_other, v.substringBefore('/'))
    }

    private fun a11yEnabled(): Boolean = secure(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).contains("$packageName/")

    private fun a11yStatus(): String = when {
        !a11yEnabled() -> Lang.s(R.string.a11y_off)
        InjectorService.instance != null -> Lang.s(R.string.a11y_on)
        else -> Lang.s(R.string.a11y_on_unbound)
    }

    private fun openAccessibility() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            showAdbHelp()
        }
    }

    // ------------------------------------------------------------------ setup without a computer

    private fun offerSetup() = Panels.ask(
        this, Lang.s(R.string.row_setup), Lang.s(R.string.setup_intro),
        listOf(Lang.s(R.string.act_start) to { setUpHere() }, Lang.s(R.string.btn_cancel) to {})
    )

    private fun setUpHere() {
        val title = Lang.s(R.string.row_setup)
        val panel = Panels.busy(this, title, Lang.s(R.string.setup_connecting))
        Thread {
            val result = SelfSetup.run(applicationContext, {
                runOnUiThread {
                    questionOpen = true
                    panel.text(Lang.s(R.string.setup_allow))
                }
            }, {
                runOnUiThread {
                    questionOpen = false
                    panel.text(Lang.s(R.string.setup_running))
                }
            })
            runOnUiThread {
                questionOpen = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                panel.dismiss()
                render()
                val again = Lang.s(R.string.btn_again) to { setUpHere() }
                val close = Lang.s(R.string.btn_close) to {}
                when (result) {
                    SelfSetup.Result.OK ->
                        if (Config.sttKey.isNotBlank()) message(title, Lang.s(R.string.setup_done))
                        else Panels.ask(
                            this, title, Lang.s(R.string.setup_done) + "\n\n" + Lang.s(R.string.setup_key_next),
                            listOf(Lang.s(R.string.btn_from_phone) to { enterFromPhone() }, Lang.s(R.string.btn_later) to {})
                        )
                    SelfSetup.Result.NOT_BOUND -> message(title, Lang.s(R.string.setup_not_bound))
                    SelfSetup.Result.DEBUGGING_OFF -> Panels.ask(
                        this, title, Lang.s(R.string.setup_debugging_off),
                        listOf(Lang.s(R.string.btn_open_settings) to { openDeviceSettings() }, again) // Back closes; a third button does not fit
                    )
                    SelfSetup.Result.UNSUPPORTED -> message(title, Lang.s(R.string.setup_unsupported))
                    SelfSetup.Result.NOT_ALLOWED -> Panels.ask(this, title, Lang.s(R.string.setup_not_allowed), listOf(again, close))
                    SelfSetup.Result.FAILED -> Panels.ask(this, title, Lang.s(R.string.setup_failed), listOf(again, close))
                }
            }
        }.start()
    }

    /** Shows a QR code, and the address and the code to type, for the page of [PhoneSetup]; the page exists only while this panel is open. */
    private fun enterFromPhone() {
        val title = Lang.s(R.string.row_phone)
        lateinit var panel: Panels.Progress
        val phone = try {
            PhoneSetup { end ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    panel.dismiss()
                    render()
                    message(title, Lang.s(if (end == PhoneSetup.End.SAVED) R.string.phone_saved_tv else R.string.phone_too_many))
                }
            }
        } catch (_: java.io.IOException) {
            message(title, Lang.s(R.string.phone_no_network))
            return
        }
        phonePage = phone
        panel = Panels.picture(this, title, Lang.s(R.string.phone_scan), QrView(this, phone.link, 5.5f), phoneText(phone)) {
            phone.close()
            phonePage = null
        }
        phonePanel = panel
        phone.start()
    }

    /** The address and the code large enough to read from the sofa. */
    private fun phoneText(phone: PhoneSetup): CharSequence {
        val address = phone.address.removePrefix("http://")
        val code = phone.code.chunked(3).joinToString(" ")
        val text = android.text.SpannableString(Lang.s(R.string.phone_steps, address, code))
        for (part in listOf(address, code)) {
            val at = text.indexOf(part)
            text.setSpan(android.text.style.RelativeSizeSpan(1.3f), at, at + part.length, 0)
            text.setSpan(android.text.style.ForegroundColorSpan(Ink.ACCENT), at, at + part.length, 0)
        }
        return text
    }

    override fun onStop() {
        super.onStop()
        // Another app is in front: the page must not stay reachable.
        if (phonePage != null) phonePanel?.dismiss()
    }

    /** Developer options if they are unlocked, otherwise the main settings, where "About" leads to them. */
    private fun openDeviceSettings() {
        val unlocked = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val actions = listOfNotNull(
            if (unlocked) Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS else null, Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS
        )
        for (action in actions) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------------ update

    /** Runs [work] outside the main thread behind a [title] panel; [done] gets the result, or null after an error (shown here). */
    private fun <T : Any> background(title: String, text: String, work: (Panels.Progress) -> T, done: (T) -> Unit) {
        val panel = Panels.busy(this, title, text)
        Thread {
            var error = ""
            val result = try {
                work(panel)
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
                null
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                panel.dismiss()
                if (result == null) message(title, Lang.s(R.string.test_failed, error)) else done(result)
            }
        }.start()
    }

    private fun checkForUpdate() {
        val title = Lang.s(R.string.row_update)
        val now = Updater.installed(this)
        background(title, Lang.s(R.string.update_checking), { Updater.latest() }) { r ->
            when {
                !Updater.isNewer(r.version, now) -> message(title, Lang.s(R.string.update_none, now))
                r.apkUrl == null -> message(title, Lang.s(R.string.update_no_file, r.version))
                else -> Panels.ask(
                    this, Lang.s(R.string.update_new, r.version), Lang.s(R.string.update_keeps) + "\n\n" + plainNotes(r.notes),
                    listOf(Lang.s(R.string.btn_update) to { if (Updater.mayInstall(this)) downloadUpdate(r) else askInstallPermission() }, Lang.s(R.string.btn_later) to {})
                )
            }
        }
    }

    /**
     * Before the download, because Android closes the app when this permission is given: the screen is then built again
     * and goes on with the update by itself ([updateWaits]).
     */
    private fun askInstallPermission() = Panels.ask(
        this, Lang.s(R.string.row_update), Lang.s(R.string.update_permission, Lang.s(R.string.app_name)),
        listOf(Lang.s(R.string.btn_open_settings) to {
            updateWaits = true
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                openDeviceSettings()
            }
        }, Lang.s(R.string.btn_later) to {})
    )

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(UPDATE_WAITS, updateWaits)
    }

    /** The release notes without their Markdown signs. */
    private fun plainNotes(notes: String): String {
        val lines = notes.replace("\r", "").lines().map { line ->
            line.trim().trimStart('#', ' ').replace(Regex("^[-*] "), "• ").replace("**", "").replace("`", "")
                .replace(Regex("!?\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().let { if (it.length > 700) it.take(700).trimEnd() + "…" else it }
    }

    private fun downloadUpdate(r: Updater.Release) {
        val title = Lang.s(R.string.update_new, r.version)
        val app = applicationContext
        Updater.onQuestion = { startActivity(it) }
        Updater.onFailed = { error ->
            if (error != null && !isFinishing && !isDestroyed) message(title, Lang.s(R.string.test_failed, error))
        }
        background(title, Lang.s(R.string.update_loading, Lang.pct(0)), { panel ->
            val file = Updater.download(app, r) { runOnUiThread { panel.text(Lang.s(R.string.update_loading, Lang.pct(it))) } }
            Updater.check(app, file).also { if (it == Updater.Check.OK) Updater.install(app, file) else file.delete() }
        }) { check ->
            when (check) {
                Updater.Check.OK -> {} // Android's own question comes up now.
                Updater.Check.OTHER_SIGNATURE -> message(title, Lang.s(R.string.update_other_signature))
                Updater.Check.NOT_NEWER -> message(title, Lang.s(R.string.update_none, Updater.installed(this)))
                Updater.Check.BROKEN -> message(title, Lang.s(R.string.test_failed, Lang.s(R.string.update_broken)))
            }
        }
    }

    override fun onDestroy() {
        Updater.onQuestion = null
        Updater.onFailed = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ API settings

    private fun maskKey(k: String): String = when {
        k.isBlank() -> Lang.s(R.string.not_set)
        k.length <= 8 -> "••••••••"
        else -> k.take(4) + "••••••••" + k.takeLast(4)
    }

    private fun pickProvider() {
        val labels = Config.presets.map { it.label }
        val cur = Config.presets.indexOfFirst { it.id == Config.provider }.coerceAtLeast(0)
        choose(Lang.s(R.string.row_provider), labels, cur) { i ->
            Config.selectProvider(Config.presets[i].id)
        }
    }

    private fun pickModel() {
        val models = Config.preset(Config.provider).models
        val items = models + Lang.s(R.string.model_other)
        choose("Model", items, models.indexOf(Config.model)) { i ->
            if (i < models.size) Config.model = models[i]
            else askText(Lang.s(R.string.dlg_model_name), Config.model, false) { Config.model = it }
        }
    }

    private fun refineLabel(model: String): String = when (model) {
        Config.REFINE_BEST -> Lang.s(R.string.refine_best)
        Config.REFINE_FAST -> Lang.s(R.string.refine_fast)
        Config.REFINE_OFF -> Lang.s(R.string.off)
        else -> model // set over adb
    }

    private fun pickRefine() {
        val models = listOf(Config.REFINE_BEST, Config.REFINE_FAST, Config.REFINE_OFF)
        choose(Lang.s(R.string.row_refine), models.map { refineLabel(it) }, models.indexOf(Config.refineModel)) {
            Config.refineModel = models[it]
        }
    }

    private val languages get() = listOf(
        Lang.s(R.string.lang_tr) to "tr", Lang.s(R.string.lang_en) to "en", Lang.s(R.string.lang_de) to "de",
        Lang.s(R.string.lang_fr) to "fr", Lang.s(R.string.lang_es) to "es", Lang.s(R.string.lang_ar) to "ar",
        Lang.s(R.string.lang_ru) to "ru", Lang.s(R.string.lang_auto) to ""
    )

    private fun languageLabel(): String =
        if (Config.isDeepgram && Config.language.isEmpty()) Lang.s(R.string.lang_multi)
        else if (Config.isDeepgram) deepgramLanguages.firstOrNull { it.second == Config.language }?.first ?: Config.language
        else if (!Config.languageChosen || Config.language == Config.LANG_MULTI) Lang.s(R.string.lang_tr_en)
        else languages.firstOrNull { it.second == Config.language }?.first ?: Config.language

    /** Deepgram hears Turkish and English mixed ("multi"), or one language. */
    private val deepgramLanguages get() =
        listOf(Lang.s(R.string.lang_multi) to Config.LANG_MULTI) + languages.filter { it.second.isNotEmpty() }

    private fun pickLanguage() {
        if (Config.isDeepgram) {
            val items = deepgramLanguages
            val cur = items.indexOfFirst { it.second == Config.language }.coerceAtLeast(0)
            choose(Lang.s(R.string.row_stt_language), items.map { it.first }, cur) { Config.language = items[it].second }
            return
        }
        // First choice: nothing chosen, the assistant key understands both languages (see Config.assistLanguage).
        val cur = if (Config.languageChosen) languages.indexOfFirst { it.second == Config.language } + 1 else 0 // multi: 0 too
        choose(Lang.s(R.string.row_stt_language), listOf(Lang.s(R.string.lang_tr_en)) + languages.map { it.first }, cur) {
            if (it == 0) Config.clearLanguage() else Config.language = languages[it - 1].second
        }
    }

    private fun uiLanguageLabel(): String = when (Config.uiLanguage) {
        "tr" -> "Türkçe"
        "en" -> "English"
        else -> Lang.s(R.string.ui_lang_auto)
    }

    private fun pickUiLanguage() {
        val ids = listOf(Lang.AUTO, "tr", "en")
        val items = listOf(Lang.s(R.string.ui_lang_auto), "Türkçe", "English")
        choose(Lang.s(R.string.row_ui_language), items, ids.indexOf(Config.uiLanguage).coerceAtLeast(0)) { Config.uiLanguage = ids[it] }
    }

    private fun testConnection() {
        val wait = Panels.busy(this, Lang.s(R.string.dlg_testing), Lang.s(R.string.dlg_testing_msg))
        Thread {
            val r = SttClient.ping(Config.baseUrl, Config.sttKey, Config.model, Config.language)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                wait.dismiss()
                when (r) {
                    is SttClient.Result.Ok -> message(Lang.s(R.string.dlg_conn_ok), Lang.s(R.string.dlg_conn_ok_msg))
                    is SttClient.Result.Err -> message(Lang.s(R.string.dlg_conn_fail), r.message)
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ listening settings

    private fun cycleSilence() {
        val v = listOf(800, 1200, 1800, 2500)
        Config.silenceMs = v[(v.indexOf(Config.silenceMs) + 1) % v.size]
        render()
    }

    private fun cycleMax() {
        val v = listOf(10, 15, 30)
        Config.maxSeconds = v[(v.indexOf(Config.maxSeconds) + 1) % v.size]
        render()
    }

    private val sensitivities get() = listOf(
        Lang.s(R.string.sens_very) to 120, Lang.s(R.string.sens_high) to 250, Lang.s(R.string.sens_normal) to 500, Lang.s(R.string.sens_low) to 900
    )

    private fun sensitivityLabel(): String =
        sensitivities.firstOrNull { it.second == Config.vadThreshold }?.first ?: Lang.s(R.string.sens_custom, Config.vadThreshold)

    private fun pickSensitivity() {
        val cur = sensitivities.indexOfFirst { it.second == Config.vadThreshold }
        choose(Lang.s(R.string.row_sensitivity), sensitivities.map { it.first }, cur) {
            Config.vadThreshold = sensitivities[it].second
        }
    }

    private val sources get() = listOf(
        Config.SOURCE_VOICE_RECOGNITION to Lang.s(R.string.src_voice_rec),
        Config.SOURCE_MIC to Lang.s(R.string.src_mic),
        Config.SOURCE_VOICE_COMMUNICATION to Lang.s(R.string.src_comm),
        Config.SOURCE_UNPROCESSED to Lang.s(R.string.src_raw)
    )

    private fun sourceLabel(id: String): String = sources.firstOrNull { it.first == id }?.second ?: id

    private fun pickSource() {
        val cur = sources.indexOfFirst { it.first == Config.audioSource }
        choose(Lang.s(R.string.row_source), sources.map { it.second }, cur) { Config.audioSource = sources[it].first }
    }

    private fun inputDevices(): List<AudioDeviceInfo> {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        return am.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
    }

    private fun typeName(t: Int): String = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> Lang.s(R.string.dev_builtin)
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth (SCO)"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth (A2DP)"
        AudioDeviceInfo.TYPE_USB_DEVICE -> Lang.s(R.string.dev_usb)
        AudioDeviceInfo.TYPE_USB_HEADSET -> Lang.s(R.string.dev_usb_headset)
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> Lang.s(R.string.dev_line)
        AudioDeviceInfo.TYPE_TELEPHONY -> Lang.s(R.string.dev_phone)
        AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> Lang.s(R.string.dev_submix)
        AudioDeviceInfo.TYPE_BUS -> "Bus"
        else -> Lang.s(R.string.dev_type, t)
    }

    private fun describe(d: AudioDeviceInfo): String =
        "${typeName(d.type)} • ${d.productName} (#${d.id})"

    private fun deviceLabel(): String {
        if (Config.inputDeviceId == 0) return Lang.s(R.string.dev_default)
        val d = inputDevices().firstOrNull { it.id == Config.inputDeviceId }
        return if (d != null) describe(d) else Lang.s(R.string.dev_missing, Config.inputDeviceId)
    }

    private fun pickDevice() {
        val devs = inputDevices()
        val items = listOf(Lang.s(R.string.dev_default)) + devs.map { describe(it) }
        val cur = if (Config.inputDeviceId == 0) 0 else (devs.indexOfFirst { it.id == Config.inputDeviceId } + 1)
        choose(Lang.s(R.string.row_mic_device), items, cur) { i ->
            Config.inputDeviceId = if (i == 0) 0 else devs[i - 1].id
        }
    }

    private fun showDevices() {
        val devs = inputDevices()
        val text = if (devs.isEmpty()) Lang.s(R.string.dev_none) else devs.joinToString("\n") { describe(it) }
        message(Lang.s(R.string.dlg_devices), text + "\n\n" + Lang.s(R.string.dev_note))
    }

    // ------------------------------------------------------------------ adb help

    private fun showAdbHelp() {
        val pkg = packageName
        val text = Lang.s(R.string.adb_easy) + "\n\n" +
                Lang.s(R.string.adb_manual) + "\n" +
                "pm grant $pkg android.permission.RECORD_AUDIO\n" +
                "settings put secure assistant $pkg/$pkg.AssistService\n" +
                "settings put secure voice_interaction_service $pkg/$pkg.AssistService\n" +
                "settings put secure voice_recognition_service $pkg/$pkg.CloudRecognitionService\n" +
                "settings put secure enabled_accessibility_services $pkg/$pkg.InjectorService\n" +
                "settings put secure accessibility_enabled 1"
        message(Lang.s(R.string.dlg_setup_cmds), text)
    }

    private companion object {
        /** Settings.Secure key of the system speech recognizer. */
        const val RECOGNIZER = "voice_recognition_service"
        const val UPDATE_WAITS = "updateWaits"
    }
}

package com.techschedule.widget

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var activeDay = ScheduleRepository.todayKey()
    private var simulatedTime = "11:05"
    private var showAppearance = true
    private var showBells = false
    private var editingLessonId: String? = null
    private var parserDay = ScheduleRepository.todayKey()
    private var parserMode = "list"
    private var selectedPhotoBitmap: Bitmap? = null
    private var selectedPhotoBase64: String? = null
    private var isAnalyzingPhoto = false
    private var parserError: String? = null
    private var parserSummary: String? = null
    private var parserDetectedDate: String? = null
    private var parsedPreview: List<ParsedChangeItem> = emptyList()

    private val pickPhotoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            handlePickedPhotoUri(uri)
        }
    }

    private lateinit var rootScroll: ScrollView
    private lateinit var previewCardAnchor: LinearLayout
    private lateinit var editorCardAnchor: LinearLayout
    private lateinit var parserCardAnchor: LinearLayout

    // Dynamic section containers so typing inside EditTexts never destroys focus
    private lateinit var previewDayBar: LinearLayout
    private lateinit var previewPresetsRow: LinearLayout
    private lateinit var previewTimeBtnText: TextView
    private lateinit var previewSettingsBtn: TextView
    private lateinit var appearanceBox: LinearLayout
    private lateinit var previewWidgetHost: FrameLayout
    private var livePreviewGlassBg: GradientDrawable? = null

    private lateinit var editorHeaderActions: LinearLayout
    private lateinit var editorDayBar: LinearLayout
    private lateinit var lessonsListContainer: LinearLayout
    private lateinit var bellsToggleChevron: TextView
    private lateinit var bellsListContainer: LinearLayout

    private lateinit var parserDayBar: LinearLayout
    private lateinit var parserModeBar: LinearLayout
    private lateinit var parserUploadSlot: FrameLayout
    private lateinit var parserInput: EditText
    private lateinit var parserAnalyzeBtn: TextView
    private lateinit var parserErrorTv: TextView
    private lateinit var parserResultBox: LinearLayout
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        WidgetCustomizerHelper.handleActivityResult(this, requestCode, resultCode, data)
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Default simulated time to real current clock if during school day
        val cal = Calendar.getInstance()
        simulatedTime = String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0E1013"))
        }

        // Sticky-style Top Header (matches web demo header minus "Скачать проект")
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#111419"))
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val brand = TextView(this).apply {
            text = "ТехРасписание"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(brand)

        listOf(
            "Виджет" to { scrollToSection(previewCardAnchor) },
            "Неделя" to { scrollToSection(editorCardAnchor) },
            "Замены" to { scrollToSection(parserCardAnchor) }
        ).forEach { (label, action) ->
            val navTv = TextView(this).apply {
                text = label
                textSize = 12.5f
                setTextColor(Color.parseColor("#9BA3B2"))
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener { action() }
            }
            topBar.addView(navTv)
        }
        root.addView(topBar)
        root.addView(hairline("#14FFFFFF"))

        // Main Scrollable Canvas
        rootScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val feed = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }

        previewCardAnchor = buildPreviewCard()
        editorCardAnchor = buildScheduleEditorCard()
        parserCardAnchor = buildQuickParserCard()

        feed.addView(previewCardAnchor)
        feed.addView(spacer(14))
        feed.addView(editorCardAnchor)
        feed.addView(spacer(14))
        feed.addView(parserCardAnchor)

        rootScroll.addView(feed)
        root.addView(rootScroll)
        setContentView(root)

        renderAll()
    }

    private fun scrollToSection(target: View) {
        rootScroll.post {
            rootScroll.smoothScrollTo(0, target.top)
        }
    }

    private fun renderAll() {
        renderPreviewControls()
        renderAppearanceBox()
        renderLiveWidgetPreview()
        renderScheduleHeaderAndDays()
        renderLessonsList()
        renderBellsList()
        renderParserDays()
        renderParserPreview()
    }

    // =========================================================================
    // CARD 1: LIVE WIDGET 4x2 PREVIEW + APPEARANCE CONTROLS (HomescreenSimulator)
    // =========================================================================
    private fun buildPreviewCard(): LinearLayout {
        val card = makeSectionCard()

        // Title
        val title = TextView(this).apply {
            text = "Виджет 4×2 на рабочем столе"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val subtitle = TextView(this).apply {
            text = "Тёмное полупрозрачное стекло Samsung · перелистывание списка справа"
            textSize = 12f
            setTextColor(Color.parseColor("#8E97A6"))
            setPadding(0, dp(3), 0, dp(12))
        }
        card.addView(title)
        card.addView(subtitle)
        card.addView(hairline("#12FFFFFF"))

        // Day Bar + Time Controls
        previewDayBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect("#0E1013", 12f, "#12FFFFFF")
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(previewDayBar)

        val timeActionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val timeBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedRect("#0E1013", 11f, "#12FFFFFF")
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { openPreviewTimePicker() }
        }
        val clockIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_ui_clock)
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(6) }
        }
        previewTimeBtnText = TextView(this).apply {
            text = simulatedTime
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
        }
        timeBtn.addView(clockIcon)
        timeBtn.addView(previewTimeBtnText)

        val nowBtn = TextView(this).apply {
            text = "Сейчас"
            textSize = 12f
            setTextColor(Color.parseColor("#D1D6E0"))
            background = roundedRect("#22262E", 11f, "#12FFFFFF")
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(6) }
            setOnClickListener {
                val cal = Calendar.getInstance()
                simulatedTime = String.format(
                    Locale.US,
                    "%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                activeDay = ScheduleRepository.todayKey()
                renderPreviewControls()
                renderLiveWidgetPreview()
                renderScheduleHeaderAndDays()
                renderLessonsList()
            }
        }

        previewSettingsBtn = TextView(this).apply {
            text = "Настройки вида"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(6)
            }
            setOnClickListener {
                showAppearance = !showAppearance
                renderPreviewControls()
                appearanceBox.visibility = if (showAppearance) View.VISIBLE else View.GONE
            }
        }

        timeActionRow.addView(timeBtn)
        timeActionRow.addView(nowBtn)
        timeActionRow.addView(previewSettingsBtn)
        card.addView(timeActionRow)

        // Quick Time Presets Row (scrollable horizontally)
        val presetsScroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        previewPresetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        presetsScroller.addView(previewPresetsRow)
        card.addView(presetsScroller)

        // Collapsible Appearance Box
        appearanceBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect("#0E1013", 12f, "#12FFFFFF")
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(appearanceBox)

        // Live 4x2 Widget Stage (Neutral Samsung Wallpaper Silver-Grey Backdrop)
        val stage = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#8C9096"),
                    Color.parseColor("#6D7176"),
                    Color.parseColor("#82868B")
                )
            ).apply {
                cornerRadius = dpF(16f)
                setStroke(1, Color.parseColor("#18FFFFFF"))
            }
            setPadding(dp(12), dp(16), dp(12), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        previewWidgetHost = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(186)
            )
            post {
                val w = width
                if (w > 0) {
                    val targetH = (w / 1.77f).toInt().coerceIn(dp(168), dp(224))
                    if (layoutParams.height != targetH) {
                        layoutParams = layoutParams.apply { height = targetH }
                    }
                }
            }
        }
        stage.addView(previewWidgetHost)
        card.addView(stage)

        val hint = TextView(this).apply {
            text = "Стрелки ▲ / ▼ или скролл справа перелистывают остальные уроки дня"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#8E97A6"))
            setPadding(0, dp(8), 0, 0)
        }
        card.addView(hint)

        return card
    }

    private fun renderPreviewControls() {
        previewTimeBtnText.text = simulatedTime

        previewSettingsBtn.setTextColor(if (showAppearance) Color.WHITE else Color.parseColor("#D1D6E0"))
        previewSettingsBtn.background = roundedRect(
            if (showAppearance) "#262B35" else "#22262E",
            11f,
            if (showAppearance) "#33FFFFFF" else "#12FFFFFF"
        )

        previewDayBar.removeAllViews()
        ScheduleRepository.DAY_KEYS.forEach { dk ->
            val active = dk == activeDay
            val btn = TextView(this).apply {
                text = ScheduleRepository.DAY_SHORT[dk]
                textSize = 12.5f
                gravity = Gravity.CENTER
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else Color.parseColor("#9BA3B2"))
                background = roundedRect(if (active) "#2D323B" else "#00000000", 8f)
                setPadding(0, dp(7), 0, dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeDay = dk
                    editingLessonId = null
                    renderPreviewControls()
                    renderLiveWidgetPreview()
                    renderScheduleHeaderAndDays()
                    renderLessonsList()
                }
            }
            previewDayBar.addView(btn)
        }

        previewPresetsRow.removeAllViews()
        val presets = listOf(
            "07:55" to "До 1-го",
            "08:25" to "1 урок",
            "10:38" to "Перемена",
            "11:05" to "4 урок",
            "13:35" to "7 урок",
            "15:40" to "После"
        )
        presets.forEach { (timeStr, titleStr) ->
            val active = simulatedTime == timeStr
            val chip = TextView(this).apply {
                text = "$titleStr ($timeStr)"
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setTextColor(if (active) Color.WHITE else Color.parseColor("#9BA3B2"))
                background = roundedRect(if (active) "#26FFFFFF" else "#0AFFFFFF", 8f)
                setPadding(dp(9), dp(5), dp(9), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    simulatedTime = timeStr
                    renderPreviewControls()
                    renderLiveWidgetPreview()
                }
            }
            previewPresetsRow.addView(chip)
        }
    }

    private fun renderAppearanceBox() {
        appearanceBox.visibility = if (showAppearance) View.VISIBLE else View.GONE
        appearanceBox.removeAllViews()

        val rootJson = ScheduleRepository.loadJson(this)
        val curAlphaPct = (ScheduleRepository.getGlassOpacity(rootJson) * 100).toInt().coerceIn(15, 95)
        val curCount = ScheduleRepository.getMaxUpcomingCount(rootJson)
        val curNums = ScheduleRepository.showLessonNumbers(rootJson)
        val curStyle = ScheduleRepository.getLeftCardStyle(rootJson)

        // 1. Opacity Slider + Quick % Buttons
        val opHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val opTitle = TextView(this).apply {
            text = "Непрозрачность чёрного фона"
            textSize = 12f
            setTextColor(Color.parseColor("#C6CCD6"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val opPctLabel = TextView(this).apply {
            text = "$curAlphaPct%"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
        }
        opHeader.addView(opTitle)
        opHeader.addView(opPctLabel)
        appearanceBox.addView(opHeader)

        val opSeek = SeekBar(this).apply {
            max = 80
            progress = (curAlphaPct - 15).coerceIn(0, 80)
            setPadding(0, dp(8), 0, dp(4))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val pct = 15 + p
                    opPctLabel.text = "$pct%"
                    val a = ((pct / 100f) * 255).toInt().coerceIn(38, 245)
                    livePreviewGlassBg?.setColor(Color.argb(a, 24, 26, 31))
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val pct = 15 + (sb?.progress ?: 41)
                    ScheduleRepository.updateAppearance(this@MainActivity) {
                        it.put("glassOpacity", pct / 100.0)
                    }
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAppearanceBox()
                    renderLiveWidgetPreview()
                }
            })
        }
        appearanceBox.addView(opSeek)

        val opPresetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(12))
        }
        listOf(50, 55, 60, 75).forEach { pct ->
            val active = curAlphaPct == pct
            val btn = TextView(this).apply {
                text = "$pct%"
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setTextColor(if (active) Color.WHITE else Color.parseColor("#8E97A6"))
                background = roundedRect(if (active) "#33FFFFFF" else "#0DFFFFFF", 6f)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    ScheduleRepository.updateAppearance(this@MainActivity) {
                        it.put("glassOpacity", pct / 100.0)
                    }
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAppearanceBox()
                    renderLiveWidgetPreview()
                }
            }
            opPresetsRow.addView(btn)
        }
        appearanceBox.addView(opPresetsRow)

        // 2. Count 1-10 Stepper + Slider
        val cntHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cntTitle = TextView(this).apply {
            text = "Уроков справа (1–10)"
            textSize = 12f
            setTextColor(Color.parseColor("#C6CCD6"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cntValTv = TextView(this).apply {
            text = "$curCount"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
        }
        cntHeader.addView(cntTitle)
        cntHeader.addView(cntValTv)
        appearanceBox.addView(cntHeader)

        val cntRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(12))
        }
        val minusBtn = TextView(this).apply {
            text = "−"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedRect("#1C2027", 8f, "#14FFFFFF")
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener {
                val next = (curCount - 1).coerceAtLeast(1)
                ScheduleRepository.updateAppearance(this@MainActivity) { it.put("maxUpcomingCount", next) }
                ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                renderAppearanceBox()
                renderLiveWidgetPreview()
            }
        }
        val cntSeek = SeekBar(this).apply {
            max = 9
            progress = (curCount - 1).coerceIn(0, 9)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(8), 0, dp(8), 0)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    cntValTv.text = "${1 + p}"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val next = 1 + (sb?.progress ?: 3)
                    ScheduleRepository.updateAppearance(this@MainActivity) { it.put("maxUpcomingCount", next) }
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAppearanceBox()
                    renderLiveWidgetPreview()
                }
            })
        }
        val plusBtn = TextView(this).apply {
            text = "+"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedRect("#1C2027", 8f, "#14FFFFFF")
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener {
                val next = (curCount + 1).coerceAtMost(10)
                ScheduleRepository.updateAppearance(this@MainActivity) { it.put("maxUpcomingCount", next) }
                ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                renderAppearanceBox()
                renderLiveWidgetPreview()
            }
        }
        cntRow.addView(minusBtn)
        cntRow.addView(cntSeek)
        cntRow.addView(plusBtn)
        appearanceBox.addView(cntRow)

        appearanceBox.addView(hairline("#10FFFFFF"))

        // 3. Left Style Selector
        val styleTitle = TextView(this).apply {
            text = "Стиль левого блока"
            textSize = 12f
            setTextColor(Color.parseColor("#B6BECB"))
            setPadding(0, dp(10), 0, dp(6))
        }
        appearanceBox.addView(styleTitle)

        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "charcoal" to "Единый фон",
            "black-glass" to "Выделенный",
            "weather-blue" to "Синий"
        ).forEach { (key, label) ->
            val active = curStyle == key
            val b = TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.WHITE else Color.parseColor("#8E97A6"))
                background = roundedRect(
                    if (active) "#262B35" else "#16191F",
                    8f,
                    if (active) "#40FFFFFF" else "#10FFFFFF"
                )
                setPadding(dp(6), dp(7), dp(6), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    ScheduleRepository.updateAppearance(this@MainActivity) { it.put("leftCardStyle", key) }
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAppearanceBox()
                    renderLiveWidgetPreview()
                }
            }
            styleRow.addView(b)
        }
        appearanceBox.addView(styleRow)

        // 4. Lesson Numbers Switch
        val numTitle = TextView(this).apply {
            text = "Номера уроков в списке"
            textSize = 12f
            setTextColor(Color.parseColor("#B6BECB"))
            setPadding(0, dp(10), 0, dp(6))
        }
        appearanceBox.addView(numTitle)

        val numRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(false to "Без номеров", true to "С номерами").forEach { (show, label) ->
            val active = curNums == show
            val b = TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.WHITE else Color.parseColor("#8E97A6"))
                background = roundedRect(
                    if (active) "#262B35" else "#16191F",
                    8f,
                    if (active) "#40FFFFFF" else "#10FFFFFF"
                )
                setPadding(dp(6), dp(7), dp(6), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    ScheduleRepository.updateAppearance(this@MainActivity) { it.put("showLessonNumber", show) }
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAppearanceBox()
                    renderLiveWidgetPreview()
                }
            }
            numRow.addView(b)
        }
        appearanceBox.addView(numRow)
                WidgetCustomizerHelper.appendCustomizerControls(this, appearanceBox) {
            renderAppearanceBox()
            renderLiveWidgetPreview()
        }
    }

    private fun renderLiveWidgetPreview() {
        previewWidgetHost.removeAllViews()

        val rootJson = ScheduleRepository.loadJson(this)
        val alpha255 = (ScheduleRepository.getGlassOpacity(rootJson) * 255).toInt().coerceIn(38, 245)
        val leftStyle = ScheduleRepository.getLeftCardStyle(rootJson)
        val showNums = ScheduleRepository.showLessonNumbers(rootJson)
        val timeline = ScheduleRepository.computeTimeline(this, activeDay, ScheduleRepository.toMin(simulatedTime))

        val glassDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(26f)
            setColor(Color.argb(alpha255, 24, 26, 31))
        }
        livePreviewGlassBg = glassDrawable

        val widgetBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = glassDrawable
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // LEFT COLUMN: Strict 18dp top anchor, centered hero, fixed bottom footer
        val leftPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.90f)
            when (leftStyle) {
                "weather-blue" -> {
                    background = roundedRect("#DD4E689A", 16f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                "black-glass" -> {
                    background = roundedRect("#30000000", 16f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                else -> {
                    setPadding(dp(4), dp(4), dp(8), dp(4))
                }
            }
        }

        val hero = timeline.hero
        val statusTv = TextView(this).apply {
            text = if (hero != null) timeline.statusKicker else (ScheduleRepository.DAY_FULL[activeDay] ?: "Пн")
            textSize = 11.5f
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (leftStyle == "weather-blue") Color.parseColor("#DCE5F6") else Color.parseColor("#B4B8C0"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(20))
        }
        leftPanel.addView(statusTv)

        val heroMid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setOnClickListener {
                if (hero != null) {
                    editingLessonId = hero.lesson.id
                    renderLessonsList()
                }
                scrollToSection(editorCardAnchor)
            }
        }

        val heroIconWrap = FrameLayout(this).apply {
            background = ovalShape("#26FFFFFF")
            setPadding(dp(7), dp(7), dp(7), dp(7))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
        }
        val heroIcon = ImageView(this).apply {
            setImageResource(
                if (hero != null) ScheduleRepository.iconResFor(hero.lesson.icon)
                else R.drawable.ic_subj_default
            )
        }
        heroIconWrap.addView(heroIcon)

        val heroTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(8)
            }
        }
        val heroTitle = TextView(this).apply {
            text = hero?.lesson?.shortName ?: "На сегодня всё"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
        }
        heroTextCol.addView(heroTitle)

        if (hero != null && hero.lesson.room.isNotBlank()) {
            val roomTv = TextView(this).apply {
                text = "каб. ${hero.lesson.room}"
                textSize = 10.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#A2A6AE"))
            }
            heroTextCol.addView(roomTv)
        } else if (hero == null) {
            val doneTv = TextView(this).apply {
                text = "Уроки закончились"
                textSize = 10.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#A2A6AE"))
            }
            heroTextCol.addView(doneTv)
        }

        heroMid.addView(heroIconWrap)
        heroMid.addView(heroTextCol)
        leftPanel.addView(heroMid)

        val heroTimeTv = TextView(this).apply {
            text = if (hero != null) "${hero.bell.start}–${hero.bell.end}" else simulatedTime
            textSize = 14f
            maxLines = 1
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        leftPanel.addView(heroTimeTv)

        val cdTv = TextView(this).apply {
            text = if (hero != null) timeline.countdownLabel else "Отдых до завтра"
            textSize = 11f
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (leftStyle == "weather-blue") Color.parseColor("#DCE5F6") else Color.parseColor("#B4B8C0"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(16)).apply {
                topMargin = dp(2)
            }
        }
        leftPanel.addView(cdTv)

        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = timeline.progressPercent.coerceIn(0, 100)
            progressDrawable = resources.getDrawable(R.drawable.widget_progress_drawable, null)
            visibility = if (hero != null) View.VISIBLE else View.INVISIBLE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(5)
            ).apply {
                topMargin = dp(5)
            }
        }
        leftPanel.addView(pb)

        widgetBox.addView(leftPanel)

        // SUBTLE VERTICAL DIVIDER
        widgetBox.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#1AFFFFFF"))
            layoutParams = LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                setMargins(dp(8), dp(2), dp(10), dp(2))
            }
        })

        // RIGHT COLUMN: Fixed 22dp header + uniform 30dp grid rows
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.18f)
        }

        val rightScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(2)
            }
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE) {
                    v.parent.requestDisallowInterceptTouchEvent(true)
                }
                false
            }
        }

        val rightHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(22))
        }
        val rightTitle = TextView(this).apply {
            text = timeline.rightTitle
            textSize = 12.5f
            maxLines = 1
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        rightHeader.addView(rightTitle)

        if (timeline.upcoming.size > 4) {
            val upBtn = TextView(this).apply {
                text = "▲"
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = ovalShape("#20FFFFFF")
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { leftMargin = dp(6) }
                setOnClickListener { rightScroll.smoothScrollBy(0, -dp(62)) }
            }
            val downBtn = TextView(this).apply {
                text = "▼"
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = ovalShape("#20FFFFFF")
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { leftMargin = dp(4) }
                setOnClickListener { rightScroll.smoothScrollBy(0, dp(62)) }
            }
            rightHeader.addView(upBtn)
            rightHeader.addView(downBtn)
        }

        rightHeader.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        val dayRightTv = TextView(this).apply {
            text = timeline.rightDayLabel
            textSize = 12f
            maxLines = 1
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#C6CAD2"))
        }
        rightHeader.addView(dayRightTv)
        rightCol.addView(rightHeader)

        val listInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (timeline.upcoming.isEmpty()) {
            listInner.addView(TextView(this).apply {
                text = "Больше уроков нет"
                textSize = 12f
                setTextColor(Color.parseColor("#A8ACB4"))
                setPadding(0, dp(8), 0, 0)
            })
        } else {
            timeline.upcoming.forEachIndexed { idx, item ->
                if (idx > 0) listInner.addView(hairline("#16FFFFFF"))
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(30)
                    )
                    setOnClickListener {
                        editingLessonId = item.lesson.id
                        renderLessonsList()
                        scrollToSection(editorCardAnchor)
                    }
                }
                val iconCircle = FrameLayout(this).apply {
                    background = ovalShape("#24FFFFFF")
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                }
                iconCircle.addView(ImageView(this).apply {
                    setImageResource(ScheduleRepository.iconResFor(item.lesson.icon))
                })
                val nameTv = TextView(this).apply {
                    text = if (showNums) "${item.lesson.lessonNumber}. ${item.lesson.shortName}" else item.lesson.shortName
                    textSize = 12.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(Color.parseColor("#F5F5F7"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = dp(8)
                        rightMargin = dp(6)
                    }
                }
                val timeTv = TextView(this).apply {
                    text = item.bell.start
                    textSize = 11f
                    maxLines = 1
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    typeface = Typeface.MONOSPACE
                    setTextColor(Color.parseColor("#B8BCC4"))
                    layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
                }
                row.addView(iconCircle)
                row.addView(nameTv)
                row.addView(timeTv)
                listInner.addView(row)
            }
        }
        rightScroll.addView(listInner)
        rightCol.addView(rightScroll)
        widgetBox.addView(rightCol)
                val fontScale = ScheduleRepository.getFontScale(rootJson)
        val roomTvView = heroTextCol.getChildAt(1) as? TextView
        WidgetCustomizerHelper.applyPreviewScaleAndTransforms(
            context = this,
            fontScale = fontScale,
            statusTv = statusTv,
            heroIconWrap = heroIconWrap,
            heroTitleWrap = heroTextCol,
            heroTitleTv = heroTitle,
            heroRoomTv = roomTvView,
            heroTimeTv = heroTimeTv,
            cdTv = cdTv,
            pb = pb,
            rightHeader = rightHeader,
            rightTitleTv = rightTitle,
            dayRightTv = dayRightTv,
            rightScroll = rightScroll
        )
        previewWidgetHost.addView(widgetBox)
    }

    // =========================================================================
    // CARD 2: SCHEDULE EDITOR + COLLAPSIBLE BELLS (ScheduleEditor)
    // =========================================================================
    private fun buildScheduleEditorCard(): LinearLayout {
        val card = makeSectionCard()

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Расписание · 11 «тех»"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "Нажмите кнопку отмены, если сегодня урока нет — виджет сразу пропустит его"
            textSize = 12f
            setTextColor(Color.parseColor("#8E97A6"))
            setPadding(0, dp(3), dp(8), 0)
        })
        editorHeaderActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        headerRow.addView(titleCol)
        headerRow.addView(editorHeaderActions)
        card.addView(headerRow)

        card.addView(spacer(10))
        card.addView(hairline("#12FFFFFF"))

        // Day Tabs + "+ Добавить урок" Blue Button
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12); bottomMargin = dp(12) }
        }
        editorDayBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect("#0E1013", 12f, "#12FFFFFF")
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
        }
        val addBtn = TextView(this).apply {
            text = "+ Урок"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = roundedRect("#5A7EC8", 12f)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            setOnClickListener {
                val rootJson = ScheduleRepository.loadJson(this@MainActivity)
                val existing = ScheduleRepository.getDayLessons(rootJson, activeDay, true)
                val used = existing.map { it.lessonNumber }.toSet()
                var nextNum = 1
                while (used.contains(nextNum) && nextNum < 10) nextNum++
                val newItem = LessonItem(
                    id = "$activeDay-${System.currentTimeMillis()}",
                    lessonNumber = nextNum,
                    subject = "Новый урок",
                    shortName = "Урок",
                    room = "",
                    icon = "general",
                    cancelled = false
                )
                ScheduleRepository.upsertLesson(this@MainActivity, activeDay, newItem)
                editingLessonId = newItem.id
                ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                renderLiveWidgetPreview()
                renderScheduleHeaderAndDays()
                renderLessonsList()
            }
        }
        controlsRow.addView(editorDayBar)
        controlsRow.addView(addBtn)
        card.addView(controlsRow)

        lessonsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect("#111419", 12f, "#12FFFFFF")
        }
        card.addView(lessonsListContainer)

        // Collapsible Bells Card
        val bellsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect("#111419", 12f, "#12FFFFFF")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val bellsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener {
                showBells = !showBells
                renderBellsList()
            }
        }
        bellsHeader.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_ui_clock)
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { rightMargin = dp(8) }
        })
        bellsHeader.addView(TextView(this).apply {
            text = "Расписание звонков (1–10 уроки)"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#D1D6E0"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        bellsToggleChevron = TextView(this).apply {
            text = "▼"
            textSize = 11f
            setTextColor(Color.parseColor("#8E97A6"))
        }
        bellsHeader.addView(bellsToggleChevron)
        bellsCard.addView(bellsHeader)

        bellsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), dp(12))
        }
        bellsCard.addView(bellsListContainer)
        card.addView(bellsCard)

        return card
    }

    private fun renderScheduleHeaderAndDays() {
        val rootJson = ScheduleRepository.loadJson(this)
        val dayLessons = ScheduleRepository.getDayLessons(rootJson, activeDay, true)
        val cancelledCount = dayLessons.count { it.cancelled }

        editorHeaderActions.removeAllViews()
        if (cancelledCount > 0) {
            editorHeaderActions.addView(TextView(this).apply {
                text = "Вернуть ($cancelledCount)"
                textSize = 11.5f
                setTextColor(Color.parseColor("#D1D6E0"))
                background = roundedRect("#22262E", 10f, "#12FFFFFF")
                setPadding(dp(10), dp(7), dp(10), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    ScheduleRepository.restoreAllForDay(this@MainActivity, activeDay)
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderLiveWidgetPreview()
                    renderScheduleHeaderAndDays()
                    renderLessonsList()
                }
            })
        }
        editorHeaderActions.addView(TextView(this).apply {
            text = "Сброс"
            textSize = 11.5f
            setTextColor(Color.parseColor("#9BA3B2"))
            background = roundedRect("#22262E", 10f, "#12FFFFFF")
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Сбросить расписание?")
                    .setMessage("Восстановит стандартное расписание 11 «тех» и звонки.")
                    .setPositiveButton("Сбросить") { _, _ ->
                        ScheduleRepository.resetToDefault(this@MainActivity)
                        editingLessonId = null
                        ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                        renderAll()
                        Toast.makeText(this@MainActivity, "Расписание восстановлено", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
            }
        })

        editorDayBar.removeAllViews()
        ScheduleRepository.DAY_KEYS.forEach { dk ->
            val active = dk == activeDay
            editorDayBar.addView(TextView(this).apply {
                text = ScheduleRepository.DAY_SHORT[dk]
                textSize = 12.5f
                gravity = Gravity.CENTER
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else Color.parseColor("#9BA3B2"))
                background = roundedRect(if (active) "#2D323B" else "#00000000", 8f)
                setPadding(0, dp(7), 0, dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeDay = dk
                    editingLessonId = null
                    renderPreviewControls()
                    renderLiveWidgetPreview()
                    renderScheduleHeaderAndDays()
                    renderLessonsList()
                }
            })
        }
    }

    private fun renderLessonsList() {
        lessonsListContainer.removeAllViews()
        val rootJson = ScheduleRepository.loadJson(this)
        val bells = ScheduleRepository.getBells(rootJson)
        val bellMap = bells.associateBy { it.number }
        val dayLessons = ScheduleRepository.getDayLessons(rootJson, activeDay, true)

        if (dayLessons.isEmpty()) {
            lessonsListContainer.addView(TextView(this).apply {
                text = "На ${ScheduleRepository.DAY_FULL[activeDay]?.lowercase()} уроков нет"
                textSize = 13.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#A4ACB9"))
                setPadding(dp(16), dp(26), dp(16), dp(26))
            })
            return
        }

        dayLessons.forEachIndexed { idx, lesson ->
            if (idx > 0) lessonsListContainer.addView(hairline("#10FFFFFF"))

            val bell = bellMap[lesson.lessonNumber]
            val isEditing = editingLessonId == lesson.id

            val itemWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                alpha = if (lesson.cancelled) 0.58f else 1f
            }

            val numTv = TextView(this).apply {
                text = "${lesson.lessonNumber}"
                textSize = 12.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#8E97A6"))
                layoutParams = LinearLayout.LayoutParams(dp(22), LinearLayout.LayoutParams.WRAP_CONTENT)
            }

            val iconBox = FrameLayout(this).apply {
                background = roundedRect(if (lesson.cancelled) "#0DFFFFFF" else "#21252D", 10f, "#14FFFFFF")
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    leftMargin = dp(8)
                    rightMargin = dp(10)
                }
            }
            val iconImg = ImageView(this).apply {
                setImageResource(ScheduleRepository.iconResFor(lesson.icon))
            }
            iconBox.addView(iconImg)

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = dp(8)
                }
            }
            val subjTv = TextView(this).apply {
                text = if (lesson.room.isNotBlank()) "${lesson.subject} · каб. ${lesson.room}" else lesson.subject
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (lesson.cancelled) Color.parseColor("#8E97A6") else Color.WHITE)
                if (lesson.cancelled) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }
            val timeStr = if (bell != null) "${bell.start}–${bell.end}" else "Время не задано"
            val metaTv = TextView(this).apply {
                text = if (lesson.cancelled) "$timeStr · Урок снят" else timeStr
                textSize = 11.5f
                typeface = Typeface.MONOSPACE
                setTextColor(if (lesson.cancelled) Color.parseColor("#FBBF24") else Color.parseColor("#7D8696"))
            }
            infoCol.addView(subjTv)
            infoCol.addView(metaTv)

            // Action Buttons matching web demo: Cancel/Restore, Edit Pencil, Trash
            val toggleBtn = FrameLayout(this).apply {
                background = roundedRect(if (lesson.cancelled) "#2610B981" else "#0DFFFFFF", 8f)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(5) }
                setOnClickListener {
                    ScheduleRepository.setLessonCancelled(this@MainActivity, activeDay, lesson.id, !lesson.cancelled)
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderLiveWidgetPreview()
                    renderScheduleHeaderAndDays()
                    renderLessonsList()
                }
            }
            toggleBtn.addView(ImageView(this).apply {
                setImageResource(if (lesson.cancelled) R.drawable.ic_ui_check else R.drawable.ic_ui_ban)
            })

            val editBtn = FrameLayout(this).apply {
                background = roundedRect(if (isEditing) "#5A7EC8" else "#0DFFFFFF", 8f)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(5) }
                setOnClickListener {
                    editingLessonId = if (isEditing) null else lesson.id
                    renderLessonsList()
                }
            }
            editBtn.addView(ImageView(this).apply { setImageResource(R.drawable.ic_ui_edit) })

            val delBtn = FrameLayout(this).apply {
                background = roundedRect("#0DFFFFFF", 8f)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                setOnClickListener {
                    ScheduleRepository.deleteLesson(this@MainActivity, activeDay, lesson.id)
                    if (editingLessonId == lesson.id) editingLessonId = null
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderLiveWidgetPreview()
                    renderScheduleHeaderAndDays()
                    renderLessonsList()
                }
            }
            delBtn.addView(ImageView(this).apply { setImageResource(R.drawable.ic_ui_trash) })

            row.addView(numTv)
            row.addView(iconBox)
            row.addView(infoCol)
            row.addView(toggleBtn)
            row.addView(editBtn)
            row.addView(delBtn)
            itemWrap.addView(row)

            // INLINE EDITOR DRAWER (just like web ScheduleEditor.tsx!)
            if (isEditing) {
                val drawer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.parseColor("#161A22"))
                    setPadding(dp(12), dp(10), dp(12), dp(14))
                }
                drawer.addView(hairline("#10FFFFFF"))
                drawer.addView(spacer(8))

                // Number + Room row
                val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

                val numCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                        rightMargin = dp(8)
                    }
                }
                numCol.addView(fieldLabel("№ урока"))
                val numSpinner = Spinner(this).apply {
                    background = roundedRect("#0E1013", 8f, "#1AFFFFFF")
                    adapter = ArrayAdapter(
                        this@MainActivity,
                        android.R.layout.simple_spinner_dropdown_item,
                        bells.map { "${it.number} (${it.start})" }
                    )
                    val curIdx = bells.indexOfFirst { it.number == lesson.lessonNumber }.coerceAtLeast(0)
                    setSelection(curIdx)
                    var initialized = false
                    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                            if (!initialized) {
                                initialized = true
                                return
                            }
                            val chosenBell = bells[pos]
                            val updated = lesson.copy(lessonNumber = chosenBell.number)
                            ScheduleRepository.upsertLesson(this@MainActivity, activeDay, updated)
                            ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                            renderLiveWidgetPreview()
                            renderLessonsList()
                        }
                        override fun onNothingSelected(p: AdapterView<*>?) {}
                    }
                }
                numCol.addView(numSpinner)

                val roomCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f)
                }
                roomCol.addView(fieldLabel("Кабинет"))
                val roomEt = styledInput(lesson.room, "Каб.").apply {
                    addTextChangedListener(simpleWatcher { txt ->
                        lesson.room = txt.trim()
                        subjTv.text = if (lesson.room.isNotBlank()) "${lesson.subject} · каб. ${lesson.room}" else lesson.subject
                        ScheduleRepository.upsertLesson(this@MainActivity, activeDay, lesson)
                        ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                        renderLiveWidgetPreview()
                    })
                }
                roomCol.addView(roomEt)

                row1.addView(numCol)
                row1.addView(roomCol)
                drawer.addView(row1)
                drawer.addView(spacer(10))

                // Subject + Short Name
                drawer.addView(fieldLabel("Название предмета"))
                val shortEt = styledInput(lesson.shortName, "Коротко в виджете")
                val subjEt = styledInput(lesson.subject, "Например: Физика").apply {
                    addTextChangedListener(simpleWatcher { txt ->
                        lesson.subject = txt
                        if (shortEt.text.toString().isBlank() || lesson.shortName.length <= 26) {
                            val autoShort = txt.take(26)
                            lesson.shortName = autoShort
                        }
                        lesson.icon = ScheduleRepository.inferIconKey(txt)
                        subjTv.text = if (lesson.room.isNotBlank()) "${lesson.subject} · каб. ${lesson.room}" else lesson.subject
                        iconImg.setImageResource(ScheduleRepository.iconResFor(lesson.icon))
                        ScheduleRepository.upsertLesson(this@MainActivity, activeDay, lesson)
                        ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                        renderLiveWidgetPreview()
                    })
                }
                drawer.addView(subjEt)
                drawer.addView(spacer(10))

                drawer.addView(fieldLabel("Короткое название для виджета"))
                shortEt.addTextChangedListener(simpleWatcher { txt ->
                    lesson.shortName = txt
                    ScheduleRepository.upsertLesson(this@MainActivity, activeDay, lesson)
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderLiveWidgetPreview()
                })
                drawer.addView(shortEt)
                drawer.addView(spacer(10))

                // Visual Icon Picker Grid (6 columns x 3 rows)
                drawer.addView(fieldLabel("Значок в виджете"))
                val iconGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                ScheduleRepository.ICON_OPTIONS.chunked(6).forEach { chunk ->
                    val gRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(6) }
                    }
                    for (c in 0 until 6) {
                        if (c < chunk.size) {
                            val opt = chunk[c]
                            val selected = lesson.icon == opt.first
                            val cell = FrameLayout(this).apply {
                                background = roundedRect(
                                    if (selected) "#405A7EC8" else "#0E1013",
                                    8f,
                                    if (selected) "#FF5A7EC8" else "#10FFFFFF"
                                )
                                setPadding(dp(8), dp(8), dp(8), dp(8))
                                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                                    if (c < 5) rightMargin = dp(6)
                                }
                                setOnClickListener {
                                    lesson.icon = opt.first
                                    ScheduleRepository.upsertLesson(this@MainActivity, activeDay, lesson)
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    renderLiveWidgetPreview()
                                    renderLessonsList()
                                }
                            }
                            cell.addView(ImageView(this).apply {
                                setImageResource(ScheduleRepository.iconResFor(opt.first))
                            })
                            gRow.addView(cell)
                        } else {
                            gRow.addView(View(this).apply {
                                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
                            })
                        }
                    }
                    iconGrid.addView(gRow)
                }
                drawer.addView(iconGrid)
                itemWrap.addView(drawer)
            }

            lessonsListContainer.addView(itemWrap)
        }
    }

    private fun renderBellsList() {
        bellsToggleChevron.text = if (showBells) "▲" else "▼"
        bellsListContainer.visibility = if (showBells) View.VISIBLE else View.GONE
        if (!showBells) return

        bellsListContainer.removeAllViews()
        bellsListContainer.addView(hairline("#10FFFFFF"))
        bellsListContainer.addView(spacer(8))

        val rootJson = ScheduleRepository.loadJson(this)
        val bells = ScheduleRepository.getBells(rootJson)
        bells.forEach { bell ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedRect("#0E1013", 9f, "#10FFFFFF")
                setPadding(dp(12), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            }
            row.addView(TextView(this).apply {
                text = "${bell.number} урок"
                textSize = 12.5f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.parseColor("#8E97A6"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })

            val startBtn = TextView(this).apply {
                text = bell.start
                textSize = 13f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.WHITE)
                background = roundedRect("#1B1F27", 6f)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    openBellTimePicker(bell.start) { nextStart ->
                        ScheduleRepository.updateBell(this@MainActivity, bell.number, nextStart, bell.end)
                        ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                        renderLiveWidgetPreview()
                        renderLessonsList()
                        renderBellsList()
                    }
                }
            }
            val dash = TextView(this).apply {
                text = " – "
                textSize = 12.5f
                setTextColor(Color.parseColor("#6B7382"))
            }
            val endBtn = TextView(this).apply {
                text = bell.end
                textSize = 13f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.WHITE)
                background = roundedRect("#1B1F27", 6f)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    openBellTimePicker(bell.end) { nextEnd ->
                        ScheduleRepository.updateBell(this@MainActivity, bell.number, bell.start, nextEnd)
                        ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                        renderLiveWidgetPreview()
                        renderLessonsList()
                        renderBellsList()
                    }
                }
            }
            row.addView(startBtn)
            row.addView(dash)
            row.addView(endBtn)
            bellsListContainer.addView(row)
        }
    }

    // =========================================================================
    // CARD 3: PHOTO & TEXT PARSER (Matches ScreenshotParserPanel.tsx)
    // =========================================================================
    private fun buildQuickParserCard(): LinearLayout {
        val card = makeSectionCard()

        card.addView(TextView(this).apply {
            text = "Обновление со скриншота или текста"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        card.addView(TextView(this).apply {
            text = "Выберите день недели (если на скрине только дата день.месяц) и загрузите фото — профиль 11 «тех» определится автоматически"
            textSize = 12f
            setTextColor(Color.parseColor("#8E97A6"))
            setPadding(0, dp(3), 0, dp(12))
        })
        card.addView(hairline("#12FFFFFF"))

        // Day Selector (Пн–Пт)
        parserDayBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect("#0E1013", 12f, "#12FFFFFF")
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12); bottomMargin = dp(8) }
        }
        card.addView(parserDayBar)

        // Parse Mode Switch (Список на день | Только замены)
        parserModeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect("#0E1013", 12f, "#12FFFFFF")
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(parserModeBar)

        // Photo Upload Slot
        parserUploadSlot = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(136)
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(parserUploadSlot)

        parserInput = EditText(this).apply {
            hint = "Или вставьте список предметов текстом, например:\nФизика, Русский язык, Алгебра, Литература"
            textSize = 13f
            minLines = 3
            gravity = Gravity.TOP
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#666E7D"))
            background = roundedRect("#0E1013", 12f, "#1AFFFFFF")
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        card.addView(parserInput)

        parserAnalyzeBtn = TextView(this).apply {
            text = "Распознать"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedRect("#2D323B", 12f, "#1AFFFFFF")
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { runPhotoOrTextAnalysis() }
        }
        card.addView(parserAnalyzeBtn)

        parserErrorTv = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#FECDD3"))
            background = roundedRect("#26F43F5E", 12f, "#4DF43F5E")
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        card.addView(parserErrorTv)

        parserResultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect("#111419", 12f, "#1AFFFFFF")
            setPadding(dp(12), dp(12), dp(12), dp(12))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(parserResultBox)

        // Subtle JSON sync utility row
        val syncRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        syncRow.addView(TextView(this).apply {
            text = "Импорт JSON"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9BA3B2"))
            background = roundedRect("#111419", 10f, "#12FFFFFF")
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { showImportDialog() }
        })
        syncRow.addView(TextView(this).apply {
            text = "Копировать JSON"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9BA3B2"))
            background = roundedRect("#111419", 10f, "#12FFFFFF")
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(6)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("schedule.json", ScheduleRepository.loadJson(this@MainActivity).toString(2)))
                Toast.makeText(this@MainActivity, "JSON скопирован", Toast.LENGTH_SHORT).show()
            }
        })
        card.addView(syncRow)

        return card
    }

    private fun handlePickedPhotoUri(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri) ?: return
            val orig = stream.use { BitmapFactory.decodeStream(it) } ?: run {
                Toast.makeText(this, "Не удалось открыть изображение", Toast.LENGTH_SHORT).show()
                return
            }
            val maxDim = maxOf(orig.width, orig.height)
            val scaled = if (maxDim > 1280) {
                val ratio = 1280f / maxDim
                Bitmap.createScaledBitmap(orig, (orig.width * ratio).toInt().coerceAtLeast(1), (orig.height * ratio).toInt().coerceAtLeast(1), true)
            } else {
                orig
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

            selectedPhotoBitmap = scaled
            selectedPhotoBase64 = "data:image/jpeg;base64,$encoded"
            parserError = null
            parsedPreview = emptyList()
            parserSummary = null
            parserDetectedDate = null
            renderParserDays()
            renderParserPreview()
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка чтения фото: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun runPhotoOrTextAnalysis() {
        if (isAnalyzingPhoto) return
        val txt = parserInput.text.toString().trim()
        val imgData = selectedPhotoBase64

        if (imgData == null && txt.isEmpty()) {
            parserError = "Выберите скриншот расписания или напишите список предметов."
            renderParserPreview()
            return
        }

        // Offline local parsing when user only pasted text without a screenshot
        if (imgData == null) {
            parserError = null
            val items = ScheduleRepository.parseTextToChanges(parserDay, parserMode, txt)
            parsedPreview = items
            parserDetectedDate = null
            parserSummary = if (items.isEmpty()) "Подходящих предметов не найдено" else "Распознано из текста"
            renderParserPreview()
            return
        }

        val baseUrl = ScheduleRepository.getApiBaseUrl(this)
        if (baseUrl.isBlank()) {
            parserError = "Адрес сервера распознавания не задан в проекте. Вставьте список предметов текстом ниже."
            renderParserPreview()
            return
        }

        isAnalyzingPhoto = true
        parserError = null
        parserSummary = null
        parsedPreview = emptyList()
        renderParserDays()
        renderParserPreview()

        val targetDay = parserDay
        val mode = parserMode
        Thread {
            try {
                val url = URL("$baseUrl/api/parse-schedule")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 45000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }

                val reqBody = JSONObject().apply {
                    put("imageBase64", imgData)
                    put("mimeType", "image/jpeg")
                    put("targetDay", targetDay)
                    put("parseMode", mode)
                    if (txt.isNotEmpty()) put("noteText", txt)
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(reqBody.toString())
                    writer.flush()
                }

                val code = conn.responseCode
                val respText = try {
                    val s = if (code in 200..299) conn.inputStream else conn.errorStream
                    s?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                } catch (_: Exception) {
                    ""
                }

                if (!respText.trimStart().startsWith("{")) {
                    throw RuntimeException(
                        if (code == 401 || code == 403 || code == 302) {
                            "Сервер закрыт авторизацией AI Studio. Опубликуйте веб-приложение (Share) перед скачиванием проекта или вставьте текст."
                        } else {
                            "Сервер вернул некорректный ответ (HTTP $code). Проверьте интернет или вставьте текст."
                        }
                    )
                }

                val json = JSONObject(respText)
                if (code !in 200..299) {
                    throw RuntimeException(json.optString("error", "Ошибка распознавания (HTTP $code)"))
                }

                val detDate = json.optString("detectedDate", "").takeIf { it.isNotBlank() && it != "null" }
                val sum = json.optString("summary", "Распознано")
                val arr = json.optJSONArray("changes")
                val items = mutableListOf<ParsedChangeItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val subj = o.optString("subject", "").trim()
                        val shortVal = o.optString("shortName", subj.take(14)).trim()
                        val iconKey = o.optString("icon", "").ifBlank { ScheduleRepository.inferIconKey(subj) }
                        items.add(
                            ParsedChangeItem(
                                day = if (mode == "list") targetDay else o.optString("day", targetDay).ifBlank { targetDay },
                                lessonNumber = o.optInt("lessonNumber", i + 1).coerceIn(1, 10),
                                action = o.optString("action", "set"),
                                subject = subj,
                                shortName = shortVal.ifBlank { subj.take(14) },
                                icon = iconKey,
                                room = o.optString("room", "").takeIf { it != "null" } ?: ""
                            )
                        )
                    }
                }

                runOnUiThread {
                    isAnalyzingPhoto = false
                    parserDetectedDate = detDate
                    parserSummary = sum
                    parsedPreview = items
                    renderParserDays()
                    renderParserPreview()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    isAnalyzingPhoto = false
                    parserError = e.localizedMessage ?: "Не удалось распознать фото."
                    renderParserDays()
                    renderParserPreview()
                }
            }
        }.start()
    }

    private fun renderParserDays() {
        parserDayBar.removeAllViews()
        ScheduleRepository.DAY_KEYS.forEach { dk ->
            val active = dk == parserDay
            parserDayBar.addView(TextView(this).apply {
                text = ScheduleRepository.DAY_SHORT[dk]
                textSize = 12.5f
                gravity = Gravity.CENTER
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else Color.parseColor("#9BA3B2"))
                background = roundedRect(if (active) "#2D323B" else "#00000000", 8f)
                setPadding(0, dp(7), 0, dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    parserDay = dk
                    renderParserDays()
                }
            })
        }

        parserModeBar.removeAllViews()
        listOf("list" to "Список на день", "changes" to "Только замены").forEach { (mKey, mLabel) ->
            val active = parserMode == mKey
            parserModeBar.addView(TextView(this).apply {
                text = mLabel
                textSize = 12f
                gravity = Gravity.CENTER
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else Color.parseColor("#9BA3B2"))
                background = roundedRect(if (active) "#2D323B" else "#00000000", 8f)
                setPadding(0, dp(7), 0, dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    parserMode = mKey
                    renderParserDays()
                }
            })
        }

        parserUploadSlot.removeAllViews()
        val bmp = selectedPhotoBitmap
        if (bmp != null) {
            val previewFrame = FrameLayout(this).apply {
                background = roundedRect("#0E1013", 12f, "#1AFFFFFF")
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            previewFrame.addView(ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
            val removeBtn = FrameLayout(this).apply {
                background = roundedRect("#B3000000", 8f)
                setPadding(dp(7), dp(7), dp(7), dp(7))
                layoutParams = FrameLayout.LayoutParams(dp(28), dp(28), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(8)
                    rightMargin = dp(8)
                }
                setOnClickListener {
                    selectedPhotoBitmap = null
                    selectedPhotoBase64 = null
                    parsedPreview = emptyList()
                    parserSummary = null
                    parserDetectedDate = null
                    parserError = null
                    renderParserDays()
                    renderParserPreview()
                }
            }
            removeBtn.addView(ImageView(this).apply { setImageResource(R.drawable.ic_ui_close) })
            previewFrame.addView(removeBtn)
            parserUploadSlot.addView(previewFrame)
        } else {
            val emptyBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedRect("#111419", 12f, "#26FFFFFF")
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setOnClickListener { pickPhotoLauncher.launch("image/*") }
            }
            emptyBox.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_ui_image)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { bottomMargin = dp(6) }
            })
            emptyBox.addView(TextView(this).apply {
                text = "Выбрать скриншот (${ScheduleRepository.DAY_FULL[parserDay]})"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#D1D6E0"))
            })
            emptyBox.addView(TextView(this).apply {
                text = "Поддерживаются скрины с датой (02.12) и списком без номеров"
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#7D8696"))
                setPadding(0, dp(3), 0, 0)
            })
            parserUploadSlot.addView(emptyBox)
        }

        parserAnalyzeBtn.text = if (isAnalyzingPhoto) {
            "Распознаю для ${ScheduleRepository.DAY_SHORT[parserDay]}..."
        } else {
            "Распознать на ${ScheduleRepository.DAY_FULL[parserDay]?.lowercase()}"
        }
        parserAnalyzeBtn.alpha = if (isAnalyzingPhoto) 0.6f else 1f
    }

    private fun renderParserPreview() {
        val err = parserError
        if (!err.isNullOrBlank()) {
            parserErrorTv.text = err
            parserErrorTv.visibility = View.VISIBLE
        } else {
            parserErrorTv.visibility = View.GONE
        }

        val sum = parserSummary
        if (sum.isNullOrBlank() && parsedPreview.isEmpty()) {
            parserResultBox.visibility = View.GONE
            return
        }
        parserResultBox.visibility = View.VISIBLE
        parserResultBox.removeAllViews()

        val prefix = if (!parserDetectedDate.isNullOrBlank()) {
            "$parserDetectedDate (${ScheduleRepository.DAY_SHORT[parserDay]}) · "
        } else {
            "${ScheduleRepository.DAY_FULL[parserDay]} · "
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        head.addView(TextView(this).apply {
            text = "$prefix${sum ?: "Готово"}"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
        })
        if (parsedPreview.isNotEmpty()) {
            head.addView(TextView(this).apply {
                text = if (parserMode == "list") "Обновить ${ScheduleRepository.DAY_SHORT[parserDay]}" else "Применить"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                background = roundedRect("#5A7EC8", 8f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener {
                    ScheduleRepository.applyParsedChanges(this@MainActivity, parserDay, parserMode, parsedPreview)
                    activeDay = parserDay
                    parsedPreview = emptyList()
                    parserSummary = null
                    parserDetectedDate = null
                    parserInput.setText("")
                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderAll()
                    Toast.makeText(this@MainActivity, "Расписание и виджет обновлены", Toast.LENGTH_SHORT).show()
                }
            })
        }
        parserResultBox.addView(head)

        if (parsedPreview.isEmpty()) {
            parserResultBox.addView(TextView(this).apply {
                text = "Подходящих предметов для профиля «тех» не найдено."
                textSize = 12f
                setTextColor(Color.parseColor("#8E97A6"))
                setPadding(0, dp(4), 0, 0)
            })
            return
        }

        parsedPreview.forEachIndexed { idx, item ->
            if (idx > 0) parserResultBox.addView(hairline("#10FFFFFF"))
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
            }
            val iconCircle = FrameLayout(this).apply {
                background = ovalShape("#16FFFFFF")
                setPadding(dp(5), dp(5), dp(5), dp(5))
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(8) }
            }
            iconCircle.addView(ImageView(this).apply {
                setImageResource(ScheduleRepository.iconResFor(item.icon))
            })
            row.addView(iconCircle)

            val labelText = buildString {
                if (item.action == "cancel") {
                    append("Урок снят (${item.subject})")
                } else {
                    append(item.subject.ifBlank { "Предмет" })
                }
                if (item.room.isNotBlank()) {
                    append(" · каб. ${item.room}")
                }
            }
            row.addView(TextView(this).apply {
                text = labelText
                textSize = 13f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (item.action == "cancel") {
                row.addView(TextView(this).apply {
                    text = "Отмена"
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor("#FCD34D"))
                })
            }
            parserResultBox.addView(row)
        }
    }

    // =========================================================================
    // DIALOGS & UI HELPERS
    // =========================================================================
    private fun openPreviewTimePicker() {
        val parts = simulatedTime.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 11
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 5
        TimePickerDialog(this, { _, hour, minute ->
            simulatedTime = String.format(Locale.US, "%02d:%02d", hour, minute)
            renderPreviewControls()
            renderLiveWidgetPreview()
        }, h, m, true).show()
    }

    private fun openBellTimePicker(current: String, onPicked: (String) -> Unit) {
        val parts = current.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 10
        TimePickerDialog(this, { _, hour, minute ->
            onPicked(String.format(Locale.US, "%02d:%02d", hour, minute))
        }, h, m, true).show()
    }

    private fun showImportDialog() {
        val input = EditText(this).apply {
            hint = "Вставьте JSON из веб-версии"
            minLines = 4
        }
        AlertDialog.Builder(this)
            .setTitle("Импорт JSON")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                try {
                    val parsed = JSONObject(input.text.toString())
                    ScheduleRepository.saveJson(this, parsed)
                    ScheduleWidgetProvider.refreshAllWidgets(this)
                    renderAll()
                    Toast.makeText(this, "Виджет обновлён", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Некорректный JSON", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun makeSectionCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect("#16191F", 16f, "#14FFFFFF")
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
    }

    private fun fieldLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(Color.parseColor("#8E97A6"))
            setPadding(0, 0, 0, dp(4))
        }
    }

    private fun styledInput(initial: String, hintText: String): EditText {
        return EditText(this).apply {
            setText(initial)
            hint = hintText
            textSize = 13f
            isSingleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#666E7D"))
            background = roundedRect("#0E1013", 8f, "#1AFFFFFF")
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
    }

    private fun simpleWatcher(onChanged: (String) -> Unit): TextWatcher {
        return object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                onChanged(s?.toString() ?: "")
            }
        }
    }

    private fun hairline(hex: String): View {
        return View(this).apply {
            setBackgroundColor(Color.parseColor(hex))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1
            )
        }
    }

    private fun spacer(heightDp: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(heightDp)
            )
        }
    }

    private fun roundedRect(fillHex: String, radiusDp: Float, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) {
                setStroke(1, Color.parseColor(strokeHex))
            }
        }
    }

    private fun ovalShape(fillHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(fillHex))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpF(v: Float): Float = v * resources.displayMetrics.density
}

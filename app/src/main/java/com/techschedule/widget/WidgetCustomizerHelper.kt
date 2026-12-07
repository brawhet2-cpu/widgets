package com.techschedule.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object WidgetCustomizerHelper {

    const val REQ_EXPORT_BACKUP_JSON = 7401
    const val REQ_IMPORT_BACKUP_JSON = 7402

    private var selectedElementKey: String = "hero_title"
    private var pendingOnChanged: (() -> Unit)? = null
    private val previewHandler = Handler(Looper.getMainLooper())
    private var previewAnimRunnable: Runnable? = null
    private var previewFullHeroTitle: String = ""

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).roundToInt()
    }

    private fun makePillBg(fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * 2.5f
            setColor(fillColor)
            setStroke(2, strokeColor)
        }
    }

    fun handleActivityResult(
        context: Context,
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ): Boolean {
        if (requestCode != REQ_EXPORT_BACKUP_JSON && requestCode != REQ_IMPORT_BACKUP_JSON) {
            return false
        }
        val uri: Uri = data?.data ?: return true
        if (resultCode != Activity.RESULT_OK) return true

        if (requestCode == REQ_EXPORT_BACKUP_JSON) {
            try {
                val fullJson = ScheduleRepository.loadJson(context).toString(2)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(fullJson.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Файл резервной копии .json сохранён!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Ошибка сохранения: ${e.message}", Toast.LENGTH_LONG).show()
            }
            return true
        }

        if (requestCode == REQ_IMPORT_BACKUP_JSON) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }?.trim().orEmpty()
                if (applyImportedJsonString(context, raw)) {
                    pendingOnChanged?.invoke()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Ошибка чтения файла: ${e.message}", Toast.LENGTH_LONG).show()
            }
            return true
        }
        return false
    }

    fun applyImportedJsonString(context: Context, raw: String): Boolean {
        if (raw.isEmpty()) {
            Toast.makeText(context, "Файл пустой", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val parsed = JSONObject(raw)
            if (!parsed.has("schedule") && !parsed.has("appearance") && !parsed.has("bells")) {
                Toast.makeText(context, "Неверный формат JSON-файла настроек", Toast.LENGTH_SHORT).show()
                return false
            }
            val current = ScheduleRepository.loadJson(context)
            if (parsed.has("appearance")) {
                current.put("appearance", parsed.getJSONObject("appearance"))
            }
            if (parsed.has("schedule")) {
                current.put("schedule", parsed.getJSONObject("schedule"))
            }
            if (parsed.has("bells")) {
                current.put("bells", parsed.getJSONArray("bells"))
            }
            if (parsed.has("apiBaseUrl")) {
                current.put("apiBaseUrl", parsed.optString("apiBaseUrl"))
            }
            ScheduleRepository.saveJson(context, current)
            ScheduleWidgetProvider.refreshAllWidgets(context)
            Toast.makeText(context, "Дизайн, расписание и звонки загружены!", Toast.LENGTH_SHORT).show()
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка JSON: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    fun appendCustomizerControls(
        context: Context,
        container: LinearLayout,
        onChanged: () -> Unit
    ) {
        pendingOnChanged = onChanged
        val root = ScheduleRepository.loadJson(context)
        val currentFontScale = ScheduleRepository.getFontScale(root)
        val fontPct = (currentFontScale * 100f).roundToInt()

        val divider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            ).apply {
                topMargin = dp(context, 14)
                bottomMargin = dp(context, 12)
            }
            setBackgroundColor(Color.parseColor("#2A3548"))
        }
        container.addView(divider)

        val fontHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val fontTitleTv = TextView(context).apply {
            text = "Размер текста в виджете"
            setTextColor(Color.parseColor("#FBFAFE"))
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val fontValTv = TextView(context).apply {
            text = "$fontPct%"
            setTextColor(Color.parseColor("#60A5FA"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        fontHeader.addView(fontTitleTv)
        fontHeader.addView(fontValTv)
        container.addView(fontHeader)

        val fontSeek = SeekBar(context).apply {
            max = 70
            progress = (fontPct - 75).coerceIn(0, 70)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 6)
                bottomMargin = dp(context, 14)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val pct = 75 + p
                    fontValTv.text = "$pct%"
                    if (fromUser) {
                        val r = ScheduleRepository.loadJson(context)
                        ScheduleRepository.setFontScale(r, pct / 100f)
                        ScheduleRepository.saveJson(context, r)
                        ScheduleWidgetProvider.refreshAllWidgets(context)
                        onChanged()
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(fontSeek)

        val ctorHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 8)
            }
        }
        val ctorTitleTv = TextView(context).apply {
            text = "Конструктор элементов виджета"
            setTextColor(Color.parseColor("#FBFAFE"))
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val resetBtn = TextView(context).apply {
            text = "Сбросить всё"
            setTextColor(Color.parseColor("#F87171"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = makePillBg(Color.parseColor("#2A181D"), Color.parseColor("#7F1D1D"), 8)
            setOnClickListener {
                val r = ScheduleRepository.loadJson(context)
                ScheduleRepository.resetElementTransforms(r)
                ScheduleRepository.saveJson(context, r)
                ScheduleWidgetProvider.refreshAllWidgets(context)
                onChanged()
            }
        }
        ctorHeader.addView(ctorTitleTv)
        ctorHeader.addView(resetBtn)
        container.addView(ctorHeader)

        val elements = ScheduleRepository.CUSTOMIZABLE_ELEMENTS
        if (elements.none { it.first == selectedElementKey }) {
            selectedElementKey = elements.first().first
        }

        val chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 10)
            }
        }

        elements.forEach { (key, label) ->
            val isSel = key == selectedElementKey
            val chip = TextView(context).apply {
                text = if (isSel) "●  $label" else "○  $label"
                setTextColor(if (isSel) Color.parseColor("#FBFAFE") else Color.parseColor("#94A3B8"))
                textSize = 12.5f
                if (isSel) setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
                background = makePillBg(
                    if (isSel) Color.parseColor("#2D2D2F") else Color.parseColor("#141B29"),
                    if (isSel) Color.parseColor("#3B82F6") else Color.parseColor("#263144"),
                    8
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(context, 5)
                }
                setOnClickListener {
                    selectedElementKey = key
                    onChanged()
                }
            }
            chipsRow.addView(chip)
        }
        container.addView(chipsRow)

        val currentTransform = ScheduleRepository.getElementTransform(root, selectedElementKey)
        val scalePct = (currentTransform.scale * 100f).roundToInt()

        val scaleHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val scaleLbl = TextView(context).apply {
            text = "Масштаб выбранного элемента"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val scaleValTv = TextView(context).apply {
            text = String.format(Locale.US, "%.2fx (%d%%)", currentTransform.scale, scalePct)
            setTextColor(Color.parseColor("#60A5FA"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
        }
        scaleHeader.addView(scaleLbl)
        scaleHeader.addView(scaleValTv)
        container.addView(scaleHeader)

        val scaleSeek = SeekBar(context).apply {
            max = 100
            progress = (scalePct - 60).coerceIn(0, 100)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 4)
                bottomMargin = dp(context, 10)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val newScale = (60 + p) / 100f
                    scaleValTv.text = String.format(Locale.US, "%.2fx (%d%%)", newScale, 60 + p)
                    if (fromUser) {
                        val r = ScheduleRepository.loadJson(context)
                        val t = ScheduleRepository.getElementTransform(r, selectedElementKey)
                        t.scale = newScale
                        ScheduleRepository.setElementTransform(r, selectedElementKey, t)
                        ScheduleRepository.saveJson(context, r)
                        ScheduleWidgetProvider.refreshAllWidgets(context)
                        onChanged()
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(scaleSeek)

        val posInfoTv = TextView(context).apply {
            text = "Сдвиг позиции (шаг 1 dp): X = ${currentTransform.offsetX} dp, Y = ${currentTransform.offsetY} dp"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 8)
            }
        }
        container.addView(posInfoTv)

        fun updateOffset(dx: Int, dy: Int, resetPos: Boolean = false) {
            val r = ScheduleRepository.loadJson(context)
            val t = ScheduleRepository.getElementTransform(r, selectedElementKey)
            if (resetPos) {
                t.offsetX = 0
                t.offsetY = 0
            } else {
                t.offsetX = (t.offsetX + dx).coerceIn(-80, 80)
                t.offsetY = (t.offsetY + dy).coerceIn(-80, 80)
            }
            ScheduleRepository.setElementTransform(r, selectedElementKey, t)
            ScheduleRepository.saveJson(context, r)
            ScheduleWidgetProvider.refreshAllWidgets(context)
            onChanged()
        }

        val dpadRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 14)
            }
        }

        fun makeDirBtn(label: String, onClick: () -> Unit): Button {
            return Button(context).apply {
                text = label
                setTextColor(Color.parseColor("#FBFAFE"))
                textSize = 13f
                isAllCaps = false
                background = makePillBg(Color.parseColor("#2D2D2F"), Color.parseColor("#3F3F46"), 8)
                layoutParams = LinearLayout.LayoutParams(0, dp(context, 38), 1f).apply {
                    marginStart = dp(context, 3)
                    marginEnd = dp(context, 3)
                }
                setOnClickListener { onClick() }
            }
        }

        dpadRow.addView(makeDirBtn("←") { updateOffset(-1, 0) })
        dpadRow.addView(makeDirBtn("↑") { updateOffset(0, -1) })
        dpadRow.addView(makeDirBtn("Центр") { updateOffset(0, 0, resetPos = true) })
        dpadRow.addView(makeDirBtn("↓") { updateOffset(0, 1) })
        dpadRow.addView(makeDirBtn("→") { updateOffset(1, 0) })
        container.addView(dpadRow)

        val backupDivider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            ).apply {
                bottomMargin = dp(context, 12)
            }
            setBackgroundColor(Color.parseColor("#2A3548"))
        }
        container.addView(backupDivider)

        val backupTitle = TextView(context).apply {
            text = "Резервная копия (дизайн и расписание)"
            setTextColor(Color.parseColor("#FBFAFE"))
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 8)
            }
        }
        container.addView(backupTitle)

        val backupRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val exportAllBtn = Button(context).apply {
            text = "Экспорт .json"
            setTextColor(Color.parseColor("#FBFAFE"))
            textSize = 12.5f
            isAllCaps = false
            background = makePillBg(Color.parseColor("#2D2D2F"), Color.parseColor("#3F3F46"), 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 40), 1f).apply {
                marginEnd = dp(context, 6)
            }
            setOnClickListener {
                showExportChoiceDialog(context)
            }
        }

        val importAllBtn = Button(context).apply {
            text = "Импорт .json"
            setTextColor(Color.parseColor("#FBFAFE"))
            textSize = 12.5f
            isAllCaps = false
            background = makePillBg(Color.parseColor("#1E3A5F"), Color.parseColor("#3B82F6"), 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 40), 1f)
            setOnClickListener {
                showImportChoiceDialog(context, onChanged)
            }
        }

        backupRow.addView(exportAllBtn)
        backupRow.addView(importAllBtn)
        container.addView(backupRow)
    }

    private fun showExportChoiceDialog(context: Context) {
        val options = arrayOf(
            "Сохранить файлом .json на телефон",
            "Скопировать JSON в буфер обмена"
        )
        AlertDialog.Builder(context)
            .setTitle("Экспорт всех настроек и расписания")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val act = context as? Activity
                    if (act != null) {
                        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())
                        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/json"
                            putExtra(Intent.EXTRA_TITLE, "techschedule_backup_$stamp.json")
                        }
                        act.startActivityForResult(intent, REQ_EXPORT_BACKUP_JSON)
                    }
                } else {
                    val fullJson = ScheduleRepository.loadJson(context).toString(2)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("TechScheduleFullBackup", fullJson))
                    Toast.makeText(context, "Весь дизайн и расписание скопированы в буфер", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun showImportChoiceDialog(context: Context, onChanged: () -> Unit) {
        val options = arrayOf(
            "Выбрать .json файл из памяти телефона",
            "Вставить JSON текстом / из буфера"
        )
        AlertDialog.Builder(context)
            .setTitle("Импорт всех настроек и расписания")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val act = context as? Activity
                    if (act != null) {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
                        }
                        act.startActivityForResult(intent, REQ_IMPORT_BACKUP_JSON)
                    }
                } else {
                    showTextImportDialog(context, onChanged)
                }
            }
            .show()
    }

    private fun showTextImportDialog(context: Context, onChanged: () -> Unit) {
        val input = EditText(context).apply {
            hint = "Вставьте JSON резервной копии (дизайн + расписание)..."
            setTextColor(Color.parseColor("#FBFAFE"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            minLines = 6
            maxLines = 12
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = makePillBg(Color.parseColor("#141B29"), Color.parseColor("#334155"), 8)
        }

        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
        if (clipText.startsWith("{") && clipText.endsWith("}")) {
            input.setText(clipText)
        }

        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 6))
            addView(input)
        }

        AlertDialog.Builder(context)
            .setTitle("Вставить JSON настроек")
            .setView(wrap)
            .setPositiveButton("Загрузить") { _, _ ->
                val raw = input.text.toString().trim()
                if (applyImportedJsonString(context, raw)) {
                    onChanged()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun startPreviewBounceScroll(tv: TextView, fullTitle: String) {
        previewAnimRunnable?.let { previewHandler.removeCallbacks(it) }
        val availWidth = (tv.width - tv.paddingLeft - tv.paddingRight).toFloat()
        if (availWidth <= 0f) return
        val fullWidth = tv.paint.measureText(fullTitle)
        if (fullWidth <= availWidth) return

        var maxOffset = 0
        for (i in 1 until fullTitle.length) {
            maxOffset = i
            if (tv.paint.measureText(fullTitle.substring(i)) <= availWidth) {
                break
            }
        }
        if (maxOffset <= 0) return

        val sequence = mutableListOf<Int>()
        repeat(2) { sequence.add(0) }
        for (pos in 1..maxOffset) sequence.add(pos)
        repeat(4) { sequence.add(maxOffset) }
        for (pos in (maxOffset - 1) downTo 0) sequence.add(pos)

        var stepIdx = 0
        val runnable = object : Runnable {
            override fun run() {
                if (stepIdx >= sequence.size) {
                    tv.text = fullTitle
                    previewAnimRunnable = null
                    return
                }
                val offset = sequence[stepIdx]
                tv.text = if (offset == 0) fullTitle else fullTitle.substring(offset)
                stepIdx++
                previewHandler.postDelayed(this, 220L)
            }
        }
        previewAnimRunnable = runnable
        previewHandler.post(runnable)
    }

    fun applyPreviewScaleAndTransforms(
        context: Context,
        fontScale: Float,
        statusTv: TextView?,
        heroIconWrap: View?,
        heroTitleWrap: View?,
        heroTitleTv: TextView?,
        heroRoomTv: TextView?,
        heroTimeTv: TextView?,
        cdTv: TextView?,
        pb: View?,
        rightHeader: View?,
        rightTitleTv: TextView?,
        dayRightTv: TextView?,
        rightScroll: ScrollView?
    ) {
        val root = ScheduleRepository.loadJson(context)
        val density = context.resources.displayMetrics.density
        val primaryColor = Color.parseColor("#FBFAFE")

        val leftCard = heroIconWrap?.parent?.parent as? View
        if (leftCard != null && ScheduleRepository.getLeftCardStyle(root) == "charcoal") {
            leftCard.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * density
                setColor(Color.parseColor("#2D2D2F"))
            }
        }

        heroTitleTv?.setTextColor(primaryColor)
        heroTimeTv?.setTextColor(primaryColor)
        rightTitleTv?.setTextColor(primaryColor)

        heroTitleTv?.apply {
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            previewFullHeroTitle = text.toString()
            setOnClickListener {
                startPreviewBounceScroll(this, previewFullHeroTitle)
            }
        }

        statusTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
        heroTitleTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * fontScale)
        heroRoomTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
        heroTimeTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * fontScale)
        cdTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
        rightTitleTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)
        dayRightTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)

        fun applyViewTransform(v: View?, key: String) {
            if (v == null) return
            val t = ScheduleRepository.getElementTransform(root, key)
            v.scaleX = t.scale
            v.scaleY = t.scale
            v.translationX = t.offsetX * density
            v.translationY = t.offsetY * density
        }

        applyViewTransform(statusTv, "status")
        applyViewTransform(heroIconWrap, "hero_icon")
        applyViewTransform(heroTitleWrap, "hero_title")
        applyViewTransform(heroTimeTv, "hero_time")
        applyViewTransform(cdTv, "hero_time")
        applyViewTransform(pb, "hero_progress")
        applyViewTransform(rightHeader, "right_header")
        applyViewTransform(rightScroll, "right_list")
    }
}

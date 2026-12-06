package com.techschedule.widget

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

object WidgetCustomizerHelper {

    private var selectedElementKey: String = "heroTitle"

    fun appendCustomizerControls(
        context: Context,
        container: LinearLayout,
        onRefreshAll: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        fun rounded(hex: String, r: Float, stroke: String? = null) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r * density
            setColor(Color.parseColor(hex))
            if (stroke != null) setStroke(1, Color.parseColor(stroke))
        }
        fun hairline(): View = View(context).apply {
            setBackgroundColor(Color.parseColor("#10FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = dp(10)
                bottomMargin = dp(10)
            }
        }

        val rootJson = ScheduleRepository.loadJson(context)
        val curFontPct = (ScheduleRepository.getFontScale(rootJson) * 100).toInt().coerceIn(75, 150)

        container.addView(hairline())

        // 1. FONT SIZE SLIDER (75% - 150%)
        val fontHeader = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        fontHeader.addView(TextView(context).apply {
            text = "Размер текста в виджете"
            textSize = 12f
            setTextColor(Color.parseColor("#C6CCD6"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val fontPctTv = TextView(context).apply {
            text = "$curFontPct%"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
        }
        fontHeader.addView(fontPctTv)
        container.addView(fontHeader)

        val fontSeek = SeekBar(context).apply {
            max = 75
            progress = (curFontPct - 75).coerceIn(0, 75)
            setPadding(0, dp(8), 0, dp(4))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    fontPctTv.text = "${75 + p}%"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val pct = 75 + (sb?.progress ?: 25)
                    ScheduleRepository.updateAppearance(context) {
                        it.put("fontScale", pct / 100.0)
                    }
                    ScheduleWidgetProvider.refreshAllWidgets(context)
                    onRefreshAll()
                }
            })
        }
        container.addView(fontSeek)

        val fontPresets = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        listOf(85, 100, 115, 130).forEach { pct ->
            val active = curFontPct == pct
            fontPresets.addView(TextView(context).apply {
                text = "$pct%"
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setTextColor(if (active) Color.WHITE else Color.parseColor("#8E97A6"))
                background = rounded(if (active) "#33FFFFFF" else "#0DFFFFFF", 6f)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    ScheduleRepository.updateAppearance(context) { it.put("fontScale", pct / 100.0) }
                    ScheduleWidgetProvider.refreshAllWidgets(context)
                    onRefreshAll()
                }
            })
        }
        container.addView(fontPresets)

        container.addView(hairline())

        // 2. ELEMENT CONSTRUCTOR (Scale & X/Y Shift per element)
        val cHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        cHeader.addView(TextView(context).apply {
            text = "Конструктор элементов (Android 12+)"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#D1D6E0"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        cHeader.addView(TextView(context).apply {
            text = "Сброс позиций"
            textSize = 11f
            setTextColor(Color.parseColor("#9BA3B2"))
            background = rounded("#1C2027", 6f, "#14FFFFFF")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                ScheduleRepository.resetAllTransforms(context)
                ScheduleWidgetProvider.refreshAllWidgets(context)
                onRefreshAll()
            }
        })
        container.addView(cHeader)

        // Element selector chips (2 columns)
        ScheduleRepository.ELEMENT_KEYS.chunked(2).forEach { pair ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(5) }
            }
            pair.forEachIndexed { idx, key ->
                val active = selectedElementKey == key
                row.addView(TextView(context).apply {
                    text = ScheduleRepository.ELEMENT_LABELS[key] ?: key
                    textSize = 11f
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setTextColor(if (active) Color.WHITE else Color.parseColor("#8E97A6"))
                    background = rounded(
                        if (active) "#262B35" else "#16191F",
                        7f,
                        if (active) "#5A7EC8" else "#10FFFFFF"
                    )
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) rightMargin = dp(5)
                    }
                    setOnClickListener {
                        selectedElementKey = key
                        onRefreshAll()
                    }
                })
            }
            container.addView(row)
        }

        val curT = ScheduleRepository.getElementTransform(rootJson, selectedElementKey)
        val scalePct = (curT.scale * 100).toInt()

        // Scale slider for selected element
        val scHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        scHeader.addView(TextView(context).apply {
            text = "Масштаб элемента"
            textSize = 11.5f
            setTextColor(Color.parseColor("#B6BECB"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val scLabel = TextView(context).apply {
            text = "$scalePct%"
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
        }
        scHeader.addView(scLabel)
        container.addView(scHeader)

        container.addView(SeekBar(context).apply {
            max = 120 // 60% .. 180%
            progress = (scalePct - 60).coerceIn(0, 120)
            setPadding(0, dp(6), 0, dp(6))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    scLabel.text = "${60 + p}%"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val nextScale = (60 + (sb?.progress ?: 40)) / 100f
                    ScheduleRepository.updateElementTransform(context, selectedElementKey) {
                        it.scale = nextScale
                    }
                    ScheduleWidgetProvider.refreshAllWidgets(context)
                    onRefreshAll()
                }
            })
        })

        // D-Pad buttons for X/Y position offset
        val posRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        posRow.addView(TextView(context).apply {
            text = "Сдвиг: X=${curT.offsetX.toInt()}dp, Y=${curT.offsetY.toInt()}dp"
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#B6BECB"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        listOf(
            "←" to (-2f to 0f),
            "→" to (2f to 0f),
            "↑" to (0f to -2f),
            "↓" to (0f to 2f)
        ).forEach { (arrow, delta) ->
            posRow.addView(TextView(context).apply {
                text = arrow
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded("#1C2027", 7f, "#18FFFFFF")
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(30)).apply { leftMargin = dp(4) }
                setOnClickListener {
                    ScheduleRepository.updateElementTransform(context, selectedElementKey) {
                        it.offsetX = (it.offsetX + delta.first).coerceIn(-60f, 60f)
                        it.offsetY = (it.offsetY + delta.second).coerceIn(-60f, 60f)
                    }
                    ScheduleWidgetProvider.refreshAllWidgets(context)
                    onRefreshAll()
                }
            })
        }
        container.addView(posRow)
    }

    fun applyPreviewScaleAndTransforms(
        context: Context,
        fontScale: Float,
        statusTv: View,
        heroIconWrap: View,
        heroTitleWrap: View,
        heroTitleTv: TextView,
        heroRoomTv: TextView?,
        heroTimeTv: TextView,
        cdTv: TextView,
        pb: View,
        rightHeader: View,
        rightTitleTv: TextView,
        dayRightTv: TextView,
        rightScroll: View
    ) {
        val density = context.resources.displayMetrics.density
        val rootJson = ScheduleRepository.loadJson(context)

        (statusTv as? TextView)?.textSize = 11.5f * fontScale
        heroTitleTv.textSize = 14f * fontScale
        heroRoomTv?.textSize = 10.5f * fontScale
        heroTimeTv.textSize = 14f * fontScale
        cdTv.textSize = 11f * fontScale
        rightTitleTv.textSize = 12.5f * fontScale
        dayRightTv.textSize = 12f * fontScale

        fun bindTransform(v: View, key: String) {
            val t = ScheduleRepository.getElementTransform(rootJson, key)
            v.scaleX = t.scale
            v.scaleY = t.scale
            v.translationX = t.offsetX * density
            v.translationY = t.offsetY * density
        }

        bindTransform(statusTv, "status")
        bindTransform(heroIconWrap, "heroIcon")
        bindTransform(heroTitleWrap, "heroTitle")
        bindTransform(heroTimeTv, "heroTime")
        bindTransform(cdTv, "countdown")
        bindTransform(pb, "progress")
        bindTransform(rightHeader, "rightHeader")
        bindTransform(rightScroll, "rightList")
    }
}

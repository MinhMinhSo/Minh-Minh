package com.minhminhso.biberon.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.minhminhso.biberon.R
import com.minhminhso.biberon.data.VolumeAggregator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class VolumesChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var data: List<VolumeAggregator.DailyTotals> = emptyList()

    private val density = resources.displayMetrics.density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33000000
        strokeWidth = density
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF757575.toInt()
        textSize = 9f * density
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF757575.toInt()
        textSize = 9f * density
        textAlign = Paint.Align.RIGHT
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF757575.toInt()
        textSize = 14f * density
        textAlign = Paint.Align.CENTER
    }
    private val formulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        .apply { color = ContextCompat.getColor(context, R.color.chart_formula) }
    private val breastPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        .apply { color = ContextCompat.getColor(context, R.color.chart_breast) }
    private val pumpedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        .apply { color = ContextCompat.getColor(context, R.color.chart_pumped) }

    private val dayFormat = SimpleDateFormat("dd/MM", Locale.getDefault())

    fun setData(data: List<VolumeAggregator.DailyTotals>) {
        this.data = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 36f * density
        val right = width - 6f * density
        val top = 10f * density
        val bottom = height - 20f * density

        if (data.isEmpty()) {
            canvas.drawText(
                context.getString(R.string.chart_no_data),
                width / 2f,
                height / 2f,
                emptyPaint
            )
            return
        }

        val maxTotal = max(100, data.maxOf { it.totalMilk })
        for (i in 0..2) {
            val value = maxTotal * i / 2
            val y = bottom - (bottom - top) * i / 2f
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(value.toString(), left - 4f * density, y + 3f * density, valuePaint)
        }

        val groupWidth = (right - left) / data.size
        val barWidth = groupWidth * 0.72f / 3f
        val startOffset = groupWidth * 0.14f

        data.forEachIndexed { index, day ->
            val groupLeft = left + index * groupWidth
            val series = listOf(
                day.formula to formulaPaint,
                day.breastMilk to breastPaint,
                day.pumped to pumpedPaint
            )
            series.forEachIndexed { seriesIndex, (value, paint) ->
                if (value > 0) {
                    val barHeight = max(2f * density, (bottom - top) * value / maxTotal)
                    val barLeft = groupLeft + startOffset + seriesIndex * barWidth
                    canvas.drawRect(barLeft, bottom - barHeight, barLeft + barWidth, bottom, paint)
                }
            }
            if (groupWidth >= 30f * density || index % 2 == 0) {
                canvas.drawText(
                    dayFormat.format(Date(day.dayStart)),
                    groupLeft + groupWidth / 2f,
                    height - 5f * density,
                    axisPaint
                )
            }
        }
    }
}

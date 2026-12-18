package com.minhminhso.biberon.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.minhminhso.biberon.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class VolumesChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var data: List<ChartDay> = emptyList()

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

    private val dayFormat = SimpleDateFormat("dd/MM", Locale.getDefault())

    fun setData(data: List<ChartDay>) {
        this.data = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 40f * density
        val right = width - 6f * density
        val top = 10f * density
        val bottom = height - 20f * density

        if (data.isEmpty() || data.all { it.segments.all { s -> s.value <= 0 } }) {
            canvas.drawText(
                context.getString(R.string.chart_no_data),
                width / 2f,
                height / 2f,
                emptyPaint
            )
            return
        }

        val maxTotal = max(
            100,
            data.maxOf { day -> day.segments.sumOf { it.value } }
        )
        for (i in 0..2) {
            val value = maxTotal * i / 2
            val y = bottom - (bottom - top) * i / 2f
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(value.toString(), left - 4f * density, y + 3f * density, valuePaint)
        }

        val groupWidth = (right - left) / data.size
        val barWidth = groupWidth * 0.6f

        data.forEachIndexed { index, day ->
            val groupLeft = left + index * groupWidth
            val barLeft = groupLeft + (groupWidth - barWidth) / 2f
            var stackTop = bottom
            for (segment in day.segments) {
                if (segment.value <= 0) continue
                val segmentHeight = max(2f * density, (bottom - top) * segment.value / maxTotal)
                val segmentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = segment.color }
                val top2 = stackTop - segmentHeight
                canvas.drawRect(barLeft, top2, barLeft + barWidth, stackTop, segmentPaint)
                stackTop = top2
            }
            if (groupWidth >= 34f * density || index % 3 == 0) {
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

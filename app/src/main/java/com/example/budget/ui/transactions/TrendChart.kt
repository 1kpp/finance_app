package com.example.budget.ui.transactions

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.example.budget.R
import com.example.budget.format.MoneyFormat

class TrendChart(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11 * dp }
    private var labels = emptyList<String>()
    private var series = emptyList<List<Double>>()
    private var legend = emptyList<String>()
    private var lines = false

    fun show(axis: List<String>, names: List<String>, values: List<List<Double>>, cumulative: Boolean) {
        labels = axis
        legend = names
        series = values
        lines = cumulative
        contentDescription = names.mapIndexed { i, name ->
            name + values[i].mapIndexed { j, v -> " ${axis[j]}: ${MoneyFormat.format(v)}" }.joinToString()
        }.joinToString(". ")
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (labels.isEmpty()) return
        val peak = series.maxOf { it.maxOrNull() ?: 0.0 }
        val scale = peak.takeIf { it > 0 } ?: 1.0
        val base = height - 19 * dp
        val top = 40 * dp
        val step = width.toFloat() / labels.size
        fun x(i: Int) = (i + 0.5f) * step
        fun y(value: Double) = base - (base - top) * (value / scale).toFloat()
        pen.color = resources.getColor(R.color.budget_text_secondary)
        pen.textAlign = Paint.Align.LEFT
        canvas.drawText(MoneyFormat.format(peak), 0f, top - 4 * dp, pen)
        pen.strokeWidth = dp
        for (i in 0..2) {
            val level = y(scale * i / 2)
            pen.color = resources.getColor(R.color.budget_bar_track)
            canvas.drawLine(0f, level, width.toFloat(), level, pen)
        }
        pen.color = resources.getColor(R.color.budget_on_background)
        pen.textAlign = Paint.Align.CENTER
        labels.forEachIndexed { i, label ->
            if (!lines || i == 0 || (i + 1) % 7 == 0) {
                canvas.drawText(label, x(i), height - 4 * dp, pen)
            }
        }
        pen.textAlign = Paint.Align.LEFT
        pen.strokeWidth = 2 * dp
        series.forEachIndexed { index, values ->
            val color = when {
                index == 1 -> R.color.budget_expense_bar
                lines -> R.color.budget_text_secondary
                else -> R.color.budget_income_bar
            }
            pen.color = resources.getColor(color)
            val left = index * width / 2f
            canvas.drawText(legend[index], left + 24 * dp, 14 * dp, pen)
            if (lines && index == 0) pen.pathEffect = DashPathEffect(floatArrayOf(4 * dp, 2 * dp), 0f)
            canvas.drawLine(left, 10 * dp, left + 19 * dp, 10 * dp, pen)
            values.forEachIndexed { i, value ->
                if (lines) {
                    if (i > 0) canvas.drawLine(x(i - 1), y(values[i - 1]), x(i), y(value), pen)
                    if (i == values.lastIndex) canvas.drawCircle(x(i), y(value), 3 * dp, pen)
                } else {
                    val center = x(i) + (index - 0.5f) * step * 0.39f
                    canvas.drawRect(center - step * 0.17f, y(value), center + step * 0.17f, base, pen)
                }
            }
            pen.pathEffect = null
        }
    }
}

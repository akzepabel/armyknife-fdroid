package de.akzepabel.armyknife.widgets

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.ScrollView
import android.widget.TextView

/** Debug only: every widget's layouts at typical cell sizes. */
class WidgetPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(40), dp(16), dp(16)) }
        fun show(label: String, views: () -> RemoteViews, width: Int, height: Int) {
            column.addView(TextView(this).apply { text = label; setTextColor(Color.WHITE) })
            val frame = FrameLayout(this)
            frame.addView(views().apply(this, frame))
            column.addView(frame, LinearLayout.LayoutParams(dp(width), dp(height)).apply { bottomMargin = dp(12) })
        }

        WorldClockWidget.views(this).let { (small, large) ->
            show("World clock · small", small, 170, 170)
            show("World clock · large", large, 320, 170)
        }
        // One row is about 92 dp high on Lawnchair's default grid.
        TimerWidget.views(this).let { (small, wide, large) ->
            show("Timer · small", small, 170, 80)
            show("Timer · 4×1", wide, 320, 88)
            show("Timer · large", large, 320, 170)
        }
        SpotWidget.views(this).let {
            show("Spots · small", it.second, 170, 80)
            show("Spots · large", it.third, 320, 170)
        }
        SunWidget.views(this).let { (small, wide, large) ->
            show("Sun · small", small, 170, 80)
            show("Sun · 4×1", wide, 320, 88)
            show("Sun · large", large, 320, 170)
        }
        TodayWidget.views(this).let {
            show("Today · small", it.small, 170, 80)
            show("Today · 4×1", it.wide, 320, 88)
            show("Today · 2×2", it.medium, 170, 170)
            show("Today · large", it.large, 320, 170)
        }
        // The 1×1 spot button.
        show("Spots · 1×1", SpotWidget.views(this).first, 72, 80)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.rgb(0x40, 0x48, 0x50)); addView(column) })
    }
}

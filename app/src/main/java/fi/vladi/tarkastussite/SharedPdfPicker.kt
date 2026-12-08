package fi.vladi.tarkastussite

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import fi.vladi.tarkastussite.SiteSuiteStyle.dp

/** The common PDF browser is visually aligned with Cloud, with Site's native components. */
internal object SharedPdfPicker {
    const val ROOT_TITLE = "Tarkastus PDF"

    fun caption(name: String, folder: Boolean) =
        (if (folder) "▸ " else "PDF · ") + DrivePdfPreview.displayName(name)

    fun show(
        activity: Activity,
        builder: AlertDialog.Builder,
        title: String,
        language: String,
        entries: List<String>,
        status: String?,
        select: (Int) -> Unit,
        refresh: () -> Unit,
        back: () -> Unit,
    ): AlertDialog {
        val copy = DrivePdfLabels.browser(language)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24), dp(8), dp(24), 0)
        }
        val cap = (activity.resources.configuration.screenHeightDp * 0.52f).toInt().coerceIn(72, 420)
        if (entries.isNotEmpty()) {
            val files = object : ListView(activity) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val given = View.MeasureSpec.getSize(heightMeasureSpec)
                    val maximum = if (View.MeasureSpec.getMode(heightMeasureSpec) == View.MeasureSpec.UNSPECIFIED)
                        dp(cap) else minOf(dp(cap), given)
                    super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maximum, View.MeasureSpec.AT_MOST))
                }
            }.apply {
                divider = ColorDrawable(Color.TRANSPARENT)
                dividerHeight = dp(8)
                selector = ColorDrawable(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
                adapter = object : BaseAdapter() {
                    override fun getCount() = entries.size
                    override fun getItem(position: Int) = entries[position]
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val row = (convertView as? TextView) ?: TextView(activity).apply {
                            SiteSuiteStyle.text(this, 16f)
                            background = RippleDrawable(
                                ColorStateList.valueOf(0x2123655d),
                                GradientDrawable().apply {
                                    setColor(Color.WHITE)
                                    setStroke(dp(1), 0xff7f9388.toInt())
                                    cornerRadius = dp(SiteSuiteStyle.CORNER).toFloat()
                                }, null
                            )
                            setTextColor(SiteSuiteStyle.ACCENT)
                            gravity = Gravity.START or Gravity.CENTER_VERTICAL
                            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                            minimumHeight = dp(SiteSuiteStyle.TOUCH)
                            setPaddingRelative(dp(16), dp(10), dp(16), dp(10))
                        }
                        row.text = getItem(position)
                        return row
                    }
                }
            }
            content.addView(files, LinearLayout.LayoutParams(-1, -2))
        } else if (status != null) {
            content.addView(TextView(activity).apply {
                text = status
                SiteSuiteStyle.text(this, 16f)
                setPaddingRelative(0, dp(8), 0, dp(8))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        val refreshButton = android.widget.Button(activity, null, android.R.attr.borderlessButtonStyle).apply {
            text = copy.refresh
            isAllCaps = false
            SiteSuiteStyle.text(this, 14f)
            setTextColor(SiteSuiteStyle.ACCENT)
            minimumHeight = dp(SiteSuiteStyle.TOUCH)
            minHeight = minimumHeight
            setPaddingRelative(dp(12), 0, dp(12), 0)
        }
        content.addView(refreshButton, LinearLayout.LayoutParams(-2, -2).apply { topMargin = content.dp(4) })
        val heading = TextView(activity).apply {
            text = title
            SiteSuiteStyle.text(this, 22f)
            setPaddingRelative(dp(24), dp(20), dp(24), dp(6))
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        }
        val dialog = builder.setCustomTitle(heading).setView(content)
            .setNegativeButton("← " + copy.back) { _, _ -> back() }.create()
        // Close before handing control to the folder loader or the in-app PDF preview.
        if (entries.isNotEmpty()) {
            (content.getChildAt(0) as ListView).setOnItemClickListener { _, _, position, _ ->
                dialog.dismiss()
                select(position)
            }
        }
        refreshButton.setOnClickListener {
            dialog.dismiss()
            refresh()
        }
        dialog.show()
        val surface = GradientDrawable().apply {
            setColor(SiteSuiteStyle.CANVAS)
            cornerRadius = content.dp(24).toFloat()
        }
        dialog.window?.setBackgroundDrawable(InsetDrawable(surface, content.dp(16), content.dp(12), content.dp(16), content.dp(12)))
        return dialog
    }
}

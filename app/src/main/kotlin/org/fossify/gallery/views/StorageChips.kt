package org.fossify.gallery.views

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.core.view.updatePadding
import org.fossify.commons.databinding.ItemBreadcrumbBinding
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getDialogBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.helpers.MEDIUM_ALPHA

// how much of the accent color the selected chip is filled with: enough to tell it apart at a
// glance, little enough that its label is still read against it in either theme
private const val SELECTED_FILL_ALPHA = 0.2f

// A row of chips to pick a storage from, one of them highlighted, drawn like the root crumb
// of commons' Breadcrumbs so that it sits next to a folder list without looking foreign.
// The folder pickers show the device's storages and pCloud in it.
// The selected chip is filled with the accent color and given a solid stroke, the others keep
// the dialog's own background and a faint stroke: a text color alone is easy to miss
class StorageChips(context: Context, attrs: AttributeSet) : HorizontalScrollView(context, attrs) {
    class Chip(val tag: Any, val label: String)

    private val inflater = LayoutInflater.from(context)
    private val itemsLayout = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val textColors = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_activated), intArrayOf()),
        intArrayOf(context.getProperPrimaryColor(), context.getProperTextColor())
    )

    // handed the tag of the chip that was tapped, highlighted or not
    var onChipClicked: ((tag: Any) -> Unit)? = null

    init {
        isHorizontalScrollBarEnabled = false
        addView(itemsLayout, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun setChips(chips: List<Chip>, selectedTag: Any?) {
        val fontSize = context.getTextSize()
        val horizontalPadding = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.normal_margin)
        val spacing = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.small_margin)
        val strokeWidth = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.one_dp)
        val primaryColor = context.getProperPrimaryColor()
        // the item layout is the text view itself, so the activated state the selection sets on
        // it reaches its background as well
        val fillColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_activated), intArrayOf()),
            intArrayOf(primaryColor.adjustAlpha(SELECTED_FILL_ALPHA), context.getDialogBackgroundColor())
        )

        val strokeColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_activated), intArrayOf()),
            intArrayOf(primaryColor, primaryColor.adjustAlpha(MEDIUM_ALPHA))
        )

        itemsLayout.removeAllViews()
        chips.forEach { chip ->
            ItemBreadcrumbBinding.inflate(inflater, itemsLayout, false).apply {
                breadcrumbText.text = chip.label
                breadcrumbText.setTextColor(textColors)
                breadcrumbText.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
                breadcrumbText.updatePadding(left = horizontalPadding, right = horizontalPadding)
                (breadcrumbText.background.mutate() as? RippleDrawable)?.let { ripple ->
                    (ripple.getDrawable(0) as? GradientDrawable)?.apply {
                        color = fillColors
                        setStroke(strokeWidth, strokeColors)
                    }
                }

                breadcrumbText.setOnClickListener { onChipClicked?.invoke(chip.tag) }
                root.tag = chip.tag
                val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                params.marginEnd = spacing
                itemsLayout.addView(root, params)
            }
        }

        select(selectedTag)
    }

    // The selected chip is also scrolled into view: a swipe of the list beside the row walks to
    // the chips past its edge, and one highlighted out of sight reads as none selected
    fun select(tag: Any?) {
        var selected: View? = null
        for (i in 0 until itemsLayout.childCount) {
            val chip = itemsLayout.getChildAt(i)
            chip.isActivated = chip.tag == tag
            if (chip.isActivated) {
                selected = chip
            }
        }

        selected?.let { chip -> post { scrollIntoView(chip) } }
    }

    private fun scrollIntoView(chip: View) {
        val visibleWidth = width - paddingLeft - paddingRight
        if (visibleWidth <= 0) {
            return
        }

        when {
            chip.left < scrollX -> smoothScrollTo(chip.left, 0)
            chip.right > scrollX + visibleWidth -> smoothScrollTo(chip.right - visibleWidth, 0)
        }
    }
}

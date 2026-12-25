package app.knhub.android

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.text.InputType
import android.view.*
import android.widget.*

const val FULL = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
const val WHITE = Color.WHITE
val navy = Color.rgb(20, 47, 83)
val blue = Color.rgb(22, 90, 192)
val ink = Color.rgb(20, 41, 70)
val muted = Color.rgb(76, 96, 121)
val line = Color.rgb(217, 226, 238)
val paper = Color.rgb(244, 247, 252)
val pale = Color.rgb(229, 240, 255)
val teal = Color.rgb(0, 108, 96)
val mint = Color.rgb(222, 246, 239)
val coral = Color.rgb(167, 62, 42)
val peach = Color.rgb(255, 235, 226)

fun Context.dp(v: Int) = (resources.displayMetrics.density * v + 0.5f).toInt()
fun View.pad(x: Int, y: Int = x) = setPadding(context.dp(x), context.dp(y), context.dp(x), context.dp(y))
fun Context.round(color: Int, radius: Int = 16, border: Int = 0) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
    if (border != 0) setStroke(dp(1), border)
}
fun <T: View> LinearLayout.attach(v: T, w: Int = FULL, h: Int = WRAP, weight: Float = 0f): T {
    addView(v, LinearLayout.LayoutParams(w, h, weight))
    return v
}
fun LinearLayout.gap(size: Int) {
    val n = context.dp(size)
    attach(Space(context), n, n)
}
fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun LinearLayout.stack(weight: Float = 0f) = attach(context.column(), if (weight > 0) 0 else FULL, WRAP, weight)
fun LinearLayout.row() = attach(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL })
fun LinearLayout.panel(color: Int = WHITE) = stack().apply {
    background = context.round(color, 20, if (color == WHITE) line else 0)
    pad(16)
}
fun LinearLayout.label(value: String, size: Int = 15, color: Int = ink, strong: Boolean = false,
                       weight: Float = 0f) = attach(TextView(context).apply {
    text = value
    textSize = size.toFloat()
    setTextColor(color)
    typeface = Typeface.create(if (strong) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    setLineSpacing(0f, 1.08f)
    if (size >= 20) isAccessibilityHeading = true
}, if (weight > 0) 0 else FULL, WRAP, weight)

fun View.tap(action: () -> Unit) {
    foreground = RippleDrawable(android.content.res.ColorStateList.valueOf(0x260B65CC),
        null, context.round(WHITE, 14))
    isFocusable = true
    setOnClickListener { action() }
}

fun LinearLayout.icon(res: Int, color: Int = navy, size: Int = 24) =
    attach(ImageView(context).apply {
        setImageResource(res)
        setColorFilter(color)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, context.dp(size), context.dp(size))

fun LinearLayout.tool(res: Int, title: String, bg: Int = pale, color: Int = blue, action: () -> Unit) =
    icon(res, color, 48).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = title
        tooltipText = title
        pad(12)
        background = context.round(bg, 15)
        tap(action)
    }

fun LinearLayout.action(title: String, res: Int = 0, primary: Boolean = true, action: () -> Unit) =
    attach(Button(context).apply {
        isAllCaps = false
        text = title
        textSize = 15f
        setSingleLine(false)
        maxLines = Int.MAX_VALUE
        ellipsize = null
        gravity = Gravity.CENTER
        minimumHeight = context.dp(50)
        minWidth = 0
        minimumWidth = 0
        letterSpacing = 0f
        val color = if (primary) WHITE else blue
        setTextColor(color)
        backgroundTintList = null
        background = context.round(if (primary) blue else pale, 14)
        stateListAnimator = null
        pad(14, 12)
        if (res != 0) {
            val icon = context.getDrawable(res)!!.mutate()
            icon.setTint(color)
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
            compoundDrawablePadding = context.dp(8)
        }
        tap(action)
    })

fun EditText.fitHint(full: String, short: String) {
    hint = full
    addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
        val available = right - left - compoundPaddingLeft - compoundPaddingRight
        val next = if (paint.measureText(full) <= available) full else short
        if (hint.toString() != next) hint = next
    }
}

fun LinearLayout.field(title: String, hintText: String = "", input: Int = InputType.TYPE_CLASS_TEXT,
                       value: String = ""): EditText {
    val caption = label(title, 14, muted, true)
    gap(5)
    return attach(EditText(context).apply {
        id = View.generateViewId()
        caption.labelFor = id
        setTextColor(ink)
        setHintTextColor(muted)
        background = context.round(WHITE, 14, line)
        textSize = 16f
        minimumHeight = context.dp(52)
        inputType = input
        isSingleLine = true
        fitHint(hintText, "")
        setText(value)
        pad(14, 12)
    })
}

class Choice(val view: Button, var index: Int)
fun LinearLayout.choice(title: String, options: List<String>, initial: Int = 0): Choice {
    label(title, 14, muted, true)
    gap(5)
    val start = initial.coerceIn(0, options.lastIndex)
    lateinit var choice: Choice
    val button = action(options[start], R.drawable.ic_chevron_down, false) {
        val list = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, options) {
            override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
                return ((recycled as? TextView) ?: TextView(context)).apply {
                    text = options[position]
                    textSize = 16f
                    setTextColor(if (position == choice.index) blue else ink)
                    setBackgroundColor(if (position == choice.index) pale else WHITE)
                    minimumHeight = context.dp(52)
                    gravity = Gravity.CENTER_VERTICAL
                    pad(20, 12)
                }
            }
        }
        AlertDialog.Builder(context).setTitle(title)
            .setAdapter(list) { _, i ->
                choice.index = i
                choice.view.text = options[i]
                choice.view.contentDescription = "$title, ${options[i]}"
            }.show()
    }
    button.gravity = Gravity.START or Gravity.CENTER_VERTICAL
    button.contentDescription = "$title, ${options[start]}"
    button.background = context.round(WHITE, 14, line)
    button.setTextColor(ink)
    choice = Choice(button, start)
    return choice
}

fun LinearLayout.caption(title: String) {
    gap(20)
    label(title, 20, ink, true)
    gap(12)
}

// Pair short actions only where both labels have room. Longer labels can still wrap.
fun LinearLayout.pair(a: (LinearLayout) -> Unit, b: (LinearLayout) -> Unit) {
    val config = resources.configuration
    if (config.screenWidthDp / config.fontScale >= 380) {
        val buttons = row().apply { isBaselineAligned = false }
        a(buttons.stack(1f))
        buttons.gap(10)
        b(buttons.stack(1f))
    } else {
        a(this)
        gap(8)
        b(this)
    }
}

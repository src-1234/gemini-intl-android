package com.geminiintl.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val ink = Color.parseColor("#1F1F1F")
    private val grey = Color.parseColor("#8B8B8B")
    private val cardBg = Color.parseColor("#F8F9FA")
    private val cardLine = Color.parseColor("#E8EAED")

    private val history = ArrayList<Msg>()
    private val pool = Executors.newSingleThreadExecutor()

    private lateinit var root: FrameLayout
    private lateinit var home: View
    private lateinit var chat: View
    private lateinit var chatList: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var homeInput: EditText
    private lateinit var chatInput: EditText
    private lateinit var homeChipLabel: TextView
    private lateinit var chatChipLabel: TextView
    private var typing: View? = null
    private var busy = false

    private var models = ArrayList(Config.FALLBACK_MODELS.toList())
    private var model = "gemini-4-argon"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sp = getSharedPreferences("gemini", Context.MODE_PRIVATE)
        val saved = sp.getString("model", "")
        if (!saved.isNullOrEmpty()) model = saved

        root = FrameLayout(this)
        root.setBackgroundColor(Color.WHITE)
        home = buildHome()
        chat = buildChat()
        chat.visibility = View.GONE
        root.addView(home)
        root.addView(chat)
        setContentView(root)

        refreshChips()
        pool.execute {
            val list = ChatApi.listModels()
            runOnUiThread {
                if (list.isNotEmpty()) {
                    models = ArrayList(list)
                    if (!models.contains(model)) {
                        var pick = ""
                        for (p in Config.PREFERRED) if (models.contains(p)) { pick = p; break }
                        if (pick.isEmpty()) pick = models[0]
                        model = pick
                        getSharedPreferences("gemini", Context.MODE_PRIVATE)
                            .edit().putString("model", model).apply()
                    }
                    refreshChips()
                }
            }
        }
    }

    // ================= 首页（复刻截图） =================

    private fun buildHome(): View {
        val page = FrameLayout(this)
        page.setBackgroundColor(Color.WHITE)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(18), dp(14), dp(18), 0)
        bar.addView(logo(26))
        bar.addView(wordmark(), lin(dp(8), -2, 0))
        val chip = chipView(true)
        bar.addView(chip, lin(dp(12), -2, 0))
        page.addView(bar, FrameLayout.LayoutParams(-1, -2))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(dp(20), 0, dp(20), 0)

        val hello = gradientText("Hello", 62, true,
            intArrayOf(Color.parseColor("#4285F4"), Color.parseColor("#7B61F6"),
                Color.parseColor("#B93FC4"), Color.parseColor("#E5457C"),
                Color.parseColor("#F0733C")))
        hello.gravity = Gravity.CENTER
        col.addView(hello, lin(0, -2, 0))

        val sub = gradientText("What should we do today?", 26, false,
            intArrayOf(Color.parseColor("#4285F4"), Color.parseColor("#7B61F6"),
                Color.parseColor("#C34AA8"), Color.parseColor("#E08A4E"),
                Color.parseColor("#C9A227")))
        sub.gravity = Gravity.CENTER
        col.addView(sub, lin(0, -2, dp(4)))

        col.addView(suggestions(), lin(0, -2, dp(34)))

        val flp = FrameLayout.LayoutParams(-1, -2)
        flp.topMargin = dp(76)
        page.addView(col, flp)

        homeInput = EditText(this)
        page.addView(inputBar(homeInput, { t -> submit(t) }), bottomBar(dp(26), dp(44)))
        return page
    }

    private fun suggestions(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val items = arrayOf(
            arrayOf("✈", "Plan a weekend trip"),
            arrayOf("▤", "Create workout plan"),
            arrayOf("✦", "Summarize an article"),
            arrayOf("☕", "Write a joke")
        )
        for (it in items) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(18), dp(16), dp(18), dp(16))
            card.background = round(cardBg, dp(18), cardLine, 1)
            val ic = TextView(this)
            ic.text = it[0]
            ic.textSize = 17f
            ic.setTextColor(ink)
            card.addView(ic, lin(0, -2, 0))
            val tx = TextView(this)
            tx.text = it[1]
            tx.textSize = 15f
            tx.setTextColor(ink)
            card.addView(tx, lin(0, -2, dp(22)))
            val lp = lin(dp(14), -2, 0)
            card.layoutParams = lp
            card.setOnClickListener { v -> submit(it[1]) }
            row.addView(card)
        }
        val scroll = HorizontalScrollView(this)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.setPadding(dp(16), 0, dp(16), 0)
        scroll.addView(row)
        return scroll
    }

    // ================= 会话页 =================

    private fun buildChat(): View {
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setBackgroundColor(Color.WHITE)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(12), dp(12), dp(12), dp(6))

        val back = IconView(this, IconView.BACK)
        back.setOnClickListener { showHome() }
        bar.addView(back, sq(40))
        bar.addView(logo(22), lin(dp(4), -2, 0))
        val w = wordmark(18)
        bar.addView(w, lin(dp(7), -2, 0))
        bar.addView(chipView(false), lin(dp(10), -2, 0))
        val spacer = View(this)
        bar.addView(spacer, LinearLayout.LayoutParams(0, -2, 1f))
        val plus = IconView(this, IconView.PLUS)
        plus.setOnClickListener { newChat() }
        bar.addView(plus, sq(40))
        page.addView(bar, LinearLayout.LayoutParams(-1, -2))

        chatScroll = ScrollView(this)
        chatScroll.isVerticalScrollBarEnabled = false
        chatList = LinearLayout(this)
        chatList.orientation = LinearLayout.VERTICAL
        chatList.setPadding(dp(18), dp(10), dp(18), dp(14))
        chatScroll.addView(chatList)
        page.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        chatInput = EditText(this)
        val holder = LinearLayout(this)
        holder.setPadding(dp(20), dp(4), dp(20), dp(16))
        holder.addView(inputBar(chatInput, { t -> submit(t) }))
        page.addView(holder, LinearLayout.LayoutParams(-1, -2))
        return page
    }

    private fun bubbleUser(text: String) {
        val row = LinearLayout(this)
        row.gravity = Gravity.END
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 15.5f
        tv.setTextColor(ink)
        tv.setPadding(dp(16), dp(11), dp(16), dp(11))
        tv.maxWidth = (screenW() * 0.80f).toInt()
        tv.background = round(Color.parseColor("#EEF1F6"), dp(20), Color.TRANSPARENT, 0)
        row.addView(tv)
        chatList.addView(row, lin(0, -2, dp(8)))
    }

    private fun bubbleBot(text: String) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP
        row.addView(logo(20), lin(0, -2, 0))
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 15.5f
        tv.setTextColor(ink)
        tv.setPadding(dp(12), 0, 0, 0)
        tv.setLineSpacing(dp(4).toFloat(), 1f)
        tv.setTextIsSelectable(true)
        row.addView(tv, lin(0, -2, 0))
        chatList.addView(row, lin(0, -2, dp(12)))
    }

    private fun showTyping() {
        hideTyping()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(logo(20))
        val tv = TextView(this)
        tv.text = "正在思考…"
        tv.textSize = 14f
        tv.setTextColor(grey)
        tv.setPadding(dp(12), 0, 0, 0)
        row.addView(tv)
        chatList.addView(row, lin(0, -2, dp(12)))
        typing = row
    }

    private fun hideTyping() {
        val t = typing
        if (t != null) {
            chatList.removeView(t)
            typing = null
        }
    }

    // ================= 交互 =================

    private fun submit(textRaw: String) {
        val text = textRaw.trim()
        if (text.isEmpty() || busy) return
        homeInput.setText("")
        chatInput.setText("")
        showChat()
        bubbleUser(text)
        history.add(Msg("user", text))
        showTyping()
        scrollBottom()
        busy = true
        val used = model
        pool.execute {
            val res = ChatApi.chat(used, history)
            runOnUiThread {
                hideTyping()
                busy = false
                if (res.ok) {
                    history.add(Msg("assistant", res.text))
                    bubbleBot(res.text)
                } else {
                    history.removeAt(history.size - 1)
                    bubbleBot(why(res.error, res.model))
                }
                scrollBottom()
            }
        }
    }

    private fun why(err: String, m: String): String {
        return when (err) {
            "MODEL_NOT_FOUND" -> "当前 Key 没有开通 $m 通道，请点顶部的模型名换一个 Gemini 模型再试。"
            "KEY_INVALID" -> "接口鉴权失败，内置 Key 可能已失效，请在 apibox 控制台检查。"
            "QUOTA" -> "该 Key 的额度或并发已用尽，稍后再试或到控制台充值。"
            "TIMEOUT" -> "请求超时了，网络或通道较慢，请再发一次。"
            "NETWORK" -> "网络连接失败，请确认设备可以访问境外接口。"
            "EMPTY" -> "模型返回了空内容，换个问题或换模型再试。"
            else -> "调用失败（$err），请稍后重试。"
        }
    }

    private fun newChat() {
        history.clear()
        chatList.removeAllViews()
        typing = null
        showHome()
    }

    private fun showChat() {
        home.visibility = View.GONE
        chat.visibility = View.VISIBLE
    }

    private fun showHome() {
        chat.visibility = View.GONE
        home.visibility = View.VISIBLE
        hideKeyboard()
    }

    private fun refreshChips() {
        val label = shortName(model)
        homeChipLabel.text = label
        chatChipLabel.text = label
    }

    private fun shortName(id: String): String {
        var s = id
        if (s.startsWith("gemini-")) s = s.substring(7)
        val parts = s.split("-")
        val sb = StringBuilder()
        for (p in parts) {
            if (p.isEmpty()) continue
            sb.append(p[0].uppercase()).append(p.substring(1)).append(' ')
        }
        return sb.toString().trim()
    }

    private fun chipView(isHome: Boolean): View {
        val chip = LinearLayout(this)
        chip.orientation = LinearLayout.HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.setPadding(dp(12), dp(6), dp(9), dp(6))
        chip.background = round(Color.WHITE, dp(18), cardLine, 1)
        val tv = TextView(this)
        tv.text = shortName(model)
        tv.textSize = 13f
        tv.setTextColor(Color.parseColor("#444444"))
        chip.addView(tv)
        chip.addView(IconView(this, IconView.CARET, 12), lin(dp(4), -2, 0))
        chip.setOnClickListener { pickModel() }
        if (isHome) homeChipLabel = tv else chatChipLabel = tv
        return chip
    }

    private fun pickModel() {
        val names = ArrayList<String>()
        for (m in models) names.add(shortName(m))
        AlertDialog.Builder(this)
            .setTitle("切换 Gemini 模型")
            .setSingleChoiceItems(names.toTypedArray(), models.indexOf(model)) { d, which ->
                model = models[which]
                getSharedPreferences("gemini", Context.MODE_PRIVATE)
                    .edit().putString("model", model).apply()
                refreshChips()
                d.dismiss()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ================= 输入条 =================

    private fun inputBar(input: EditText, onSend: (String) -> Unit): View {
        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setPadding(dp(16), dp(10), dp(10), dp(10))
        pill.background = round(Color.WHITE, dp(30), Color.parseColor("#DCE0E5"), 1)

        pill.addView(logo(22))
        input.background = null
        input.hint = "Ask Gemini"
        input.setTextColor(ink)
        input.setHintTextColor(grey)
        input.textSize = 15.5f
        input.setSingleLine(false)
        input.maxLines = 4
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setPadding(dp(11), dp(4), dp(6), dp(4))
        pill.addView(input, lin(0, -2, 1f))
        input.setOnEditorActionListener { _, _, _ -> onSend(input.text.toString()); true }

        val mic = IconView(this, IconView.MIC)
        mic.setOnClickListener { onSend(input.text.toString()) }
        pill.addView(mic, sq(38))
        val send = IconView(this, IconView.SEND)
        send.setOnClickListener { onSend(input.text.toString()) }
        pill.addView(send, sq(38))
        return pill
    }

    private fun bottomBar(mb: Int, mx: Int): FrameLayout.LayoutParams {
        val lp = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        lp.bottomMargin = mb
        lp.leftMargin = mx
        lp.rightMargin = mx
        return lp
    }

    private fun logo(size: Int): ImageView {
        val iv = ImageView(this)
        val id = resources.getIdentifier("logo_gemini", "drawable", packageName)
        if (id != 0) iv.setImageResource(id)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        val lp = LinearLayout.LayoutParams(dp(size), dp(size))
        iv.layoutParams = lp
        return iv
    }

    private fun wordmark(size: Int = 20): TextView {
        val tv = TextView(this)
        tv.text = "Gemini"
        tv.textSize = size.toFloat()
        tv.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        tv.setTextColor(ink)
        return tv
    }

    private fun gradientText(t: String, size: Int, bold: Boolean, colors: IntArray): TextView {
        val tv = object : TextView(this) {
            override fun onDraw(canvas: Canvas) {
                if (width > 0) {
                    paint.shader = LinearGradient(0f, 0f, width.toFloat(), 0f, colors, null,
                        Shader.TileMode.CLAMP)
                }
                super.onDraw(canvas)
            }
        }
        tv.text = t
        tv.textSize = size.toFloat()
        tv.typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        tv.setTextColor(ink)
        return tv
    }

    // ================= 小工具 =================

    private fun round(bg: Int, radius: Int, stroke: Int, sw: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = radius.toFloat()
        d.setColor(bg)
        if (sw > 0) d.setStroke(sw, stroke)
        return d
    }

    private fun lin(left: Int, h: Int, weight: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, h, weight).also { it.leftMargin = left }

    private fun lin(left: Int, h: Int, weight: Int): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(-2, h)
        lp.leftMargin = left
        lp.width = if (weight > 0) 0 else -2
        lp.weight = weight.toFloat()
        return lp
    }

    private fun sq(size: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(size), dp(size))

    private fun scrollBottom() {
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(root.windowToken, 0)
    }

    private fun screenW(): Int = resources.displayMetrics.widthPixels
    private fun screenH(): Int = resources.displayMetrics.heightPixels
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ================= 图标 =================

    class IconView(ctx: Context, val kind: Int, val fixed: Int = 0) : View(ctx) {
        companion object {
            const val SEND = 0
            const val MIC = 1
            const val BACK = 2
            const val PLUS = 3
            const val CARET = 4
        }

        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onMeasure(w: Int, h: Int) {
            val s = if (fixed > 0) fixed else dp(20)
            setMeasuredDimension(s, s)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean = super.onTouchEvent(e)

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            p.color = Color.parseColor("#202124")
            p.strokeWidth = (if (fixed > 0) 1.6f else 2.0f) * resources.displayMetrics.density
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            when (kind) {
                SEND -> {
                    p.style = Paint.Style.FILL
                    val path = Path()
                    path.moveTo(w * 0.08f, h * 0.50f)
                    path.lineTo(w * 0.94f, h * 0.08f)
                    path.lineTo(w * 0.72f, h * 0.92f)
                    path.lineTo(w * 0.52f, h * 0.60f)
                    path.close()
                    c.drawPath(path, p)
                }
                MIC -> {
                    p.style = Paint.Style.STROKE
                    val cap = RectF(w * 0.36f, h * 0.10f, w * 0.64f, h * 0.56f)
                    c.drawRoundRect(cap, w * 0.14f, w * 0.14f, p)
                    val arc = RectF(w * 0.24f, h * 0.30f, w * 0.76f, h * 0.72f)
                    c.drawArc(arc, 20f, 140f, false, p)
                    c.drawLine(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.86f, p)
                    c.drawLine(w * 0.34f, h * 0.87f, w * 0.66f, h * 0.87f, p)
                }
                BACK -> {
                    p.style = Paint.Style.STROKE
                    c.drawLine(w * 0.16f, h * 0.5f, w * 0.86f, h * 0.5f, p)
                    c.drawLine(w * 0.16f, h * 0.5f, w * 0.44f, h * 0.24f, p)
                    c.drawLine(w * 0.16f, h * 0.5f, w * 0.44f, h * 0.76f, p)
                }
                PLUS -> {
                    p.style = Paint.Style.STROKE
                    c.drawLine(w * 0.5f, h * 0.20f, w * 0.5f, h * 0.80f, p)
                    c.drawLine(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f, p)
                }
                else -> {
                    p.style = Paint.Style.STROKE
                    c.drawLine(w * 0.20f, h * 0.36f, w * 0.50f, h * 0.64f, p)
                    c.drawLine(w * 0.50f, h * 0.64f, w * 0.80f, h * 0.36f, p)
                }
            }
        }

        private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    }
}

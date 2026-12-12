package com.aireply.keyboard.ime

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.aireply.keyboard.R
import com.aireply.keyboard.data.AiReplyApiClient
import com.aireply.keyboard.data.LocalChatStore
import com.aireply.keyboard.data.PrefsManager
import com.aireply.keyboard.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AiReplyKeyboardService : InputMethodService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: PrefsManager
    private lateinit var chatStore: LocalChatStore
    private lateinit var apiClient: AiReplyApiClient

    private lateinit var suggestionRow: LinearLayout
    private lateinit var statusBadge: TextView
    private lateinit var autoReplyBadge: TextView

    private var isShiftOn = false
    private val letterButtons = mutableListOf<TextView>()
    private val typedBuffer = StringBuilder()

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        chatStore = LocalChatStore(this)
        apiClient = AiReplyApiClient(prefs)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg_dark))
            setPadding(dp(6), dp(6), dp(6), dp(10))
        }

        root.addView(buildTopAiBar())
        root.addView(buildKeyRow(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")))
        root.addView(buildKeyRow(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")))
        root.addView(buildThirdRow())
        root.addView(buildBottomRow())

        refreshSuggestionBar()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        typedBuffer.clear()
        refreshSuggestionBar()
    }

    private fun buildTopAiBar(): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }

        statusBadge = TextView(this).apply {
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        autoReplyBadge = TextView(this).apply {
            textSize = 11f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setBackgroundResource(R.drawable.bg_chip)
            setTextColor(getColor(R.color.text_primary))
            setOnClickListener {
                prefs.autoReplyEnabled = !prefs.autoReplyEnabled
                updateBadges()
            }
        }

        val refreshBtn = TextView(this).apply {
            text = "⚡ Suggest"
            textSize = 11f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setBackgroundResource(R.drawable.bg_chip)
            setTextColor(getColor(R.color.text_primary))
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            layoutParams = lp
            setOnClickListener { fetchAndRenderSuggestions() }
        }

        header.addView(statusBadge)
        header.addView(autoReplyBadge)
        header.addView(refreshBtn)

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        suggestionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scroll.addView(suggestionRow)

        container.addView(header)
        container.addView(scroll)
        return container
    }

    private fun updateBadges() {
        val count = chatStore.getPairCount()
        val day = chatStore.getLearningDay()
        statusBadge.text = if (chatStore.isTrainingReady()) {
            "✨ AI Ready ($count pairs learned)"
        } else {
            "🧠 Learning Day $day/3 • $count/50 replies"
        }

        autoReplyBadge.text = if (prefs.autoReplyEnabled) "Auto: ON" else "Auto: OFF"
        autoReplyBadge.setTextColor(
            if (prefs.autoReplyEnabled) getColor(R.color.accent_emerald)
            else getColor(R.color.text_secondary)
        )
    }

    private fun refreshSuggestionBar() {
        if (!::suggestionRow.isInitialized) return
        updateBadges()

        val lastMsg = prefs.lastIncomingMessage
        if (lastMsg.isBlank()) {
            renderStaticChips(
                listOf("📩 Enable Instagram Notifications →" to {
                    val intent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                })
            )
            return
        }

        fetchAndRenderSuggestions()
    }

    private fun fetchAndRenderSuggestions() {
        val lastMsg = prefs.lastIncomingMessage
        if (lastMsg.isBlank()) return

        renderStaticChips(listOf("Thinking..." to {}))
        scope.launch {
            val examples = chatStore.getRecentPairs(limit = 6)
            val result = apiClient.fetchSuggestions(lastMsg, examples)
            if (result == null || result.suggestions.isEmpty()) {
                renderStaticChips(listOf("Tap ⚡ Suggest to retry" to { fetchAndRenderSuggestions() }))
                return@launch
            }
            renderStaticChips(
                result.suggestions.map { reply ->
                    reply to {
                        currentInputConnection?.commitText(reply, 1)
                        typedBuffer.append(reply)
                    }
                }
            )
        }
    }

    private fun renderStaticChips(chips: List<Pair<String, () -> Unit>>) {
        suggestionRow.removeAllViews()
        chips.forEach { (label, onClick) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_chip)
                setPadding(dp(12), dp(7), dp(12), dp(7))
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                layoutParams = lp
                setOnClickListener { onClick() }
            }
            suggestionRow.addView(chip)
        }
    }

    private fun buildKeyRow(keys: List<String>): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(4) }
        }
        keys.forEach { key ->
            val btn = createKeyButton(key) {
                val out = if (isShiftOn) key.uppercase() else key
                currentInputConnection?.commitText(out, 1)
                typedBuffer.append(out)
                if (isShiftOn) toggleShift(false)
            }
            letterButtons.add(btn)
            row.addView(btn)
        }
        return row
    }

    private fun buildThirdRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(4) }
        }

        row.addView(createSpecialKey("⇧", 1.3f) { toggleShift(!isShiftOn) })
        listOf("z", "x", "c", "v", "b", "n", "m").forEach { key ->
            val btn = createKeyButton(key) {
                val out = if (isShiftOn) key.uppercase() else key
                currentInputConnection?.commitText(out, 1)
                typedBuffer.append(out)
                if (isShiftOn) toggleShift(false)
            }
            letterButtons.add(btn)
            row.addView(btn)
        }
        row.addView(createSpecialKey("⌫", 1.3f) {
            currentInputConnection?.deleteSurroundingText(1, 0)
            if (typedBuffer.isNotEmpty()) typedBuffer.deleteCharAt(typedBuffer.length - 1)
        })
        return row
    }

    private fun buildBottomRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(4) }
        }

        row.addView(createSpecialKey("⚙", 1.2f) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        row.addView(createSpecialKey("Space", 4.5f) {
            currentInputConnection?.commitText(" ", 1)
            typedBuffer.append(" ")
        })
        row.addView(createSpecialKey("Send ↵", 1.8f, highlight = true) {
            val sentText = typedBuffer.toString().trim()
            recordLearningPairIfValid(sentText)
            typedBuffer.clear()
            currentInputConnection?.performEditorAction(EditorInfo.IME_ACTION_SEND)
        })
        return row
    }

    private fun recordLearningPairIfValid(sentText: String) {
        if (!prefs.learningModeEnabled || sentText.isBlank()) return
        val incoming = prefs.lastIncomingMessage
        val ageMs = System.currentTimeMillis() - prefs.lastIncomingTimestamp
        if (incoming.isNotBlank() && ageMs in 0..600_000L) {
            chatStore.savePair(
                rawSender = prefs.lastIncomingSender,
                incomingText = incoming,
                userReply = sentText,
                appPackage = "com.instagram.android"
            )
            updateBadges()
        }
    }

    private fun toggleShift(enable: Boolean) {
        isShiftOn = enable
        letterButtons.forEach { btn ->
            val txt = btn.text.toString()
            btn.text = if (isShiftOn) txt.uppercase() else txt.lowercase()
        }
    }

    private fun createKeyButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setBackgroundResource(R.drawable.bg_key)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createSpecialKey(
        label: String,
        weight: Float,
        highlight: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(if (highlight) R.drawable.bg_accent_button else R.drawable.bg_key)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}

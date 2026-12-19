package com.samyukt.ghostly.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.samyukt.ghostly.MainActivity
import com.samyukt.ghostly.R
import com.samyukt.ghostly.ai.SmartReplyEngine
import com.samyukt.ghostly.data.ConversationSummary
import com.samyukt.ghostly.data.GhostPreferences
import com.samyukt.ghostly.data.GhostRepository
import com.samyukt.ghostly.data.GhostSettings
import com.samyukt.ghostly.data.ReplyStore
import com.samyukt.ghostly.data.SupportedApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: GhostPreferences
    private lateinit var repo: GhostRepository

    private var bubbleView: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var radialOverlay: RadialArcOverlay? = null
    private var miniWindowView: View? = null

    private var currentSettings = GhostSettings()
    private var currentUnseenByPkg: Map<String, Int> = emptyMap()

    private var isRadialOpen = false
    private var isLongPressTriggered = false
    private var isDragging = false
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    private var longPressRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = GhostPreferences.get(this)
        repo = GhostRepository.get(this)

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildForegroundNotification())

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        setupBubble()

        scope.launch {
            combine(prefs.settings, repo.unseenCountByPackage) { settings, counts ->
                settings to counts
            }.collect { (settings, counts) ->
                currentSettings = settings
                currentUnseenByPkg = counts
                applyBubbleVisuals()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.update { it.copy(bubbleEnabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelLongPress()
        removeMiniWindow()
        removeRadialOverlay()
        bubbleView?.let {
            runCatching { windowManager.removeView(it) }
        }
        bubbleView = null
        scope.cancel()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupBubble() {
        val dm = resources.displayMetrics
        val sizePx = dp(currentSettings.bubbleSizeDp)
        val view = BubbleView(this)

        val params = WindowManager.LayoutParams(
            sizePx + dp(24), // extra padding for orbiting badges
            sizePx + dp(24),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - (sizePx + dp(20))
            y = dm.heightPixels / 3
        }

        view.setOnTouchListener { _, event ->
            handleBubbleTouch(event)
        }

        bubbleView = view
        bubbleParams = params
        windowManager.addView(view, params)
    }

    private fun handleBubbleTouch(event: MotionEvent): Boolean {
        val params = bubbleParams ?: return false
        val bubble = bubbleView ?: return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialX = params.x
                initialY = params.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                isDragging = false
                isLongPressTriggered = false
                bubble.alpha = 1f

                longPressRunnable = Runnable {
                    if (!isDragging) {
                        isLongPressTriggered = true
                        vibrateTick()
                        openRadialOverlay(event.rawX, event.rawY)
                    }
                }.also { handler.postDelayed(it, 175L) }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isLongPressTriggered && isRadialOpen) {
                    radialOverlay?.updateFinger(event.rawX, event.rawY)
                    return true
                }

                val dx = event.rawX - initialTouchX
                val dy = event.rawY - initialTouchY
                if (hypot(dx, dy) > dp(10)) {
                    isDragging = true
                    cancelLongPress()
                    params.x = (initialX + dx).toInt()
                    params.y = (initialY + dy).toInt()
                        .coerceIn(dp(24), resources.displayMetrics.heightPixels - dp(120))
                    runCatching { windowManager.updateViewLayout(bubble, params) }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelLongPress()
                if (isLongPressTriggered && isRadialOpen) {
                    val pickedPkg = radialOverlay?.selectedPackage
                    removeRadialOverlay()
                    isLongPressTriggered = false
                    if (pickedPkg != null) {
                        vibrateTick()
                        openMiniWindowForPackage(pickedPkg)
                    }
                    bubble.alpha = currentSettings.idleOpacity
                    return true
                }

                if (!isDragging) {
                    // Quick tap: open latest unseen conversation or main app
                    val latest = repo.conversations.value.firstOrNull {
                        currentSettings.enabledPackages.contains(it.packageName) &&
                            SupportedApps.isInstalled(this, it.packageName)
                    }
                    if (latest != null) {
                        openMiniWindow(latest)
                    } else {
                        val launch = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(launch)
                    }
                } else if (currentSettings.snapToEdge) {
                    snapBubbleToEdge()
                }
                bubble.alpha = currentSettings.idleOpacity
                return true
            }
        }
        return false
    }

    private fun cancelLongPress() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
    }

    private fun snapBubbleToEdge() {
        val params = bubbleParams ?: return
        val bubble = bubbleView ?: return
        val screenW = resources.displayMetrics.widthPixels
        val targetX = if (params.x + bubble.width / 2 < screenW / 2) {
            -dp(6)
        } else {
            screenW - bubble.width + dp(6)
        }

        val startX = params.x
        ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(bubble, params) }
            }
            start()
        }
    }

    private fun applyBubbleVisuals() {
        val bubble = bubbleView ?: return
        val params = bubbleParams ?: return
        val newSizePx = dp(currentSettings.bubbleSizeDp) + dp(24)
        if (params.width != newSizePx) {
            params.width = newSizePx
            params.height = newSizePx
            runCatching { windowManager.updateViewLayout(bubble, params) }
        }
        bubble.alpha = currentSettings.idleOpacity

        val activeOrbit = currentSettings.enabledPackages
            .filter { SupportedApps.isInstalled(this, it) }
            .mapNotNull { pkg ->
                val count = currentUnseenByPkg[pkg] ?: 0
                if (count > 0) pkg to count else null
            }
            .sortedByDescending { it.second }
            .take(5)

        bubble.updateState(activeOrbit)
    }

    private fun openRadialOverlay(anchorX: Float, anchorY: Float) {
        removeMiniWindow()
        removeRadialOverlay()

        val items = buildRadialItems()
        if (items.isEmpty()) {
            isLongPressTriggered = false
            Toast.makeText(this, "No installed apps enabled in Ghostly", Toast.LENGTH_SHORT).show()
            return
        }
        val overlay = RadialArcOverlay(
            context = this,
            anchorX = anchorX,
            anchorY = anchorY,
            items = items,
            onHoveredChanged = { vibrateTick() }
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        radialOverlay = overlay
        isRadialOpen = true
        windowManager.addView(overlay, params)
    }

    private fun buildRadialItems(): List<RadialItem> {
        val enabledAndInstalled = SupportedApps.ALL.filter {
            currentSettings.enabledPackages.contains(it.packageName) &&
                SupportedApps.isInstalled(this, it.packageName)
        }
        val sorted = enabledAndInstalled.sortedByDescending { currentUnseenByPkg[it.packageName] ?: 0 }.take(8)
        val iconPx = dp(60)
        return sorted.map { app ->
            RadialItem(
                packageName = app.packageName,
                label = app.shortName,
                monogram = app.monogram,
                color = app.brandColorHex.toInt(),
                unseenCount = currentUnseenByPkg[app.packageName] ?: 0,
                iconBitmap = SupportedApps.loadAppIconBitmap(this, app.packageName, iconPx)
            )
        }
    }

    private fun removeRadialOverlay() {
        radialOverlay?.let {
            runCatching { windowManager.removeView(it) }
        }
        radialOverlay = null
        isRadialOpen = false
    }

    private fun openMiniWindowForPackage(pkg: String) {
        val conv = repo.getLatestConversationForPackage(pkg)
        if (conv != null) {
            openMiniWindow(conv)
        } else {
            val appName = SupportedApps.displayNameFor(pkg)
            Toast.makeText(this, "No unseen $appName messages yet", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openMiniWindow(summary: ConversationSummary) {
        removeMiniWindow()
        val dm = resources.displayMetrics
        val cardWidth = (dm.widthPixels - dp(32)).coerceAtMost(dp(360))
        val appColor = SupportedApps.colorFor(summary.packageName)
        val appName = SupportedApps.displayNameFor(summary.packageName)
        val recentMsgs = repo.getRecentMessagesForConversation(summary.conversationKey, 4)

        val root = FrameLayout(this).apply {
            setBackgroundColor(0x55000000)
            setOnClickListener { removeMiniWindow() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#161A23"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#2A3142"))
            }
            elevation = dp(16).toFloat()
            isClickable = true
            isFocusable = true
        }

        // Top Header Bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(this).apply {
            text = SupportedApps.byPackage(summary.packageName)?.monogram ?: "G"
            setTextColor(if (appColor == 0xFFFFFC00.toInt()) Color.BLACK else Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(appColor)
            }
        }
        header.addView(badge, LinearLayout.LayoutParams(dp(34), dp(34)))

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        val senderTv = TextView(this).apply {
            text = summary.sender
            setTextColor(Color.parseColor("#F3F4F6"))
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val canDirectReply = ReplyStore.hasReply(summary.conversationKey)
        val canOpenReply = ReplyStore.hasFallbackReplyAction(summary.conversationKey) ||
            ReplyStore.hasContentIntent(summary.conversationKey)
        val subTv = TextView(this).apply {
            text = when {
                canDirectReply -> "$appName · Direct reply ready"
                canOpenReply -> "$appName · Copies & opens reply"
                !SupportedApps.isInstalled(this@FloatingBubbleService, summary.packageName) -> "$appName · Not installed"
                else -> "$appName · Copies reply"
            }
            setTextColor(Color.parseColor("#34D399"))
            textSize = 11.5f
        }
        titleCol.addView(senderTv)
        titleCol.addView(subTv)
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1F2533"))
            }
            setOnClickListener { removeMiniWindow() }
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(32), dp(32)))
        card.addView(header)

        // Messages Scroll Area
        val msgScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val msgCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(10))
        }
        if (recentMsgs.isEmpty()) {
            msgCol.addView(buildMessageBubble(summary.lastMessage))
        } else {
            recentMsgs.forEach { msg -> msgCol.addView(buildMessageBubble(msg.text)) }
        }
        msgScroll.addView(msgCol)
        card.addView(
            msgScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                height = dp(120)
            }
        )

        // Tone Pills Row (Short | Funny | Professional | Decline)
        val pillsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val pillsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(10))
        }
        pillsScroll.addView(pillsRow)
        card.addView(pillsScroll)

        // Reply Input Row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1F2533"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), Color.parseColor("#2A3142"))
            }
        }

        val input = EditText(this).apply {
            hint = "Write a reply..."
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.parseColor("#F3F4F6"))
            textSize = 14f
            background = null
            maxLines = 2
            setPadding(dp(4), dp(6), dp(8), dp(6))
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val sendBtn = TextView(this).apply {
            text = if (canDirectReply) "➤" else "↗"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#8B5CF6"))
            }
            setOnClickListener {
                val replyText = input.text?.toString()?.trim().orEmpty()
                if (replyText.isBlank()) {
                    Toast.makeText(this@FloatingBubbleService, "Tap a tone pill or type a reply", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val outcome = ReplyStore.sendReplyOrOpen(
                    this@FloatingBubbleService,
                    summary.conversationKey,
                    summary.packageName,
                    replyText
                )
                repo.markConversationSeen(summary.conversationKey)
                vibrateTick()
                Toast.makeText(
                    this@FloatingBubbleService,
                    ReplyStore.toastMessageFor(outcome, appName),
                    Toast.LENGTH_SHORT
                ).show()
                removeMiniWindow()
            }
        }
        inputRow.addView(sendBtn, LinearLayout.LayoutParams(dp(38), dp(38)))
        card.addView(inputRow)

        val cardLp = FrameLayout.LayoutParams(
            cardWidth,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        root.addView(card, cardLp)

        // Populate instant offline tones first, then upgrade silently if API key exists
        val instant = SmartReplyEngine.offlineFallback(summary.lastMessage)
        populateTonePills(pillsRow, instant, input)

        scope.launch {
            if (currentSettings.apiKey.isNotBlank()) {
                val aiReplies = SmartReplyEngine.generate(
                    summary.conversationKey,
                    summary.lastMessage,
                    currentSettings.apiKey
                )
                populateTonePills(pillsRow, aiReplies, input)
            }
        }

        val winParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        miniWindowView = root
        windowManager.addView(root, winParams)
    }

    private fun buildMessageBubble(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#F3F4F6"))
        textSize = 13.5f
        setLineSpacing(dp(2).toFloat(), 1f)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1F2533"))
            cornerRadius = dp(16).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(6)
        }
    }

    private fun populateTonePills(
        row: LinearLayout,
        suggestions: com.samyukt.ghostly.ai.ReplySuggestions,
        input: EditText
    ) {
        row.removeAllViews()
        val tones = listOf(
            Triple("Short", suggestions.short, "#38BDF8"),
            Triple("Funny", suggestions.funny, "#FBBF24"),
            Triple("Professional", suggestions.professional, "#8B5CF6"),
            Triple("Decline", suggestions.decline, "#FB7185"),
        )
        tones.forEach { (label, replyText, accentHex) ->
            val accent = Color.parseColor(accentHex)
            val tint = Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent))
            val pill = TextView(this).apply {
                text = label
                setTextColor(accent)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    setColor(tint)
                    cornerRadius = dp(999).toFloat()
                    setStroke(dp(1), accent)
                }
                setOnClickListener {
                    input.setText(replyText)
                    input.setSelection(replyText.length)
                    vibrateTick()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(8)
            }
            row.addView(pill, lp)
        }
    }

    private fun removeMiniWindow() {
        miniWindowView?.let { view ->
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
            runCatching { windowManager.removeView(view) }
        }
        miniWindowView = null
    }

    private fun vibrateTick() {
        if (!currentSettings.hapticsEnabled) return
        val effect = VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(effect)
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.fgs_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingBubbleService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ghost)
            .setContentTitle(getString(R.string.fgs_title))
            .setContentText(getString(R.string.fgs_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Stop Bubble", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    companion object {
        private const val CHANNEL_ID = "ghostly_bubble_channel"
        private const val NOTIFICATION_ID = 4041
        private const val ACTION_STOP = "com.samyukt.ghostly.STOP_BUBBLE"

        fun start(context: Context) {
            val intent = Intent(context, FloatingBubbleService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}

/**
 * Circular 24/7 Ghost Bubble with orbiting app-icon unread badges.
 */
private class BubbleView(context: Context) : FrameLayout(context) {
    private val ghostIcon = ImageView(context).apply {
        setImageResource(R.drawable.ic_ghost)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
    }

    private var orbitApps: List<Pair<String, Int>> = emptyList()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2).toFloat()
        color = Color.parseColor("#C4B5FD")
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#161A23")
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(65, 139, 92, 246)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FB7185")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(9).toFloat()
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    init {
        setWillNotDraw(false)
        addView(ghostIcon, LayoutParams(dp(44), dp(44), Gravity.CENTER))
    }

    fun updateState(activeApps: List<Pair<String, Int>>) {
        orbitApps = activeApps
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val coreRadius = (width.coerceAtMost(height) - dp(24)) / 2f

        // Soft violet aura
        canvas.drawCircle(cx, cy, coreRadius + dp(4), glowPaint)
        // Main obsidian-slate circle
        canvas.drawCircle(cx, cy, coreRadius, bgPaint)
        canvas.drawCircle(cx, cy, coreRadius, borderPaint)

        // Orbiting colored app dots around the bubble rim
        val count = orbitApps.size
        if (count > 0) {
            val orbitRadius = coreRadius + dp(3)
            val startAngle = -110.0
            val step = if (count == 1) 0.0 else 44.0
            orbitApps.forEachIndexed { idx, (pkg, _) ->
                val angleRad = Math.toRadians(startAngle + idx * step)
                val dx = cx + (orbitRadius * cos(angleRad)).toFloat()
                val dy = cy + (orbitRadius * sin(angleRad)).toFloat()
                dotPaint.color = SupportedApps.colorFor(pkg)
                canvas.drawCircle(dx, dy, dp(6).toFloat(), dotPaint)
                canvas.drawCircle(dx, dy, dp(6).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = dp(1.5f).toFloat()
                    color = Color.parseColor("#0D0F14")
                })
            }

            // Total unread badge
            val totalUnread = orbitApps.sumOf { it.second }.coerceAtMost(99)
            val bx = cx + coreRadius * 0.72f
            val by = cy - coreRadius * 0.72f
            canvas.drawCircle(bx, by, dp(9).toFloat(), badgePaint)
            canvas.drawText(
                totalUnread.toString(),
                bx,
                by + dp(3).toFloat(),
                textPaint
            )
        }
        super.onDraw(canvas)
    }

    private fun dp(v: Number): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        resources.displayMetrics
    ).toInt()
}

private data class RadialItem(
    val packageName: String,
    val label: String,
    val monogram: String,
    val color: Int,
    val unseenCount: Int,
    val iconBitmap: Bitmap? = null
)

/**
 * Full-screen transparent overlay showing the hold-and-swipe radial arc of app icons.
 */
private class RadialArcOverlay(
    context: Context,
    private val anchorX: Float,
    private val anchorY: Float,
    private val items: List<RadialItem>,
    private val onHoveredChanged: () -> Unit
) : View(context) {

    var selectedPackage: String? = null
        private set

    private var lastHovered: String? = null
    private var fingerX = anchorX
    private var fingerY = anchorY
    private var revealProgress = 0f

    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 13, 15, 20)
    }
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f).toFloat()
        color = Color.argb(90, 196, 181, 253)
    }
    private val subtleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f).toFloat()
        color = Color.argb(120, 255, 255, 255)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f).toFloat()
        color = Color.WHITE
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FB7185")
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(13).toFloat()
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(16).toFloat()
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val tooltipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#161A23")
    }
    private val tooltipBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1).toFloat()
        color = Color.parseColor("#8B5CF6")
    }
    private val clipPath = Path()
    private val dstRect = Rect()

    init {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 190L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                revealProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun updateFinger(x: Float, y: Float) {
        fingerX = x
        fingerY = y
        val hovered = findClosestItem(x, y)
        if (hovered != lastHovered) {
            lastHovered = hovered
            selectedPackage = hovered
            if (hovered != null) onHoveredChanged()
        }
        invalidate()
    }

    private fun circleRadiusPx(): Float = when {
        items.size <= 3 -> dp(92).toFloat()
        items.size <= 5 -> dp(104).toFloat()
        else -> dp(116).toFloat()
    }

    private fun circleCenter(): Pair<Float, Float> {
        val screenW = (if (width > 0) width else resources.displayMetrics.widthPixels).toFloat()
        val screenH = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        val margin = circleRadiusPx() + dp(46).toFloat()
        val cx = anchorX.coerceIn(margin, (screenW - margin).coerceAtLeast(margin))
        val cy = anchorY.coerceIn(margin + dp(16), (screenH - margin).coerceAtLeast(margin + dp(16)))
        return cx to cy
    }

    private fun computeItemCenter(index: Int): Pair<Float, Float> {
        val (cx, cy) = circleCenter()
        val radius = circleRadiusPx() * revealProgress
        val count = items.size
        if (count == 1) {
            return cx to (cy - radius)
        }
        val startDeg = -90.0
        val step = 360.0 / count
        val angleRad = Math.toRadians(startDeg + index * step)
        return (cx + radius * cos(angleRad).toFloat()) to
            (cy + radius * sin(angleRad).toFloat())
    }

    private fun findClosestItem(fx: Float, fy: Float): String? {
        var bestPkg: String? = null
        var bestDist = dp(42).toFloat()
        items.forEachIndexed { idx, item ->
            val (ix, iy) = computeItemCenter(idx)
            val d = hypot(fx - ix, fy - iy)
            if (d < bestDist) {
                bestDist = d
                bestPkg = item.packageName
            }
        }
        return bestPkg
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)

        val (cx, cy) = circleCenter()
        val trackRadius = circleRadiusPx() * revealProgress

        // Subtle circle track so the ring alignment is unmistakable
        if (items.size > 1 && revealProgress > 0.05f) {
            canvas.drawCircle(cx, cy, trackRadius, trackPaint)
        }

        // Center anchor hint ring
        circlePaint.color = Color.argb(95, 139, 92, 246)
        canvas.drawCircle(cx, cy, dp(22).toFloat(), circlePaint)
        canvas.drawCircle(cx, cy, dp(22).toFloat(), subtleBorderPaint)

        items.forEachIndexed { idx, item ->
            val (ix, iy) = computeItemCenter(idx)
            val isSelected = item.packageName == selectedPackage
            val baseR = if (isSelected) dp(30).toFloat() else dp(24).toFloat()

            // Dark backing disc
            circlePaint.color = Color.parseColor("#161A23")
            canvas.drawCircle(ix, iy, baseR, circlePaint)

            val bmp = item.iconBitmap
            if (bmp != null && !bmp.isRecycled) {
                clipPath.reset()
                clipPath.addCircle(ix, iy, baseR, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clipPath)
                dstRect.set(
                    (ix - baseR).toInt(),
                    (iy - baseR).toInt(),
                    (ix + baseR).toInt(),
                    (iy + baseR).toInt()
                )
                canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
                canvas.restore()
            } else {
                circlePaint.color = item.color
                canvas.drawCircle(ix, iy, baseR, circlePaint)
                monoPaint.color = if (item.color == 0xFFFFFC00.toInt()) Color.BLACK else Color.WHITE
                canvas.drawText(item.monogram, ix, iy + dp(6).toFloat(), monoPaint)
            }

            if (isSelected) {
                canvas.drawCircle(ix, iy, baseR + dp(2.5f), ringPaint)
            } else {
                canvas.drawCircle(ix, iy, baseR, subtleBorderPaint)
            }

            if (item.unseenCount > 0) {
                val bx = ix + baseR * 0.72f
                val by = iy - baseR * 0.72f
                canvas.drawCircle(bx, by, dp(9).toFloat(), badgePaint)
                labelPaint.textSize = dp(9).toFloat()
                canvas.drawText(item.unseenCount.coerceAtMost(99).toString(), bx, by + dp(3).toFloat(), labelPaint)
            }

            if (isSelected) {
                val tip = if (item.unseenCount > 0) "${item.label} · ${item.unseenCount}" else item.label
                labelPaint.textSize = dp(12).toFloat()
                val tw = labelPaint.measureText(tip) + dp(20)
                val rect = RectF(ix - tw / 2f, iy - baseR - dp(36), ix + tw / 2f, iy - baseR - dp(10))
                canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), tooltipBg)
                canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), tooltipBorder)
                canvas.drawText(tip, ix, rect.centerY() + dp(4).toFloat(), labelPaint)
            }
        }
    }

    private fun dp(v: Number): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        resources.displayMetrics
    ).toInt()
}

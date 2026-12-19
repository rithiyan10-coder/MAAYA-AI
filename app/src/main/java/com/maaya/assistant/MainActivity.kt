package com.maaya.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var speech: TextToSpeech
    private lateinit var screen: MaayaOrbView
    private var speechReady = false
    private val executor = Executors.newSingleThreadExecutor()
    private val history = JSONArray()
    private val prefs by lazy { getSharedPreferences("maaya_local_memory", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(222, 166, 190)
        window.navigationBarColor = Color.rgb(247, 216, 229)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        restoreHistory()
        speech = TextToSpeech(this, this)
        screen = MaayaOrbView(this) { startListening() }
        setContentView(FrameLayout(this).apply {
            addView(screen, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        })
    }

    private fun restoreHistory() {
        try {
            val restored = JSONArray(prefs.getString("conversation", "[]") ?: "[]")
            val start = (restored.length() - 12).coerceAtLeast(0)
            for (i in start until restored.length()) history.put(restored.getJSONObject(i))
        } catch (_: Exception) {
            prefs.edit().remove("conversation").apply()
        }
    }

    private fun saveHistory() {
        prefs.edit().putString("conversation", history.toString()).apply()
    }

    private fun addTurn(role: String, text: String) {
        history.put(JSONObject().put("role", role).put("text", text))
        while (history.length() > 12) history.remove(0)
        saveHistory()
    }

    private fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty()) {
            screen.setState("Tap the mic to talk")
            return
        }
        addTurn("user", prompt)
        screen.setState("Thinking...")
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val payload = JSONObject()
                    .put("message", prompt)
                    .put("history", history)
                connection = (URL(BuildConfig.MAAYA_API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream.bufferedReader().use { it.readText() }
                if (code !in 200..299) throw Exception("HTTP $code")
                val reply = JSONObject(raw).optString("reply")
                if (reply.isBlank()) throw Exception("Empty AI response")
                addTurn("model", reply)
                runOnUiThread { speak(reply) }
            } catch (_: Exception) {
                val fallback = "AI connection issue. Internet or backend setup check pannu."
                runOnUiThread {
                    screen.setState("Connection issue")
                    Toast.makeText(this, fallback, Toast.LENGTH_LONG).show()
                    speak(fallback)
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 20)
            return
        }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            screen.setState("Speech recognition unavailable")
            Toast.makeText(this, "Speech recognition unavailable on this device.", Toast.LENGTH_LONG).show()
            return
        }
        screen.setState("Listening...")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to MAAYA")
        }
        try {
            startActivityForResult(intent, 21)
        } catch (_: Exception) {
            screen.setState("Tap the mic to talk")
            Toast.makeText(this, "Could not start speech recognition.", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Legacy activity result API for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 21) {
            if (resultCode == RESULT_OK) {
                val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) send(spoken) else screen.setState("Tap the mic to talk")
            } else {
                screen.setState("Tap the mic to talk")
            }
        }
    }

    private fun speak(text: String) {
        if (speechReady) {
            screen.setState("Speaking...")
            speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "maaya-reply")
        } else {
            screen.setState("Tap the mic to talk")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = speech.setLanguage(Locale("ta", "IN"))
            speechReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            if (!speechReady) {
                speech.setLanguage(Locale.US)
                speechReady = true
            }
            speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread { screen.setState("Speaking...") }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread { screen.setState("Tap the mic to talk") }
                }
                override fun onError(utteranceId: String?) {
                    runOnUiThread { screen.setState("Tap the mic to talk") }
                }
            })
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        if (::speech.isInitialized) {
            speech.stop()
            speech.shutdown()
        }
        super.onDestroy()
    }

    private class MaayaOrbView(
        context: android.content.Context,
        private val onMicTap: () -> Unit
    ) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var state = "Tap the mic to talk"
        private var phase = 0f
        private val pink = Color.rgb(255, 105, 174)
        private val deepPink = Color.rgb(207, 76, 145)
        private val ink = Color.rgb(94, 43, 76)

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            isClickable = true
        }

        fun setState(value: String) {
            state = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h * 0.445f
            val orbR = (w * 0.245f).coerceAtMost(h * 0.145f)

            p.shader = LinearGradient(0f, 0f, w, h,
                intArrayOf(Color.rgb(247, 216, 229), Color.rgb(226, 166, 192), Color.rgb(250, 224, 235)),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, p)
            p.shader = null

            // Soft luminous backdrop, with no cards or extra navigation.
            p.shader = RadialGradient(cx, cy, w * 0.72f,
                intArrayOf(0x66FFFFFF, 0x22F76DB6, 0x00F76DB6.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, p)
            p.shader = null

            drawCentered(canvas, "MAAYA", cx, h * 0.105f, w * 0.092f, Color.WHITE, true)
            drawCentered(canvas, "MARK.2", cx, h * 0.145f, w * 0.035f, Color.WHITE, false)
            drawCentered(canvas, "YOUR PERSONAL AI ASSISTANT", cx, h * 0.18f, w * 0.022f, 0xFFFCEEF4.toInt(), false)

            // Floating orbit lines around the single MAAYA orb.
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.8f
            p.color = 0x99FFFFFF.toInt()
            p.setShadowLayer(16f, 0f, 0f, pink)
            canvas.save()
            canvas.rotate(-17f + phase * 0.25f, cx, cy)
            canvas.drawOval(cx - orbR * 1.85f, cy - orbR * 0.47f, cx + orbR * 1.85f, cy + orbR * 0.47f, p)
            canvas.restore()
            p.clearShadowLayer()
            p.strokeWidth = 1.2f
            p.color = 0x66FFFFFF
            canvas.drawCircle(cx, cy, orbR * 1.28f, p)
            canvas.drawCircle(cx, cy, orbR * 1.42f, p)

            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - orbR * 0.25f, cy - orbR * 0.3f, orbR * 1.55f,
                intArrayOf(0xFFFFF8FC.toInt(), 0xFFECA6CA.toInt(), 0xFFB94E91.toInt(), 0xFF6C285D.toInt()),
                null, Shader.TileMode.CLAMP)
            p.setShadowLayer(34f, 0f, 0f, pink)
            canvas.drawCircle(cx, cy, orbR, p)
            p.shader = null
            p.clearShadowLayer()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.color = Color.WHITE
            p.setShadowLayer(20f, 0f, 0f, pink)
            canvas.drawCircle(cx, cy, orbR, p)
            p.clearShadowLayer()
            p.style = Paint.Style.FILL

            drawCentered(canvas, "✦", cx, cy - orbR * 0.27f, orbR * 0.36f, Color.WHITE, false)
            drawCentered(canvas, "M", cx, cy + orbR * 0.34f, orbR * 1.02f, Color.WHITE, true)

            val statusY = h * 0.70f
            drawCentered(canvas, state, cx, statusY, w * 0.041f, Color.WHITE, false)
            drawWaveform(canvas, cx, h * 0.755f, w)

            val micY = h * 0.875f
            val micR = w * 0.105f
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx, micY, micR * 1.8f,
                intArrayOf(0xFFFFF9FC.toInt(), 0xFFE78BB9.toInt(), 0xFFCC5D9A.toInt()),
                null, Shader.TileMode.CLAMP)
            p.setShadowLayer(28f, 0f, 0f, pink)
            canvas.drawCircle(cx, micY, micR, p)
            p.shader = null
            p.clearShadowLayer()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f
            p.color = Color.WHITE
            canvas.drawCircle(cx, micY, micR, p)
            p.style = Paint.Style.FILL
            drawMic(canvas, cx, micY, micR * 0.58f)

            phase = (phase + 1.4f) % 360f
            postInvalidateDelayed(42)
        }

        private fun drawWaveform(canvas: Canvas, cx: Float, y: Float, w: Float) {
            val count = 37
            val maxHalf = w * 0.36f
            val step = maxHalf * 2f / count
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = 3.2f
            for (i in 0 until count) {
                val x = cx - maxHalf + i * step
                val envelope = 0.25f + 0.75f * (1f - kotlin.math.abs(i - count / 2f) / (count / 2f))
                val wave = kotlin.math.abs(kotlin.math.sin((i * 0.72f) + phase / 22f))
                val bar = (5f + wave * 28f) * envelope
                p.color = if (i % 3 == 0) Color.WHITE else 0xFFFF74B6.toInt()
                p.setShadowLayer(8f, 0f, 0f, pink)
                canvas.drawLine(x, y - bar, x, y + bar, p)
                p.clearShadowLayer()
            }
            p.style = Paint.Style.FILL
        }

        private fun drawMic(canvas: Canvas, cx: Float, cy: Float, size: Float) {
            p.color = Color.WHITE
            p.style = Paint.Style.FILL
            val body = RectF(cx - size * 0.23f, cy - size * 0.62f,
                cx + size * 0.23f, cy + size * 0.18f)
            canvas.drawRoundRect(body, size * 0.23f, size * 0.23f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.13f
            p.strokeCap = Paint.Cap.ROUND
            canvas.drawArc(cx - size * 0.52f, cy - size * 0.18f,
                cx + size * 0.52f, cy + size * 0.72f, 0f, 180f, false, p)
            canvas.drawLine(cx, cy + size * 0.68f, cx, cy + size * 0.96f, p)
            canvas.drawLine(cx - size * 0.3f, cy + size * 0.96f,
                cx + size * 0.3f, cy + size * 0.96f, p)
            p.style = Paint.Style.FILL
        }

        private fun drawCentered(canvas: Canvas, text: String, x: Float, y: Float,
                                 size: Float, color: Int, bold: Boolean) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = color
            p.textSize = size
            p.typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD)
                else Typeface.create("sans-serif-light", Typeface.NORMAL)
            p.textAlign = Paint.Align.CENTER
            p.clearShadowLayer()
            canvas.drawText(text, x, y, p)
        }

        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                val micY = height * 0.875f
                val radius = width * 0.15f
                if (kotlin.math.hypot(event.x - width / 2f, event.y - micY) <= radius) {
                    performClick()
                    onMicTap()
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}

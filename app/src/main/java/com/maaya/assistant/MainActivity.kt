package com.maaya.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var speech: TextToSpeech
    private lateinit var chat: TextView
    private lateinit var message: EditText
    private var speechReady = false
    private var conversationId: String? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val history = JSONArray()
    private val prefs by lazy { getSharedPreferences("maaya_local_memory", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(25, 16, 38)
        window.navigationBarColor = Color.rgb(25, 16, 38)
        restoreHistory()
        conversationId = prefs.getString("conversation_id", null)
        speech = TextToSpeech(this, this)
        render()
        handleWakeIntent(intent)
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

    private fun transcript(): String {
        val lines = mutableListOf<String>()
        for (i in 0 until history.length()) {
            val entry = history.optJSONObject(i) ?: continue
            val role = if (entry.optString("role") == "user") "You" else "MAAYA"
            lines.add(role + ": " + entry.optString("text"))
        }
        return lines.joinToString("\n\n").ifBlank { "Vanakkam! Naan MAAYA. Enna pesalaam? ✨" }
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(Color.rgb(25, 16, 38))
        }
        root.addView(TextView(this).apply {
            text = "MAAYA"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(225, 190, 255))
        })
        root.addView(TextView(this).apply {
            text = "Your intelligent personal companion"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        })
        chat = TextView(this).apply {
            text = transcript()
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(16, 20, 16, 20)
        }
        val scroll = ScrollView(this).apply {
            addView(chat)
            setBackgroundColor(Color.rgb(47, 33, 62))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = 24
            bottomMargin = 16
        })
        message = EditText(this).apply {
            hint = "MAAYA-kitta pesu..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
        }
        root.addView(message)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "Speak"
            setOnClickListener { startListening() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { send(message.text.toString()) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(buttons)
        root.addView(Button(this).apply {
            text = if (prefs.getBoolean("wake_word_enabled", false)) "Disable Hey MAAYA" else "Enable Hey MAAYA"
            setOnClickListener { toggleWakeWord() }
        })
        root.addView(Button(this).apply {
            text = "Reminders"
            setOnClickListener { showReminders() }
        })
        root.addView(Button(this).apply {
            text = "Log out"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Log out of MAAYA?")
                    .setMessage("Your encrypted sign-in session will be cleared from this phone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Log out") { _, _ ->
                        SessionStore.clear(this@MainActivity)
                        startActivity(Intent(this@MainActivity, AuthActivity::class.java))
                        finish()
                    }.show()
            }
        })
        root.addView(Button(this).apply {
            text = "Clear chat memory"
            setOnClickListener {
                while (history.length() > 0) history.remove(0)
                saveHistory()
                conversationId = null
                prefs.edit().remove("conversation_id").apply()
                chat.text = "Vanakkam! Naan MAAYA. Enna pesalaam? ✨"
            }
        })
        root.addView(TextView(this).apply {
            text = "Chat history is stored on this phone. Avoid entering passwords or sensitive personal details."
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 0)
        })
        setContentView(root)
    }

    private fun toggleWakeWord() {
        if (prefs.getBoolean("wake_word_enabled", false)) {
            prefs.edit().putBoolean("wake_word_enabled", false).apply()
            stopService(Intent(this, WakeWordService::class.java))
            Toast.makeText(this, "Hey MAAYA wake word disabled", Toast.LENGTH_SHORT).show()
            render()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 55)
            return
        }
        prefs.edit().putBoolean("wake_word_enabled", true).apply()
        startWakeWordService()
        Toast.makeText(this, "Hey MAAYA listening enabled", Toast.LENGTH_LONG).show()
        render()
    }

    private fun startWakeWordService() {
        val serviceIntent = Intent(this, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
    }

    private fun handleWakeIntent(source: Intent?) {
        if (source?.getBooleanExtra("WAKE_DETECTED", false) == true) {
            source.removeExtra("WAKE_DETECTED")
            window.decorView.post { startListening() }
        }
    }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WakeWordService.ACTION_WAKE_DETECTED) runOnUiThread { startListening() }
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(WakeWordService.ACTION_WAKE_DETECTED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(wakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(wakeReceiver, filter)
    }

    override fun onPause() {
        try { unregisterReceiver(wakeReceiver) } catch (_: Exception) {}
        super.onPause()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }
    private fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        message.setText("")
        val endpoint = BuildConfig.MAAYA_API_URL
        if (endpoint.startsWith("https://YOUR-WORKER")) {
            val answer = offlineReply(text)
            addTurn("user", text)
            addTurn("model", answer)
            chat.text = transcript() + "\n\n[Backend URL not configured]"
            speak(answer)
            return
        }

        chat.text = transcript() + "\n\nYou: $text\n\nMAAYA: Thinking..."
        executor.execute {
            try {
                val payload = JSONObject()
                    .put("message", text)
                    .put("history", history)
                    .put("conversationId", conversationId ?: "")
                val result = sendAuthenticatedChat(endpoint, payload)
                val reply = result.optString("reply")
                val newConversationId = result.optString("conversationId")
                if (newConversationId.isNotBlank()) {
                    conversationId = newConversationId
                    prefs.edit().putString("conversation_id", newConversationId).apply()
                }
                if (reply.isBlank()) throw Exception("Empty AI response")
                addTurn("user", text)
                addTurn("model", reply)
                runOnUiThread {
                    chat.text = transcript()
                    speak(reply)
                }
            } catch (error: Exception) {
                val answer = error.message ?: "AI connection issue. Internet or backend setup check pannu."
                runOnUiThread {
                    chat.text = transcript() + "\n\nYou: $text\n\nMAAYA: $answer"
                    speak(answer)
                }
            }
        }
    }

    private fun sendAuthenticatedChat(endpoint: String, payload: JSONObject): JSONObject {
        var access = SessionStore.accessToken(this)
            ?: throw Exception("Session missing. Please log in again.")
        var result = postChat(endpoint, payload, access)
        if (result.first == 401) {
            val refresh = SessionStore.refreshToken(this)
                ?: throw Exception("Session expired. Please log in again.")
            val connection = (URL(BuildConfig.SUPABASE_URL + "/auth/v1/token?grant_type=refresh_token").openConnection() as HttpURLConnection)
            val refreshed = try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                connection.outputStream.use {
                    it.write(JSONObject().put("refresh_token", refresh).toString().toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                if (code !in 200..299) throw Exception("Session expired. Please log in again.")
                JSONObject(raw)
            } finally { connection.disconnect() }
            access = refreshed.optString("access_token")
            val nextRefresh = refreshed.optString("refresh_token")
            if (access.isBlank() || nextRefresh.isBlank()) throw Exception("Session expired. Please log in again.")
            SessionStore.save(this, access, nextRefresh)
            result = postChat(endpoint, payload, access)
        }
        if (result.first !in 200..299) {
            val error = result.second.optString("error").ifBlank { "AI server error (${result.first})." }
            throw Exception(error)
        }
        return result.second
    }

    private fun postChat(endpoint: String, payload: JSONObject, accessToken: String): Pair<Int, JSONObject> {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            return Pair(code, JSONObject(raw))
        } finally { connection.disconnect() }
    }

    private fun showReminders() {
        val items = try { JSONArray(prefs.getString("reminders", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val labels = ArrayList<String>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            labels.add(item.optString("title") + " — " + SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(item.optLong("time"))))
        }
        val summary = if (labels.isEmpty()) "No reminders yet." else labels.joinToString("\n")
        android.app.AlertDialog.Builder(this)
            .setTitle("MAAYA Reminders")
            .setMessage(summary)
            .setPositiveButton("Add reminder") { _, _ -> createReminder() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun createReminder() {
        val input = EditText(this).apply { hint = "Reminder title" }
        android.app.AlertDialog.Builder(this)
            .setTitle("New reminder")
            .setView(input)
            .setPositiveButton("Choose date & time") { _, _ ->
                val title = input.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(this, "Reminder title required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val now = java.util.Calendar.getInstance()
                android.app.DatePickerDialog(this, { _, year, month, day ->
                    android.app.TimePickerDialog(this, { _, hour, minute ->
                        val calendar = java.util.Calendar.getInstance().apply {
                            set(year, month, day, hour, minute, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        if (calendar.timeInMillis <= System.currentTimeMillis()) {
                            Toast.makeText(this, "Choose a future time", Toast.LENGTH_SHORT).show()
                            return@TimePickerDialog
                        }
                        scheduleReminder(title, calendar.timeInMillis)
                    }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), false).show()
                }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun scheduleReminder(title: String, time: Long) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 31)
        }
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val intent = Intent(this, ReminderReceiver::class.java)
            .putExtra("title", title)
            .putExtra("reminderId", id)
        val pending = android.app.PendingIntent.getBroadcast(
            this, id, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
        alarm.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, time, pending)
        val items = try { JSONArray(prefs.getString("reminders", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        items.put(JSONObject().put("id", id).put("title", title).put("time", time))
        prefs.edit().putString("reminders", items.toString()).apply()
        Toast.makeText(this, "Reminder saved", Toast.LENGTH_LONG).show()
    }

    private fun speak(text: String) {
        if (speechReady) speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "maaya")
    }

    private fun offlineReply(raw: String): String {
        val q = raw.lowercase(Locale.ROOT)
        return when {
            listOf("hello", "hi", "vanakkam").any { q.contains(it) } -> "Vanakkam! Eppadi irukka? Innaiku enna plan?"
            q.contains("time") || q.contains("neram") -> "Ippo " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()) + "."
            q.contains("name") || q.contains("peru") -> "En peru MAAYA. Un personal AI assistant!"
            q.contains("help") || q.contains("udhavi") -> "Sollu, enna help venum? Text type pannalaam illa Speak button use pannalaam."
            else -> "Ippo offline mode-la irukken. Online AI connect panna backend URL configure pannanum."
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 20)
            return
        }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition unavailable on this device.", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to MAAYA")
        }
        try { startActivityForResult(intent, 21) }
        catch (_: Exception) { Toast.makeText(this, "Could not start speech recognition.", Toast.LENGTH_SHORT).show() }
    }

    @Deprecated("Legacy activity result API for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 21 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) send(spoken)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            speech.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onError(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (prefs.getBoolean("wake_word_enabled", false)) {
                        runOnUiThread { startWakeWordService() }
                    }
                }
            })
            val result = speech.setLanguage(Locale("ta", "IN"))
            speechReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            if (!speechReady) {
                speech.setLanguage(Locale.US)
                speechReady = true
            }
        }
    }

    @Deprecated("Legacy permission callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 55 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("wake_word_enabled", true).apply()
            startWakeWordService()
            Toast.makeText(this, "Hey MAAYA listening enabled", Toast.LENGTH_LONG).show()
            render()
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        if (::speech.isInitialized) { speech.stop(); speech.shutdown() }
        super.onDestroy()
    }
}
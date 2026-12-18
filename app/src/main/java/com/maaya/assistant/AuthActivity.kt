package com.maaya.assistant

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AuthActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var email: EditText
    private lateinit var password: EditText
    private lateinit var status: TextView
    private lateinit var login: Button
    private lateinit var signup: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SessionStore.hasRefreshToken(this)) {
            statusScreen("Checking your MAAYA account...")
            worker.execute {
                val ok = refreshSession()
                runOnUiThread { if (ok) openAssistant() else renderAuth() }
            }
        } else renderAuth()
    }

    private fun renderAuth() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 28)
            setBackgroundColor(Color.rgb(25, 16, 38))
        }
        root.addView(TextView(this).apply {
            text = "MAAYA"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(225, 190, 255))
        })
        root.addView(TextView(this).apply {
            text = "Sign in to keep your conversations and memories safe"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        })
        email = EditText(this).apply {
            hint = "Email address"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
        }
        password = EditText(this).apply {
            hint = "Password (at least 6 characters)"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
        }
        root.addView(email, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 28 })
        root.addView(password, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        status = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(255, 210, 140))
            setPadding(0, 14, 0, 8)
        }
        root.addView(status)
        login = Button(this).apply { text = "Log in"; setOnClickListener { authenticate(false) } }
        signup = Button(this).apply { text = "Create account"; setOnClickListener { authenticate(true) } }
        root.addView(login, LinearLayout.LayoutParams(-1, -2))
        root.addView(signup, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(this).apply {
            text = "By continuing, you agree to use MAAYA responsibly. Never share your password with anyone."
            textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.LTGRAY)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18 })
        setContentView(root)
    }

    private fun statusScreen(text: String) {
        val view = TextView(this).apply {
            this.text = text; textSize = 18f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(25, 16, 38))
        }
        setContentView(view)
    }

    private fun authenticate(createAccount: Boolean) {
        val e = email.text.toString().trim()
        val p = password.text.toString()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
            status.text = "Enter a valid email address."; return
        }
        if (p.length < 6) { status.text = "Password must contain at least 6 characters."; return }
        setBusy(true)
        worker.execute {
            try {
                val path = if (createAccount) "/auth/v1/signup" else "/auth/v1/token?grant_type=password"
                val result = request(path, JSONObject().put("email", e).put("password", p))
                val access = result.optString("access_token")
                val refresh = result.optString("refresh_token")
                if (access.isNotBlank() && refresh.isNotBlank()) {
                    SessionStore.save(this, access, refresh)
                    runOnUiThread { openAssistant() }
                } else if (createAccount) {
                    runOnUiThread {
                        setBusy(false)
                        status.text = "Account created. Check your email to confirm it, then log in."
                    }
                } else {
                    throw Exception("Login did not return a session. Check your email confirmation.")
                }
            } catch (ex: Exception) {
                runOnUiThread { setBusy(false); status.text = ex.message ?: "Authentication failed. Try again." }
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        login.isEnabled = !busy
        signup.isEnabled = !busy
        status.text = if (busy) "Please wait..." else ""
    }

    private fun request(path: String, body: JSONObject, bearer: String? = null): JSONObject {
        val conn = (URL(BuildConfig.SUPABASE_URL + path).openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            if (bearer != null) conn.setRequestProperty("Authorization", "Bearer $bearer")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            val json = JSONObject(raw)
            if (code !in 200..299) {
                val message = json.optString("msg").ifBlank {
                    json.optString("message").ifBlank {
                        json.optString("error_description").ifBlank { json.optString("error").ifBlank { "HTTP $code" } }
                    }
                }
                throw Exception(message)
            }
            return json
        } finally { conn.disconnect() }
    }

    private fun refreshSession(): Boolean {
        return try {
            val refresh = SessionStore.refreshToken(this) ?: return false
            val result = request("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh))
            val access = result.optString("access_token")
            val nextRefresh = result.optString("refresh_token")
            if (access.isBlank() || nextRefresh.isBlank()) return false
            SessionStore.save(this, access, nextRefresh)
            true
        } catch (_: Exception) {
            SessionStore.clear(this)
            false
        }
    }

    private fun openAssistant() {
        startActivity(android.content.Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}

internal object SessionStore {
    private const val PREFS = "maaya_auth_session"
    private const val KEY_ACCESS = "access"
    private const val KEY_REFRESH = "refresh"
    private const val KEY_ALIAS = "maaya_session_key"

    fun hasRefreshToken(activity: Activity) = refreshToken(activity) != null
    fun accessToken(activity: Activity): String? = read(activity, KEY_ACCESS)
    fun refreshToken(activity: Activity): String? = read(activity, KEY_REFRESH)

    fun save(activity: Activity, access: String, refresh: String) {
        val prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
        prefs.edit().putString(KEY_ACCESS, encrypt(access)).putString(KEY_REFRESH, encrypt(refresh)).apply()
    }

    fun clear(activity: Activity) {
        activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).edit().clear().apply()
    }

    private fun read(activity: Activity, key: String): String? {
        val stored = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).getString(key, null) ?: return null
        return try { decrypt(stored) } catch (_: Exception) { clear(activity); null }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(ByteBuffer.allocate(iv.size + encrypted.size).put(iv).put(encrypted).array(), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(bytes)
        val iv = ByteArray(12); buffer.get(iv)
        val encrypted = ByteArray(buffer.remaining()); buffer.get(encrypted)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }
}

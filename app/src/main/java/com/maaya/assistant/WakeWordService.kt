package com.maaya.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlin.concurrent.thread

class WakeWordService : Service() {
    companion object {
        const val ACTION_START = "com.maaya.assistant.WAKE_START"
        const val ACTION_WAKE_DETECTED = "com.maaya.assistant.WAKE_DETECTED"
        private const val CHANNEL_ID = "maaya_wake_word"
        private const val NOTIFICATION_ID = 7101
        private const val SAMPLE_RATE = 16000
        private const val MODEL_DIR = "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
    }

    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var spotter: KeywordSpotter? = null
    private var stream: com.k2fsa.sherpa.onnx.OnlineStream? = null
    private var worker: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START && !running) {
            val notification = listeningNotification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            startDetector()
        }
        return START_STICKY
    }

    private fun startDetector() {
        running = true
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MAAYA:WakeWord").apply {
                setReferenceCounted(false)
                acquire()
            }
            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "$MODEL_DIR/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                        decoder = "$MODEL_DIR/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                        joiner = "$MODEL_DIR/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                    ),
                    tokens = "$MODEL_DIR/tokens.txt",
                    modelType = "zipformer2",
                    numThreads = 2,
                    provider = "cpu"
                ),
                keywordsScore = 2.0f,
                keywordsThreshold = 0.25f
            )
            spotter = KeywordSpotter(assetManager = assets, config = config)
            stream = spotter!!.createStream("HEY MAAYA")

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("Unsupported microphone audio format")
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer * 2, SAMPLE_RATE / 2)
            )
            if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("Microphone could not be initialized")
            }
            recorder?.startRecording()
            worker = thread(name = "MAAYA-WakeWord") {
                val audio = ShortArray(1600)
                while (running) {
                    val count = recorder?.read(audio, 0, audio.size) ?: -1
                    if (count > 0) {
                        val samples = FloatArray(count) { audio[it] / 32768.0f }
                        val activeStream = stream ?: break
                        activeStream.acceptWaveform(samples, sampleRate = SAMPLE_RATE)
                        while (spotter?.isReady(activeStream) == true) {
                            spotter?.decode(activeStream)
                            val keyword = spotter?.getResult(activeStream)?.keyword.orEmpty()
                            if (keyword.isNotBlank()) {
                                onWakeDetected()
                                return@thread
                            }
                        }
                    } else if (count < 0) {
                        throw IllegalStateException("Microphone read failed ($count)")
                    }
                }
            }
        } catch (error: Exception) {
            running = false
            showError(error.message ?: "Wake-word model could not start")
            stopSelf()
        }
    }

    private fun onWakeDetected() {
        running = false
        // Release microphone before Android speech recognition takes over.
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        val openApp = Intent(this, MainActivity::class.java)
            .putExtra("WAKE_DETECTED", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            this, 7102, openApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("MAAYA heard you")
            .setContentText("Tap to start talking to MAAYA")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID + 1, notification)
        sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
        stopSelf()
    }

    private fun listeningNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 7103, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("MAAYA is listening")
            .setContentText("Say “Hey MAAYA” to activate")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun showError(message: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID + 2, Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("MAAYA wake word stopped")
            .setContentText(message.take(100))
            .setAutoCancel(true)
            .build())
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "MAAYA Wake Word", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Persistent notification for Hey MAAYA microphone listening"
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        running = false
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        try { stream?.release() } catch (_: Exception) {}
        stream = null
        try { spotter?.release() } catch (_: Exception) {}
        spotter = null
        if (wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

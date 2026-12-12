package com.amni.drive.voice
import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.amni.drive.MainActivity
import com.amni.drive.wire.CarMic
import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
object VoiceSearch {
    const val REQ_VOICE_MIC = 4107
    private const val TAG = "Amni.Voice"
    private const val NOTIF_CH = "amni_voice_perm"
    private const val NOTIF_ID = 4108
    private val main = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    @Volatile private var carMicOut: OutputStream? = null
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()
    private var pendingCallbacks: Pair<(String) -> Unit, (String?) -> Unit>? = null
    private val clearStatusRun = Runnable { _status.value = null }
    tailrec fun findActivity(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> findActivity(ctx.baseContext)
        else -> null
    }
    fun postStatus(msg: String?, holdMs: Long = 3500L) {
        main.removeCallbacks(clearStatusRun)
        _status.value = msg?.takeIf { it.isNotBlank() }
        if (msg != null && holdMs > 0L) main.postDelayed(clearStatusRun, holdMs)
    }
    fun hasMicPermission(ctx: Context): Boolean = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun available(ctx: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx) || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))
    fun onMicPermissionResult(ctx: Context, granted: Boolean) {
        val cb = pendingCallbacks
        pendingCallbacks = null
        if (granted && cb != null) {
            listen(ctx, cb.first, cb.second)
        } else if (!granted) {
            val msg = "Microphone permission denied"
            postStatus(msg, 4000L)
            cb?.first?.invoke(msg)
            cb?.second?.invoke(null)
        }
    }
    fun onSystemDialogResult(spoken: String?) {
        val cb = pendingCallbacks
        pendingCallbacks = null
        val clean = spoken?.trim()?.takeIf { it.isNotEmpty() }
        if (clean != null) {
            postStatus("\"$clean\"", 2500L)
            cb?.second?.invoke(clean)
        } else {
            postStatus("Didn't catch that", 3000L)
            cb?.second?.invoke(null)
        }
    }
    private fun promptMicPermission(ctx: Context, appCtx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        pendingCallbacks = onState to onResult
        val act = findActivity(ctx)
        if (act != null) {
            val msg = "Allow microphone prompt to speak"
            postStatus(msg, 8000L)
            onState(msg)
            ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_VOICE_MIC)
            return
        }
        val msg = "Allow microphone on phone"
        postStatus(msg, 7000L)
        onState(msg)
        val open = Intent(appCtx, MainActivity::class.java).putExtra(MainActivity.EXTRA_REQUEST_MIC, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { appCtx.startActivity(open) }
        runCatching {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(NotificationChannel(NOTIF_CH, "Amni-Drive Voice", NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(appCtx, NOTIF_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(NOTIF_ID, NotificationCompat.Builder(appCtx, NOTIF_CH).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Enable Amni-Drive Voice Search").setContentText("Tap to grant microphone access for voice navigation & media").setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(pi).build())
        }
    }
    private fun launchSystemSpeechDialog(ctx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit): Boolean {
        val act = findActivity(ctx) as? MainActivity ?: return false
        return runCatching {
            pendingCallbacks = onState to onResult
            postStatus("Listening...", 10000L)
            onState("Listening...")
            act.launchSpeechPrompt()
            true
        }.getOrDefault(false)
    }
    fun listen(ctx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        val appCtx = ctx.applicationContext
        main.post {
            stopOnMain()
            val emitState: (String) -> Unit = { s ->
                val sticky = s.startsWith("Listening") || s.startsWith("Hearing") || s.startsWith("Processing") || s.startsWith("\"")
                postStatus(s, if (sticky) 12000L else 3800L)
                onState(s)
            }
            if (!hasMicPermission(appCtx) && !CarMic.available.value) {
                promptMicPermission(ctx, appCtx, onState, onResult)
                return@post
            }
            val recAvail = SpeechRecognizer.isRecognitionAvailable(appCtx)
            val onDevAvail = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx)
            if (!recAvail && !onDevAvail) {
                if (launchSystemSpeechDialog(ctx, onState, onResult)) return@post
            }
            startRecognizerOnMain(ctx, appCtx, onDevice = !recAvail && onDevAvail, allowFallback = recAvail || onDevAvail, onState = emitState, onResult = onResult)
        }
    }
    private fun startRecognizerOnMain(ctx: Context, appCtx: Context, onDevice: Boolean, allowFallback: Boolean, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        stopOnMain()
        val r = try {
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) SpeechRecognizer.createOnDeviceSpeechRecognizer(appCtx) else SpeechRecognizer.createSpeechRecognizer(appCtx)
        } catch (e: Exception) {
            Log.w(TAG, "createSpeechRecognizer failed: ${e.message}")
            if (allowFallback && !onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx)) {
                startRecognizerOnMain(ctx, appCtx, onDevice = true, allowFallback = false, onState = onState, onResult = onResult)
                return
            }
            if (launchSystemSpeechDialog(ctx, onState, onResult)) return
            onState("No speech service installed on phone")
            onResult(null)
            return
        }
        sr = r
        onState(if (onDevice) "Listening (on-device)..." else "Listening...")
        var delivered = false
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onState("Listening... speak now")
            override fun onBeginningOfSpeech() = onState("Hearing you...")
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { carMicDone(); onState("Processing...") }
            override fun onError(error: Int) {
                if (delivered) return
                carMicDone()
                Log.w(TAG, "speech error=$error onDevice=$onDevice")
                val canRetryOnDevice = allowFallback && !onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx) && (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER || error == SpeechRecognizer.ERROR_CLIENT)
                if (canRetryOnDevice) { startRecognizerOnMain(ctx, appCtx, onDevice = true, allowFallback = false, onState = onState, onResult = onResult); return }
                if ((error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) && launchSystemSpeechDialog(ctx, onState, onResult)) {
                    delivered = true
                    stopOnMain()
                    return
                }
                delivered = true
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied"
                    SpeechRecognizer.ERROR_AUDIO -> "Mic busy"
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network timeout"
                    else -> "Voice error ($error)"
                }
                onState(msg)
                onResult(null)
                stopOnMain()
            }
            override fun onResults(results: Bundle?) {
                if (delivered) return
                delivered = true
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                onResult(text?.takeIf { it.isNotEmpty() })
                stopOnMain()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { onState("\"$it\"") }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appCtx.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
        }
        var readFd: ParcelFileDescriptor? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && CarMic.available.value) {
            runCatching {
                val pipe = ParcelFileDescriptor.createPipe()
                val out = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
                if (CarMic.start { pcm -> runCatching { out.write(pcm) } }) {
                    carMicOut = out
                    readFd = pipe[0]
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, CarMic.channels)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarMic.sampleRate)
                } else {
                    runCatching { out.close() }
                    runCatching { pipe[0].close() }
                }
            }.onFailure { Log.w(TAG, "car mic pipe failed: ${it.message}") }
        }
        runCatching { r.startListening(intent) }.onFailure {
            Log.w(TAG, "startListening failed: ${it.message}")
            runCatching { readFd?.close() }
            if (!launchSystemSpeechDialog(ctx, onState, onResult)) {
                onState("Voice start failed: ${it.message}")
                onResult(null)
            }
            stopOnMain()
        }
    }
    fun stop() { main.post { stopOnMain() } }
    private fun carMicDone() {
        CarMic.stop()
        runCatching { carMicOut?.close() }
        carMicOut = null
    }
    private fun stopOnMain() {
        if (carMicOut != null) carMicDone()
        runCatching { sr?.cancel() }
        runCatching { sr?.destroy() }
        sr = null
    }
}

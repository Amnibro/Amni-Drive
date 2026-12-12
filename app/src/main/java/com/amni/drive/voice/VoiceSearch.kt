package com.amni.drive.voice
import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.amni.drive.MainActivity
import com.amni.drive.launcher.CarApps
import com.amni.drive.wire.CarMic
import java.io.OutputStream
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
class VoiceCaptureActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private val autoClose = Runnable { if (!isFinishing) closeQuietly() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window?.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        VoiceSearch.attachTrampoline(this)
        ui.postDelayed(autoClose, 17_000L)
        dispatchMode(intent)
    }
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        VoiceSearch.attachTrampoline(this)
        ui.removeCallbacks(autoClose)
        ui.postDelayed(autoClose, 17_000L)
        dispatchMode(intent)
    }
    private fun dispatchMode(i: Intent?) {
        when (i?.getIntExtra(EXTRA_MODE, MODE_LISTEN) ?: MODE_LISTEN) {
            MODE_PERM -> {
                if (!VoiceSearch.hasMicPermission(this)) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), VoiceSearch.REQ_VOICE_MIC)
                else VoiceSearch.onMicPermissionResult(this, true)
            }
            MODE_PROMPT -> if (!launchSystemSpeechPrompt()) VoiceSearch.onTrampolineReady(this)
            else -> VoiceSearch.onTrampolineReady(this)
        }
    }
    @Suppress("DEPRECATION")
    fun launchSystemSpeechPrompt(): Boolean = runCatching {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag()).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a place or 'play song'...")
        startActivityForResult(i, REQ_PROMPT)
        true
    }.getOrDefault(false)
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == VoiceSearch.REQ_VOICE_MIC) {
            val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            VoiceSearch.onMicPermissionResult(this, ok)
            if (!ok) closeQuietly()
        }
    }
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROMPT) {
            val spoken = if (resultCode == RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
            VoiceSearch.onSystemDialogResult(spoken)
            closeQuietly()
        }
    }
    fun closeQuietly() {
        ui.removeCallbacks(autoClose)
        if (!isFinishing) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
    override fun onDestroy() {
        ui.removeCallbacks(autoClose)
        VoiceSearch.detachTrampoline(this)
        super.onDestroy()
    }
    companion object {
        const val EXTRA_MODE = "voice_mode"
        const val MODE_PERM = 1
        const val MODE_LISTEN = 2
        const val MODE_PROMPT = 3
        private const val REQ_PROMPT = 4111
        fun launch(ctx: Context, mode: Int): Boolean {
            val appCtx = ctx.applicationContext
            val i = Intent(appCtx, VoiceCaptureActivity::class.java).putExtra(EXTRA_MODE, mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
                else appCtx.startActivity(i)
                true
            }.getOrDefault(false)
            if (ok && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || android.provider.Settings.canDrawOverlays(appCtx))) return true
            if (CarApps.ready.value) return CarApps.openIntentOnDisplay(Display.DEFAULT_DISPLAY, MainActivity.ACTION_OPEN_NAV, "", appCtx.packageName)
            return ok
        }
    }
}
object CarVoiceSpeaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null
    private var focusReq: AudioFocusRequest? = null
    private val attrs: AudioAttributes by lazy {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    }
    fun speak(ctx: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq == null) {
            focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs).build()
        }
        val cur = tts
        if (cur != null && ready) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusReq?.let { am?.requestAudioFocus(it) }
            cur.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "amni-msg")
            return
        }
        pendingText = clean
        if (cur != null) return
        tts = TextToSpeech(app) { st ->
            if (st == TextToSpeech.SUCCESS) {
                ready = true
                tts?.let { t ->
                    runCatching { t.language = Locale.getDefault().takeIf { it.language == "en" } ?: Locale.US }
                    t.setAudioAttributes(attrs)
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusReq?.let { am?.abandonAudioFocusRequest(it) } }
                        @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusReq?.let { am?.abandonAudioFocusRequest(it) } }
                    })
                    pendingText?.let { q ->
                        pendingText = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusReq?.let { am?.requestAudioFocus(it) }
                        t.speak(q, TextToSpeech.QUEUE_FLUSH, null, "amni-msg")
                    }
                }
            }
        }
    }
}
object VoiceSearch {
    const val REQ_VOICE_MIC = 4107
    private const val TAG = "Amni.Voice"
    private const val NOTIF_CH = "amni_voice_perm"
    private const val NOTIF_ID = 4108
    private val main = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    @Volatile private var carMicOut: OutputStream? = null
    @Volatile private var activeMain: MainActivity? = null
    @Volatile private var trampoline: VoiceCaptureActivity? = null
    private var listenGen = 0
    private var awaitingTrampolineGen = -1
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()
    private var pendingCallbacks: Pair<(String) -> Unit, (String?) -> Unit>? = null
    private val clearStatusRun = Runnable { _status.value = null }
    fun onMainResumed(act: MainActivity) {
        activeMain = act
        main.post {
            if (awaitingTrampolineGen >= 0) {
                awaitingTrampolineGen = -1
                pendingCallbacks?.let { cb -> beginPipelineOnMain(act, act.applicationContext, cb.first, cb.second) }
            }
        }
    }
    fun onMainPaused(act: MainActivity) { if (activeMain === act) activeMain = null }
    internal fun attachTrampoline(act: VoiceCaptureActivity) { trampoline = act }
    internal fun detachTrampoline(act: VoiceCaptureActivity) { if (trampoline === act) trampoline = null }
    private fun closeTrampoline() { trampoline?.closeQuietly(); trampoline = null }
    tailrec fun findActivity(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> findActivity(ctx.baseContext)
        else -> null
    }
    private fun topPhoneActivity(ctx: Context?): Activity? {
        val direct = findActivity(ctx)?.takeIf { runCatching { it.display?.displayId == Display.DEFAULT_DISPLAY }.getOrDefault(true) }
        return direct ?: trampoline?.takeIf { !it.isFinishing } ?: activeMain?.takeIf { !it.isFinishing }
    }
    fun postStatus(msg: String?, holdMs: Long = 3500L) {
        main.removeCallbacks(clearStatusRun)
        _status.value = msg?.takeIf { it.isNotBlank() }
        if (msg != null && holdMs > 0L) main.postDelayed(clearStatusRun, holdMs)
    }
    fun hasMicPermission(ctx: Context): Boolean = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun available(ctx: Context): Boolean = runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false) || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false))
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
            closeTrampoline()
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
        closeTrampoline()
    }
    internal fun onTrampolineReady(act: VoiceCaptureActivity) {
        main.post {
            val cb = pendingCallbacks ?: run { act.closeQuietly(); return@post }
            if (awaitingTrampolineGen < 0) return@post
            awaitingTrampolineGen = -1
            beginPipelineOnMain(act, act.applicationContext, cb.first, cb.second)
        }
    }
    private fun promptMicPermission(ctx: Context, appCtx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        pendingCallbacks = onState to onResult
        val act = topPhoneActivity(ctx)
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
        if (!VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_PERM)) {
            val open = Intent(appCtx, MainActivity::class.java).putExtra(MainActivity.EXTRA_REQUEST_MIC, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            runCatching { appCtx.startActivity(open) }
            runCatching {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(NotificationChannel(NOTIF_CH, "Amni-Drive Voice", NotificationManager.IMPORTANCE_HIGH))
                val pi = PendingIntent.getActivity(appCtx, NOTIF_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                nm.notify(NOTIF_ID, NotificationCompat.Builder(appCtx, NOTIF_CH).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Enable Amni-Drive Voice Search").setContentText("Tap to grant microphone access for voice navigation & media").setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(pi).build())
            }
        }
    }
    private fun launchSystemSpeechDialog(ctx: Context, appCtx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit): Boolean {
        val tr = trampoline?.takeIf { !it.isFinishing }
        if (tr != null) {
            pendingCallbacks = onState to onResult
            postStatus("Listening...", 10_000L)
            onState("Listening...")
            if (tr.launchSystemSpeechPrompt()) return true
        }
        val act = (topPhoneActivity(ctx) as? MainActivity)
        if (act != null) {
            return runCatching {
                pendingCallbacks = onState to onResult
                postStatus("Listening...", 10_000L)
                onState("Listening...")
                act.launchSpeechPrompt()
                true
            }.getOrDefault(false)
        }
        val canResolve = runCatching { appCtx.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty() }.getOrDefault(false)
        if (!canResolve) return false
        pendingCallbacks = onState to onResult
        postStatus("Listening...", 10_000L)
        onState("Listening...")
        return VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_PROMPT)
    }
    fun listen(ctx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        val appCtx = ctx.applicationContext
        main.post {
            stopRecognizerOnly()
            val emitState: (String) -> Unit = { s ->
                val sticky = s.startsWith("Listening") || s.startsWith("Hearing") || s.startsWith("Processing") || s.startsWith("\"")
                postStatus(s, if (sticky) 12_000L else 3800L)
                onState(s)
            }
            if (!hasMicPermission(appCtx)) {
                promptMicPermission(ctx, appCtx, emitState, onResult)
                return@post
            }
            pendingCallbacks = emitState to onResult
            val hostAct = topPhoneActivity(ctx)
            if (hostAct != null) {
                awaitingTrampolineGen = -1
                beginPipelineOnMain(hostAct, appCtx, emitState, onResult)
            } else {
                val g = ++listenGen
                awaitingTrampolineGen = g
                emitState("Listening...")
                val launched = VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_LISTEN)
                main.postDelayed({
                    if (awaitingTrampolineGen == g) {
                        awaitingTrampolineGen = -1
                        val cb = pendingCallbacks ?: return@postDelayed
                        beginPipelineOnMain(topPhoneActivity(ctx) ?: appCtx, appCtx, cb.first, cb.second)
                    }
                }, if (launched) 450L else 50L)
            }
        }
    }
    private fun beginPipelineOnMain(recCtx: Context, appCtx: Context, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        val recAvail = runCatching { SpeechRecognizer.isRecognitionAvailable(appCtx) }.getOrDefault(false)
        val onDevAvail = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx) }.getOrDefault(false)
        val stages = ArrayList<Int>(3)
        if (recAvail) stages += STAGE_CLOUD
        if (onDevAvail) stages += STAGE_ON_DEVICE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && CarMic.available.value) stages += STAGE_CAR_MIC
        if (stages.isEmpty()) {
            if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                onState("No speech service installed on phone")
                onResult(null)
                closeTrampoline()
            }
            return
        }
        runStageOnMain(recCtx, appCtx, stages, 0, onState, onResult)
    }
    private const val STAGE_CLOUD = 0
    private const val STAGE_ON_DEVICE = 1
    private const val STAGE_CAR_MIC = 2
    private fun runStageOnMain(recCtx: Context, appCtx: Context, stages: List<Int>, idx: Int, onState: (String) -> Unit, onResult: (String?) -> Unit) {
        stopRecognizerOnly()
        val stage = stages.getOrNull(idx) ?: run {
            if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                onState("Voice search unavailable")
                onResult(null)
                closeTrampoline()
            }
            return
        }
        val g = ++listenGen
        val onDevice = stage == STAGE_ON_DEVICE
        val useCarMic = stage == STAGE_CAR_MIC
        val r = try {
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) SpeechRecognizer.createOnDeviceSpeechRecognizer(recCtx) else SpeechRecognizer.createSpeechRecognizer(recCtx)
        } catch (e: Exception) {
            Log.w(TAG, "createSpeechRecognizer stage=$stage failed: ${e.message}")
            if (idx + 1 < stages.size) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
            else if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                onState("No speech service installed on phone")
                onResult(null)
                closeTrampoline()
            }
            return
        }
        sr = r
        onState(if (onDevice) "Listening (offline)..." else "Listening...")
        var delivered = false
        var ready = false
        var heardSpeech = false
        var lastPartial: String? = null
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (g != listenGen) return
                ready = true
                onState("Listening... speak now")
            }
            override fun onBeginningOfSpeech() {
                if (g != listenGen) return
                heardSpeech = true
                onState("Hearing you...")
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (g != listenGen) return
                carMicDone()
                onState("Processing...")
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (g != listenGen) return
                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return
                lastPartial = p
                heardSpeech = true
                onState("\"$p\"")
            }
            override fun onResults(results: Bundle?) {
                if (delivered || g != listenGen) return
                delivered = true
                pendingCallbacks = null
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: lastPartial
                stopRecognizerOnly()
                closeTrampoline()
                onResult(text)
            }
            override fun onError(error: Int) {
                if (delivered || g != listenGen) return
                carMicDone()
                Log.w(TAG, "speech error=$error stage=$stage partial=${lastPartial != null}")
                val quietErr = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (lastPartial != null && quietErr) {
                    delivered = true
                    pendingCallbacks = null
                    val text = lastPartial
                    stopRecognizerOnly()
                    closeTrampoline()
                    onResult(text)
                    return
                }
                val retryable = error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && (!quietErr || !heardSpeech)
                if (retryable && idx + 1 < stages.size) {
                    runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
                    return
                }
                if (!quietErr && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                    delivered = true
                    stopRecognizerOnly()
                    return
                }
                delivered = true
                pendingCallbacks = null
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied"
                    SpeechRecognizer.ERROR_AUDIO -> "Mic busy"
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network timeout"
                    else -> "Voice error ($error)"
                }
                onState(msg)
                stopRecognizerOnly()
                closeTrampoline()
                onResult(null)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appCtx.packageName)
            if (onDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
        }
        var readFd: ParcelFileDescriptor? = null
        if (useCarMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && CarMic.available.value) {
            val attached = runCatching {
                val pipe = ParcelFileDescriptor.createPipe()
                val out = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
                if (CarMic.start { pcm -> runCatching { out.write(pcm) } }) {
                    carMicOut = out
                    readFd = pipe[0]
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, CarMic.channels)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarMic.sampleRate)
                    true
                } else {
                    runCatching { out.close() }
                    runCatching { pipe[0].close() }
                    false
                }
            }.getOrDefault(false)
            if (!attached) {
                runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
                return
            }
            main.postDelayed({
                if (!delivered && g == listenGen && CarMic.bytes == 0L) {
                    Log.w(TAG, "car mic delivered 0 bytes — falling back")
                    carMicDone()
                    runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
                }
            }, 1200L)
        }
        main.postDelayed({
            if (!delivered && g == listenGen && !ready && !heardSpeech) {
                Log.w(TAG, "recognizer ready timeout stage=$stage")
                if (idx + 1 < stages.size) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
                else if (launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                    delivered = true
                    stopRecognizerOnly()
                }
            }
        }, 3500L)
        runCatching { r.startListening(intent) }.onFailure {
            Log.w(TAG, "startListening failed stage=$stage: ${it.message}")
            runCatching { readFd?.close() }
            if (idx + 1 < stages.size) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult)
            else if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) {
                pendingCallbacks = null
                onState("Voice start failed: ${it.message}")
                stopRecognizerOnly()
                closeTrampoline()
                onResult(null)
            }
        }
    }
    fun stop() {
        main.post {
            listenGen++
            awaitingTrampolineGen = -1
            pendingCallbacks = null
            stopRecognizerOnly()
            closeTrampoline()
        }
    }
    private fun carMicDone() {
        CarMic.stop()
        runCatching { carMicOut?.close() }
        carMicOut = null
    }
    private fun stopRecognizerOnly() {
        if (carMicOut != null) carMicDone()
        runCatching { sr?.cancel() }
        runCatching { sr?.destroy() }
        sr = null
    }
}

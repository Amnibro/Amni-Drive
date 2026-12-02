package com.amni.drive.wire
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
object CarMic {
    private const val TAG = "Amni.CarMic"
    val available = MutableStateFlow(false)
    @Volatile var sampleRate = 16000
    @Volatile var channels = 1
    @Volatile var bytes = 0L
        private set
    @Volatile private var request: ((Boolean) -> Unit)? = null
    @Volatile private var listener: ((ByteArray) -> Unit)? = null
    internal fun attach(rate: Int, ch: Int, send: (Boolean) -> Unit) {
        sampleRate = rate
        channels = ch
        request = send
        available.value = true
        Log.i(TAG, "car mic ready ${rate}Hz/${ch}ch")
    }
    internal fun detach() {
        request = null
        listener = null
        available.value = false
    }
    internal fun onPcm(pcm: ByteArray) {
        bytes += pcm.size
        listener?.invoke(pcm)
    }
    fun start(sink: (ByteArray) -> Unit): Boolean {
        val req = request ?: return false
        listener = sink
        bytes = 0L
        return runCatching { req(true) }.onFailure { Log.w(TAG, "open: ${it.message}") }.isSuccess
    }
    fun stop() {
        val was = listener != null
        listener = null
        if (was) runCatching { request?.invoke(false) }
        Log.i(TAG, "car mic stop, received $bytes bytes")
    }
    fun payload(msgId: Int, body: ByteArray): ByteArray? = when {
        msgId == 0 && body.size > 8 -> body.copyOfRange(8, body.size)
        msgId == 1 -> body
        else -> null
    }
}

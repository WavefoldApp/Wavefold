package app.wavefold.player.data.discord

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import app.wavefold.player.BuildConfig
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong

/** Only direct, local Discord-client Rich Presence. Never asks for user tokens. */
object WavefoldDiscordPresence {
    const val APPLICATION_ID = "1586547468240425088"
    val included: Boolean get() = BuildConfig.WAVEFOLD_DISCORD_SDK

    enum class Status { Unavailable, Disabled, AwaitingDiscord, Ready, Publishing, Published, Failed }

    private val _status = MutableStateFlow(if (included) Status.Disabled else Status.Unavailable)
    val status = _status.asStateFlow()
    private val _initialized = MutableStateFlow(false)
    val initialized = _initialized.asStateFlow()
    private var activity = WeakReference<Activity>(null)
    private val sequence = AtomicLong()
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    // Worker-thread state only.
    private var nativeActive = false
    private var live = false
    private var last: WavefoldDiscordPayload? = null

    /** Called from MainActivity; do not load the SDK when the option is off. */
    fun bindActivity(current: Activity) {
        val previous = activity.get()
        activity = WeakReference(current)
        if (included && AppSettings.discordOfficialPresenceEnabled.value) {
            if (previous !== current && _initialized.value) {
                runCatching {
                    Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                        .getMethod("setEngineActivity", Activity::class.java).invoke(null, current)
                }.onFailure { _initialized.value = false; _status.value = Status.Failed }
            }
            enable()
        }
    }

    fun enable() {
        if (!included) return
        val current = activity.get() ?: run {
            _status.value = Status.AwaitingDiscord
            return
        }
        if (_initialized.value) return
        if (runCatching { current.packageManager.getPackageInfo("com.discord", 0) }.isFailure) {
            _status.value = Status.AwaitingDiscord
            return
        }
        // Official SDK Android initialization uses the engine Activity.
        // Reflection permits ordinary GPL builds to omit the proprietary SDK.
        runCatching {
            val init = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            init.getMethod("setEngineActivity", Activity::class.java).invoke(null, current)
            System.loadLibrary("wavefold_discord")
        }.onSuccess {
            _status.value = Status.Ready
            _initialized.value = true
        }.onFailure {
            _initialized.value = false
            _status.value = Status.Failed
        }
    }

    @Synchronized private fun workerHandler(): Handler {
        handler?.let { return it }
        val thread = HandlerThread("Wavefold-Discord").apply { start() }
        worker = thread
        return Handler(thread.looper).also { handler = it }
    }

    internal fun publish(payload: WavefoldDiscordPayload) {
        if (!included || !_initialized.value || !AppSettings.discordOfficialPresenceEnabled.value) return
        val request = sequence.incrementAndGet()
        val queue = workerHandler()
        queue.post {
            if (request != sequence.get() || !AppSettings.discordOfficialPresenceEnabled.value) return@post
            if (!nativeActive) nativeActive = runCatching { WavefoldDiscordNative.start() }.getOrDefault(false)
            if (!nativeActive) { _status.value = Status.Failed; return@post }
            val previous = last
            // Skip duplicate position/lossless samples unless the song, settings,
            // or wall-clock timestamps have actually changed significantly.
            val same = _status.value == Status.Published && previous != null && previous.copy(startMillis = payload.startMillis, endMillis = payload.endMillis) == payload &&
                kotlin.math.abs(previous.startMillis - payload.startMillis) < 1500 &&
                kotlin.math.abs(previous.endMillis - payload.endMillis) < 1500
            live = true
            if (!same) {
                last = payload
                _status.value = Status.Publishing
                runCatching {
                    WavefoldDiscordNative.publish(payload.title.toByteArray(Charsets.UTF_8),
                        payload.artist.toByteArray(Charsets.UTF_8), payload.quality.toByteArray(Charsets.UTF_8),
                        payload.startMillis, payload.endMillis, payload.leadWithTitle, payload.projectLink)
                }.onFailure { _status.value = Status.Failed }
            }
            queue.removeCallbacks(pump)
            queue.post(pump)
        }
    }

    private val pump: Runnable = object : Runnable {
        override fun run() {
            if (!live || !nativeActive) return
            val value = runCatching { WavefoldDiscordNative.pump() }.getOrDefault(-1)
            _status.value = when (value) {
                1 -> Status.Published
                -1 -> Status.Failed
                else -> Status.Publishing
            }
            if (live) handler?.postDelayed(this, if (value == 0) 100L else 500L)
        }
    }

    fun retry() {
        if (!_initialized.value) { enable(); return }
        val queue = synchronized(this) { handler } ?: return
        queue.post { if (live) last?.let(::publish) }
    }

    /** Close only an existing session. No background connection is made while idle. */
    fun clear() {
        val request = sequence.incrementAndGet()
        val queue = synchronized(this) { handler }
        if (queue == null) {
            if (included && !AppSettings.discordOfficialPresenceEnabled.value) _status.value = Status.Disabled
            return
        }
        queue.post {
            if (request != sequence.get()) return@post
            live = false
            last = null
            queue.removeCallbacks(pump)
            if (nativeActive) {
                runCatching { WavefoldDiscordNative.clear() }
                // Give the official SDK a short callback flush before closing;
                // a new song cancels this closure through the generation.
                repeat(4) { i -> queue.postDelayed({
                    if (request == sequence.get() && nativeActive) runCatching { WavefoldDiscordNative.pump() }
                }, i * 100L) }
            }
            queue.postDelayed({
                if (request != sequence.get() || live) return@postDelayed
                if (nativeActive) runCatching { WavefoldDiscordNative.stop() }
                nativeActive = false
                _status.value = if (AppSettings.discordOfficialPresenceEnabled.value && _initialized.value) Status.Ready else Status.Disabled
                synchronized(this) {
                    if (handler == queue && request == sequence.get()) {
                        handler = null
                        worker?.quitSafely()
                        worker = null
                    }
                }
            }, 500L)
        }
    }
}

/** JNI functions are loaded only for the optional SDK build. */
internal object WavefoldDiscordNative {
    external fun start(): Boolean
    external fun publish(title: ByteArray, artist: ByteArray, quality: ByteArray, startMillis: Long,
                         endMillis: Long, leadWithTitle: Boolean, projectLink: Boolean)
    external fun clear()
    external fun pump(): Int
    external fun stop()
}

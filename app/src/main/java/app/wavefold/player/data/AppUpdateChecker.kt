package app.wavefold.player.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.wavefold.player.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Wavefold's official GitHub release check and opt-in verified APK installer. */
object AppUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val apkUrl: String?,
        /** SHA-256 GitHub published for the asset, without the `sha256:` prefix. */
        val apkSha256: String? = null,
        val apkSize: Long? = null,
        /** The release's own Markdown body, shown as this update's "what's new". */
        val notes: String?,
    )

    internal data class UpdateAsset(
        val name: String,
        val url: String,
        val sha256: String?,
        val size: Long?,
    )

    private const val CACHE_SUBDIR = "updates"
    private const val PARTIAL_SUFFIX = ".part"
    private const val MAX_RETRIES = 5
    private const val RETRY_BASE_DELAY_MS = 1_000L

    /**
     * Owns the download so it isn't tied to the activity's composition: leaving
     * the app (or the window being recreated) no longer cancels it.
     */
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var downloadJob: Job? = null
    private val downloadStartLock = Any()

    /** The request currently in flight, so a cancel can interrupt it mid-read. */
    @Volatile
    private var activeCall: Call? = null

    const val REPOSITORY_URL = "https://github.com/WavefoldApp/Wavefold"
    const val RELEASES_URL = "$REPOSITORY_URL/releases"
    internal const val RELEASE_API = "https://api.github.com/repos/WavefoldApp/Wavefold/releases?per_page=30"
    private const val PHONE_PACKAGE = "app.wavefold.player"
    private const val PHONE_PREFIX = "Wavefold-"
    private val checkLock = Mutex()
    // Dedicated client: never attach media-provider tokens or WebDAV credentials.
    private val updateClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()
    }

    enum class CheckState { Idle, Checking, Current, Available, Failed, Unsupported }
    private val _checkState = MutableStateFlow(CheckState.Idle)
    val checkState = _checkState.asStateFlow()

    internal fun usesBetaChannel(version: String): Boolean =
        version.endsWith("-preview") || Regex("-beta(?:\\.?[1-9][0-9]*)?$").containsMatchIn(version)
    enum class UpdateChannel { STABLE, BETA, EXPERIMENTAL }

    private const val CHANNEL_PREFS = "wavefold_updates"
    private const val CHANNEL_KEY = "release_channel"
    private const val CHANNEL_FAMILY_KEY = "release_channel_family"
    private const val MIN_AUTOMATIC_CHECK_GAP_MS = 60_000L
    private var lastCheckAt: Long? = null
    @Volatile private var nextAutomaticCheckAt = 0L

    private fun isExperimental(version: String) = WavefoldReleaseVersion.parse(version)?.kind == WavefoldReleaseVersion.Kind.EXPERIMENTAL

    internal fun defaultChannel(version: String): UpdateChannel = when {
        isExperimental(version) -> UpdateChannel.EXPERIMENTAL
        usesBetaChannel(version) -> UpdateChannel.BETA
        else -> UpdateChannel.STABLE
    }

    internal fun resolveChannel(saved: String?, version: String, savedFamily: String? = null): UpdateChannel {
        // Earlier releases couldn't select Experimental at all. Don't carry
        // their Stable/Beta preference into a manually installed redesign.
        if (isExperimental(version) && savedFamily != "redesign" && saved != UpdateChannel.EXPERIMENTAL.name)
            return UpdateChannel.EXPERIMENTAL
        return UpdateChannel.entries.firstOrNull { it.name == saved } ?: defaultChannel(version)
    }

    private val _channel = MutableStateFlow(defaultChannel(BuildConfig.VERSION_NAME))
    val channel = _channel.asStateFlow()

    /** Restore the user's explicit selection before the automatic startup check. */
    fun init(context: Context) {
        val prefs = context.getSharedPreferences(CHANNEL_PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(CHANNEL_KEY, null)
        _channel.value = resolveChannel(saved, BuildConfig.VERSION_NAME, prefs.getString(CHANNEL_FAMILY_KEY, null))
    }

    /** A channel change is not an installation and must never downgrade the app.
     * Discard previous channel's offer (including its ready APK) before rechecking.
     * An active download is allowed to finish or be cancelled first.
     */
    suspend fun selectChannel(context: Context, channel: UpdateChannel) = withContext(Dispatchers.IO) {
        if (!supported || !checkLock.tryLock()) return@withContext
        try {
            synchronized(downloadStartLock) {
                if (channel == _channel.value || downloadJob?.isCompleted == false ||
                    _download.value is DownloadState.Downloading) return@withContext
                _available.value = null
                (_download.value as? DownloadState.Ready)?.file?.delete()
                _download.value = DownloadState.Idle
                _checkState.value = CheckState.Idle
                context.getSharedPreferences(CHANNEL_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(CHANNEL_KEY, channel.name)
                    .putString(CHANNEL_FAMILY_KEY, if (isExperimental(BuildConfig.VERSION_NAME)) "redesign" else "regular").apply()
                _channel.value = channel
            }
            checkLocked()
        } finally {
            checkLock.unlock()
        }
    }

    val supported: Boolean get() = BuildConfig.APPLICATION_ID == PHONE_PACKAGE &&
        BuildConfig.UPDATE_APK_PREFIX == PHONE_PREFIX

    private val json = Json { ignoreUnknownKeys = true }

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available = _available.asStateFlow()

    /** Where this update's APK download currently stands, for the dialog's progress row. */
    sealed interface DownloadState {
        data object Idle : DownloadState
        data class Downloading(val fraction: Float) : DownloadState
        data class Ready(val file: File) : DownloadState
        data class Failed(val message: String) : DownloadState
    }

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download = _download.asStateFlow()

    /** Set from the UI thread when the user cancels; polled between network reads. */
    @Volatile
    private var downloadCancelled = false

    /** The release this app would update to, and the version it would get from it. */
    internal data class Candidate(
        val release: JsonObject,
        val version: String,
        val asset: UpdateAsset?,
    )

    suspend fun check(automatic: Boolean = false) = withContext(Dispatchers.IO) {
        if (!checkLock.tryLock()) return@withContext
        try {
            val now = SystemClock.elapsedRealtime()
            if (automatic && (now < nextAutomaticCheckAt || lastCheckAt?.let { now - it < MIN_AUTOMATIC_CHECK_GAP_MS } == true)) return@withContext
            checkLocked()
        } finally {
            checkLock.unlock()
        }
    }

    /** Cancel only the foreground release enquiry, never the APK transfer. */
    private suspend fun fetchReleases(): String = suspendCancellableCoroutine { continuation ->
        val call = updateClient.newCall(Request.Builder().url(RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("Cache-Control", "no-cache") // Revalidate intermediary caches too.
            .build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (!it.isSuccessful) {
                            if (it.code == 429 || (it.code == 403 && it.header("X-RateLimit-Remaining") == "0")) {
                                val retry = it.header("Retry-After")?.toLongOrNull()?.times(1000L)
                                    ?: it.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000L)?.minus(System.currentTimeMillis())
                                    ?: 300_000L
                                nextAutomaticCheckAt = SystemClock.elapsedRealtime() + retry.coerceIn(60_000L, 3_600_000L)
                            }
                            throw IOException("Release check failed: HTTP ${it.code}")
                        }
                        it.body.string().takeIf(String::isNotBlank) ?: throw IOException("Empty release response")
                    }
                }
                if (continuation.isActive) result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
            }
        })
    }

    /** Caller holds [checkLock], serializing checks and channel changes. */
    private suspend fun checkLocked() {
        try {
            if (!supported) {
                _available.value = null
                _checkState.value = CheckState.Unsupported
                return
            }
            // Preserve any download while refreshing; never substitute another APK mid-transfer.
            synchronized(downloadStartLock) {
                if (downloadJob?.isCompleted == false || _download.value is DownloadState.Ready) return
                _checkState.value = CheckState.Checking
            }
            lastCheckAt = SystemClock.elapsedRealtime()
            val body = fetchReleases()
            nextAutomaticCheckAt = 0L
            val parsed = json.parseToJsonElement(body) as? JsonArray ?: throw IOException("Invalid release response")
            val candidate = findWavefoldUpdate(parsed, BuildConfig.VERSION_NAME, Build.SUPPORTED_ABIS.toList(), _channel.value)
            val asset = candidate?.asset
            _available.value = if (candidate != null && asset != null) UpdateInfo(
                version = candidate.version,
                releaseUrl = "$RELEASES_URL/tag/v${candidate.version}",
                apkUrl = asset.url,
                apkSha256 = asset.sha256,
                apkSize = asset.size,
                notes = candidate.release["body"]?.jsonPrimitive?.contentOrNull,
            ) else null
            _checkState.value = if (_available.value != null) CheckState.Available else CheckState.Current
        } catch (e: CancellationException) {
            _checkState.value = if (_available.value != null) CheckState.Available else CheckState.Idle
            throw e
        } catch (_: Exception) {
            // Do not hide an already verified offer on a transient failure.
            _checkState.value = if (_available.value != null) CheckState.Available else CheckState.Failed
        }
    }

    /** Only published Wavefold phone APKs from this repository and the selected release channel. */
    internal fun findWavefoldUpdate(
        releases: JsonArray,
        current: String,
        abis: List<String>,
        channel: UpdateChannel = defaultChannel(current),
    ): Candidate? {
        val installed = WavefoldReleaseVersion.parse(current, allowLegacy = true) ?: return null
        val publicReleases = releases.filterIsInstance<JsonObject>()
        val installedPublished = publicReleases.firstOrNull { it["tag_name"]?.jsonPrimitive?.contentOrNull == "v$current" }
            ?.get("published_at")?.jsonPrimitive?.contentOrNull
        return newest(publicReleases.mapNotNull { release ->
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!tag.startsWith("v") || release["draft"]?.jsonPrimitive?.contentOrNull != "false") return@mapNotNull null
            val version = tag.removePrefix("v")
            val parsed = WavefoldReleaseVersion.parse(version) ?: return@mapNotNull null
            val pre = parsed.kind != WavefoldReleaseVersion.Kind.STABLE
            if (release["prerelease"]?.jsonPrimitive?.contentOrNull != pre.toString()) return@mapNotNull null
            val allowed = when (channel) {
                UpdateChannel.STABLE -> parsed.kind == WavefoldReleaseVersion.Kind.STABLE
                UpdateChannel.BETA -> parsed.kind == WavefoldReleaseVersion.Kind.BETA || parsed.kind == WavefoldReleaseVersion.Kind.STABLE
                UpdateChannel.EXPERIMENTAL -> parsed.kind == WavefoldReleaseVersion.Kind.EXPERIMENTAL
            }
            if (!allowed || !isNewer(version, current)) return@mapNotNull null
            // Independent branch counters do not imply Android versionCode
            // ordering. In particular old beta.3 is not a redesign.2 update.
            if (installed.kind == WavefoldReleaseVersion.Kind.EXPERIMENTAL &&
                parsed.kind != installed.kind && parsed.sameBase(installed)) {
                val published = release["published_at"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                if (installedPublished == null || published <= installedPublished) return@mapNotNull null
            }
            // The published filenames and download URL must agree exactly with the tag.
            val validNames = (abis.filter { it in setOf("arm64-v8a", "armeabi-v7a", "x86_64") }
                .map { "$PHONE_PREFIX${version}_$it.apk" } + "$PHONE_PREFIX$version.apk").toSet()
            val assets = release["assets"] as? JsonArray ?: return@mapNotNull null
            val filtered = JsonArray(assets.filterIsInstance<JsonObject>().filter { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@filter false
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
                val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                name in validNames && url == "$RELEASES_URL/download/$tag/$name" &&
                    digest != null && Regex("sha256:[0-9a-fA-F]{64}").matches(digest) && size > 0L
            })
            val safeRelease = JsonObject(release + ("assets" to filtered))
            val asset = selectUpdateApk(safeRelease, abis, PHONE_PREFIX) ?: return@mapNotNull null
            Candidate(release, version, asset)
        })
    }

    /**
     * The highest version among the repos' candidates. On a tie the earlier
     * repo's wins, which is the new one: the same release seen through the old
     * repo's redirect is no different, and the new repo's links stay current.
     */
    internal fun newest(candidates: List<Candidate?>): Candidate? {
        var best: Candidate? = null
        for (candidate in candidates) {
            if (candidate == null) continue
            if (best == null || isNewer(candidate.version, best.version)) best = candidate
        }
        return best
    }

    /**
     * Wipes any APK left over from a previous run. Called once at cold start
     * so a downloaded update is only ever "Install Now" for the session that
     * downloaded it — the next launch starts clean rather than trying to work
     * out whether a leftover file is still good.
     */
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        // The download now outlives the activity, so this can run in a process
        // that is still downloading, or already holds a finished APK that the
        // dialog offers as "Install Now": leave both alone.
        if (downloadJob?.isActive == true || _download.value is DownloadState.Ready) return@withContext
        // A half-finished `.part` file is kept on purpose: it is what lets an
        // interrupted download pick up where it stopped instead of starting over
        // (a leftover for an older version is removed by the next [downloadApk]).
        File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach {
            if (!it.name.endsWith(PARTIAL_SUFFIX)) it.delete()
        }
    }

    /**
     * Pick this device's APK: its own ABI split first, then the universal file.
     * Every asset's published digest and size travel with it so the download
     * can be verified before the installer sees it.
     */
    internal fun selectUpdateApk(
        release: JsonObject,
        supportedAbis: List<String>,
        prefix: String,
    ): UpdateAsset? {
        val apks = release["assets"]?.jsonArray
            ?.mapNotNull { it as? JsonObject }
            ?.mapNotNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val ours = name.startsWith(prefix, ignoreCase = true) &&
                    name.endsWith(".apk", ignoreCase = true) &&
                    asset["state"]?.jsonPrimitive?.contentOrNull == "uploaded"
                if (!ours) return@mapNotNull null
                val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.length == 64 }
                val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                UpdateAsset(name, url, digest, size)
            }
            .orEmpty()

        supportedAbis.forEach { abi ->
            apks.firstOrNull { it.name.substringBeforeLast('.').endsWith("_$abi", ignoreCase = true) }
                ?.let { return it }
        }
        return apks.firstOrNull { asset ->
            asset.name.substringBeforeLast('.').substringAfter(prefix).none { it == '_' }
        }
    }

    /**
     * Starts the download on the checker's own scope, so it keeps going when
     * the activity is closed or recreated. Does nothing if one is already
     * running.
     */
    fun startDownload(context: Context, expected: UpdateInfo) = synchronized(downloadStartLock) {
        if (downloadJob?.isActive == true || _checkState.value != CheckState.Available ||
            _available.value != expected) return@synchronized
        val appContext = context.applicationContext
        // A cancelled download is no longer "active" but may still be winding
        // down; let it finish first, or it would see downloadCancelled reset by
        // this one and keep writing into the same `.part` file.
        val previous = downloadJob
        downloadJob = downloadScope.launch {
            previous?.join()
            downloadApk(appContext)
        }
    }

    /**
     * Streams the current update's APK into the app cache, reporting progress
     * through [download]. The bytes land in a `.part` file that is kept if the
     * transfer breaks (dropped connection, app killed): the next attempt asks
     * the server for the rest with an HTTP Range request. Network errors and
     * transient server answers are retried a few times with a growing delay.
     * A finished file survives a cancelled dialog: until the state is reset,
     * "Install Now" comes straight back without a second download.
     */
    suspend fun downloadApk(context: Context): Unit = withContext(Dispatchers.IO) {
        val info = _available.value ?: return@withContext
        val url = info.apkUrl ?: return@withContext
        downloadCancelled = false
        _download.value = DownloadState.Downloading(0f)

        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        val target = File(dir, "wavefold-${info.version}.apk")
        val partial = File(dir, target.name + PARTIAL_SUFFIX)
        // Drop anything that isn't this version's partial download.
        dir.listFiles()?.forEach { if (it != partial) it.delete() }

        var attempt = 0
        while (true) {
            try {
                if (!transfer(url, partial)) {
                    _download.value = DownloadState.Idle
                    return@withContext
                }
                // Checked on the finished file rather than while streaming, so a
                // download that was resumed across several attempts is covered too.
                val failure = verifyDownload(info.apkSize, info.apkSha256, partial)

                if (failure != null) {
                    // Never leave a file that failed verification where a later
                    // install could pick it up.
                    partial.delete()
                    _download.value = DownloadState.Failed(failure)
                    return@withContext
                }
                // Not worth failing the whole download over: if the move
                // doesn't take, the next pass finds the partial already
                // complete (416) and tries the move again.
                if (!partial.renameTo(target)) throw IOException("Couldn't save the downloaded update")
                val identityFailure = verifyInstalledIdentity(context, target)
                if (identityFailure != null) {
                    target.delete()
                    _download.value = DownloadState.Failed(identityFailure)
                    return@withContext
                }
                _download.value = DownloadState.Ready(target)
                return@withContext
            } catch (e: CancellationException) {
                _download.value = DownloadState.Idle
                throw e
            } catch (e: IOException) {
                if (downloadCancelled) {
                    _download.value = DownloadState.Idle
                    return@withContext
                }
                if (++attempt > MAX_RETRIES) {
                    _download.value = DownloadState.Failed(e.message ?: "Download failed")
                    return@withContext
                }
                // delay() throws CancellationException if the job is cancelled
                // while waiting, which is deliberately left to propagate.
                delay(RETRY_BASE_DELAY_MS shl (attempt - 1))
            } catch (e: Exception) {
                _download.value = if (downloadCancelled) {
                    DownloadState.Idle
                } else {
                    DownloadState.Failed(e.message ?: "Download failed")
                }
                return@withContext
            }
        }
    }

    /** Answers that usually go away on their own, so are worth another attempt. */
    private fun isTransient(code: Int) =
        code == 408 || code == 425 || code == 429 || code >= 500

    /**
     * One pass at fetching [url] into [partial], continuing from whatever is
     * already there. Returns false if the user cancelled (the partial file is
     * left for a later resume), true once the file is complete, and throws
     * [IOException] for anything worth another attempt.
     */
    internal fun transfer(url: String, partial: File): Boolean {
        val have = partial.length()
        val request = Request.Builder().url(url)
            // Plain bytes only: a compressed range could not be appended to
            // the file on disk.
            .header("Accept-Encoding", "identity")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        val call = updateClient.newCall(request)
        activeCall = call
        try {
            if (downloadCancelled) return false
            call.execute().use { response ->
                if (response.code == 416) {
                    // The server has nothing past what we hold: either the partial
                    // is already the whole file, or it doesn't belong to this file.
                    val size = response.header("Content-Range")?.substringAfter("/")?.toLongOrNull()
                    if (size == have) return true
                    partial.delete()
                    throw IOException("Download restarted")
                }
                if (isTransient(response.code)) throw IOException("Download failed: HTTP ${response.code}")
                check(response.isSuccessful) { "Download failed: HTTP ${response.code}" }
                val body = response.body ?: throw IOException("Empty download body")

                // 206 continues the partial file, but only if it starts where
                // we left off; a plain 200 means the server ignored the Range
                // header and is sending everything again.
                val resumed = response.code == 206 && have > 0
                if (resumed) {
                    val start = response.header("Content-Range")
                        ?.removePrefix("bytes ")?.substringBefore("-")?.toLongOrNull()
                    if (start != have) {
                        partial.delete()
                        throw IOException("Server resumed from the wrong place")
                    }
                }
                val offset = if (resumed) have else 0L
                val remaining = body.contentLength().takeIf { it > 0 }
                val total = remaining?.let { it + offset }

                var written = offset
                body.byteStream().use { input ->
                    java.io.FileOutputStream(partial, resumed).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (downloadCancelled) return false
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            total?.let {
                                _download.value =
                                    DownloadState.Downloading((written.toFloat() / it).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (total != null && written != total) throw IOException("Connection closed early")
            }
        } finally {
            activeCall = null
        }
        return true
    }

    /**
     * Stops an in-flight download. The request is cancelled too, so a stalled
     * connection stops now instead of when its read times out; the partial
     * file stays for a later resume.
     */
    fun cancelDownload() {
        downloadCancelled = true
        activeCall?.cancel()
        downloadJob?.cancel()
    }

    /**
     * Checks a finished download against the size and SHA-256 GitHub published
     * for the asset. Returns what is wrong with it, or null if it is fine (or
     * the release published nothing to check against).
     */
    internal fun verifyDownload(expectedSize: Long?, expectedSha256: String?, file: File): String? {
        if (expectedSize != null && file.length() != expectedSize) {
            return "Downloaded APK size does not match the release"
        }
        if (expectedSha256 != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
            if (!expectedSha256.equals(actual, ignoreCase = true)) return "Downloaded APK failed its SHA-256 check"
        }
        return null
    }

    /** Back to square one after a failure, so the dialog offers Download again. */
    fun resetDownload() {
        _download.value = DownloadState.Idle
    }

    /**
     * Hands a downloaded APK to the system installer.
     *
     * Sideloaded apps need the user's blessing per app ("install unknown apps");
     * without it the installer intent silently does nothing on most ROMs, so
     * the user is sent to that one switch first and taps Install again after.
     */
    fun installApk(context: Context, file: File, expected: UpdateInfo) = synchronized(downloadStartLock) {
        // A sheet from a previous channel must not install another channel's offer,
        // even if a stale click is dispatched before Compose redraws.
        if (!supported || _available.value != expected ||
            _download.value != DownloadState.Ready(file) || !file.isFile) return@synchronized
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val opened = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (opened) return@synchronized
        }
        // Digest and size are checked before this point; also refuse an APK
        // that is a different package, which would otherwise hand the user a
        // silent failed install after a 100 MB download.
        //
        // Reported through the download state, never thrown: the phone's
        // update dialog calls this straight from a click handler, so an
        // exception here would crash the app (e.g. a dev build offered the
        // release package).
        val archive = runCatching { context.packageManager.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
        if (!isExpectedPackage(archive?.packageName, context.packageName)) {
            file.delete()
            _download.value = DownloadState.Failed("Downloaded APK is not ${context.packageName}")
            return@synchronized
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        // Android's package installer handles ACTION_VIEW for this APK MIME
        // type. It still presents the system's installation confirmation;
        // Wavefold never requests or performs an unattended install.
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            _download.value = DownloadState.Failed("Unable to open the Android package installer")
        }
        Unit
    }

    /** Refuse a foreign signer, package or version-code downgrade before offering Install. */
    @Suppress("DEPRECATION")
    private fun verifyInstalledIdentity(context: Context, file: File): String? = runCatching {
        val pm = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flag)
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flag) ?: return "Invalid APK"
        if (!isExpectedPackage(archive.packageName, context.packageName)) return "Incorrect APK package"
        if (PackageInfoCompat.getLongVersionCode(archive) < PackageInfoCompat.getLongVersionCode(installed)) return "APK downgrade refused"
        fun signers(info: android.content.pm.PackageInfo): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
            return signatures.orEmpty().map { it.toCharsString() }.toSet()
        }
        val own = signers(installed)
        if (own.isEmpty() || own != signers(archive)) "APK signature does not match the installed app" else null
    }.getOrElse { "Could not verify APK signing identity" }

    /** Whether a downloaded APK's package is the one installed; an unreadable archive is not. */
    internal fun isExpectedPackage(archivePackage: String?, ownPackage: String): Boolean =
        archivePackage != null && archivePackage == ownPackage

    internal fun isNewer(latest: String, current: String): Boolean {
        val l = WavefoldReleaseVersion.parse(latest, allowLegacy = true) ?: return false
        val c = WavefoldReleaseVersion.parse(current, allowLegacy = true) ?: return false
        return l > c
    }
}

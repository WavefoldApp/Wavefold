package app.wavefold.player.data.profile

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.wavefold.player.AppIcon
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal object MembershipAnniversaryStore {
    // Separate from profile media preferences (excluded from Android Auto Backup).
    const val PREFS = "wavefold_member_anniversary"
    const val LEGACY = "local_user_profile"
    const val MONTH = "member_since_month"
    const val DATE = "member_since_date"
    const val SEEN = "anniversary_seen_years"
    const val ENABLED = "anniversary_enabled"
    private const val SEED = PersonalAnniversaryEdition.SEED_KEY
    private const val THEME_YEAR = "anniversary_active_theme_year"
    private const val NORMAL_ICON = "anniversary_normal_icon"
    private const val TEMP_ICON_YEAR = "anniversary_icon_year"
    private const val NEXT_WAKE = "celebration_next_wake"
    private const val WORK = "wavefold-anniversary-icon-expiration"
    private const val LAUNCHER_WORK = "wavefold-safe-launcher-icon-update"
    val backupKeys = AnniversaryBackup.keys
    private val current = MutableStateFlow(AnniversaryProgress())
    val progress = current.asStateFlow()
    private val currentBadge = MutableStateFlow<MembershipBadge?>(null)
    val badge = currentBadge.asStateFlow()
    private val currentSeason = MutableStateFlow<SeasonalCelebration?>(null)
    val season = currentSeason.asStateFlow()
    private fun SeasonalCelebration.launcherIcon(): AppIcon = when (this) {
        SeasonalCelebration.CHRISTMAS -> AppIcon.SeasonChristmas
        SeasonalCelebration.NEW_YEAR -> AppIcon.SeasonNewYear
        SeasonalCelebration.EASTER -> AppIcon.SeasonEaster
        SeasonalCelebration.HALLOWEEN -> AppIcon.SeasonHalloween
    }
    private val currentSeasonalIcon = MutableStateFlow<Int?>(null)
    val seasonalIcon = currentSeasonalIcon.asStateFlow()
    fun selectedNormalIcon(context: Context): AppIcon {
        val p = prefs(context)
        return AppIcon.entries.firstOrNull { it.name == p.value(NORMAL_ICON) && it.anniversaryYear == null && !it.isSeasonal }
            ?: AppIcon.current(context).takeIf { it.anniversaryYear == null && !it.isSeasonal } ?: AppIcon.Default
    }
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun SharedPreferences.value(key: String): String? = all[key] as? String
    private fun String?.month() = this?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
    private fun String?.date() = this?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun String?.years(): Set<Int> = orEmpty().split(',').mapNotNull { it.toIntOrNull()?.takeIf { y -> y in 1..200 } }.toSet()

    private fun ensureSeed(p:SharedPreferences):String {
        p.value(SEED)?.takeIf(PersonalAnniversaryEdition::validSeed)?.let{return it}
        val seed=java.util.UUID.randomUUID().toString().replace("-","")
        p.edit().putString(SEED,seed).apply()
        return seed
    }

    /** A new member's day is the day they finish onboarding, not the download date. */
    @Synchronized fun registerCreation(context: Context, today: LocalDate = LocalDate.now()) {
        val p = prefs(context)
        ensureSeed(p)
        if (p.value(MONTH) != null || context.getSharedPreferences(LEGACY, Context.MODE_PRIVATE).value(MONTH) != null) return
        p.edit().putString(DATE, today.toString()).putString(MONTH, YearMonth.from(today).toString()).apply()
    }

    @Synchronized fun origin(context: Context, today: LocalDate = LocalDate.now()): MembershipOrigin? {
        val p = prefs(context)
        val savedMonth = p.value(MONTH).month()
            ?: context.getSharedPreferences(LEGACY, Context.MODE_PRIVATE).value(MONTH).month()
        val savedDate = p.value(DATE).date()
        // Exact date is persisted in local civil time: changing timezone does
        // not reinterpret it from epoch millis on every start.
        val installed = if (savedDate != null || p.value(MONTH) != null) null else {
            @Suppress("DEPRECATION")
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }
                .getOrNull()?.takeIf { it > 0 }?.let {
                    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                }
        }
        val history = if (savedMonth != null || savedDate != null) null else ListeningStats.months().firstOrNull()
        val origin = resolveMembershipOrigin(savedMonth, savedDate, installed, history, today) ?: return null
        if (p.value(MONTH).month() != origin.month || savedDate != origin.date) {
            p.edit().putString(MONTH, origin.month.toString()).apply {
                if (origin.date == null) remove(DATE) else putString(DATE, origin.date.toString())
            }.apply()
        }
        ensureSeed(p)
        return origin
    }

    private fun read(p: SharedPreferences, dayYear: Int?) = AnniversaryProgress(
        dayYear = dayYear, seenYears = p.value(SEEN).years(),
        celebrations = p.value(ENABLED) != "false", themeYear = null,
        identitySeed=p.value(SEED),
    )

    private fun write(p: SharedPreferences, value: AnniversaryProgress) {
        val edit = p.edit()
        fun persist(key: String, raw: String?) {
            if (p.value(key) != raw) {
                if (raw == null) edit.remove(key) else edit.putString(key, raw)
            }
        }
        persist(SEEN, value.seenYears.sorted().joinToString(","))
        persist(ENABLED, value.celebrations.toString())
        persist(THEME_YEAR, null)
        edit.apply()
        current.value = value
    }

    @Synchronized fun refresh(context: Context, schedule: Boolean = true, fromWorker: Boolean = false) {
        val today = LocalDate.now()
        val p = prefs(context)
        val membership = origin(context, today)
        currentBadge.value = MembershipBadge.at(membership, today)
        val dayYear = membership?.anniversaryYear(today)
        var value = read(p, dayYear)
        if (!value.celebrations && dayYear != null) value = value.dismiss(dayYear)
        currentSeason.value = SeasonalCelebration.on(today)
        val reward = value.reward
        val activeBirthday = p.value(TEMP_ICON_YEAR)?.toIntOrNull() == dayYear && dayYear != null && reward != null && value.celebrations
        if (!activeBirthday && p.contains(TEMP_ICON_YEAR)) p.edit().remove(TEMP_ICON_YEAR).apply()
        val seasonal = currentSeason.value?.launcherIcon()
        val desired = if (activeBirthday) selectedNormalIcon(context).anniversaryEdition(reward?.launcherVariant,dayYear) else seasonal
        val normal = selectedNormalIcon(context)
        // Persist the original manual choice before requesting a temporary
        // alias. Failed, deferred, or interrupted writes must not lose it.
        if (!p.contains(NORMAL_ICON)) p.edit().putString(NORMAL_ICON, normal.name).apply()
        val target = desired ?: normal
        if (!AppIcon.isOnlyActive(context, target)) enqueueLauncherUpdate(context)
        currentSeasonalIcon.value = seasonal?.takeUnless { activeBirthday }?.let { icon ->
            when (icon) {
                AppIcon.SeasonChristmas -> app.wavefold.player.R.drawable.ic_wf_season_christmas_internal_art
                AppIcon.SeasonNewYear -> app.wavefold.player.R.drawable.ic_wf_season_new_year_internal_art
                AppIcon.SeasonEaster -> app.wavefold.player.R.drawable.ic_wf_season_easter_internal_art
                AppIcon.SeasonHalloween -> app.wavefold.player.R.drawable.ic_wf_season_halloween_internal_art
                else -> null
            }
        }
        if (schedule) runCatching { scheduleExpiration(context, fromWorker) }
        write(p, value.copy(themeYear = value.themeYear?.takeIf { it == dayYear }))
    }

    /** Consume the annual Home celebration once; honor opt-out and restore
     * the normal/seasonal launcher icon on the next date transition. */
    @Synchronized fun celebrateHome(context:Context,year:Int) {
        val p=prefs(context)
        val value=read(p,origin(context)?.anniversaryYear(LocalDate.now()))
        if(value.pendingYear!=year)return
        val icon=selectedNormalIcon(context).anniversaryEdition(value.reward?.launcherVariant,year)
        if(icon!=null)selectAnniversaryIcon(context,icon)
        write(p,value.dismiss(year))
    }

    @Synchronized fun dismiss(context: Context, year: Int) {
        val p = prefs(context)
        write(p, read(p, origin(context)?.anniversaryYear(LocalDate.now())).dismiss(year))
    }

    @Synchronized fun setCelebrations(context: Context, enabled: Boolean) {
        val p = prefs(context)
        write(p, read(p, origin(context)?.anniversaryYear(LocalDate.now())).allowCelebrations(enabled))
    }



    @Synchronized fun selectAnniversaryIcon(context: Context, icon: AppIcon) {
        val year = origin(context)?.anniversaryYear(LocalDate.now()) ?: return
        if (icon != selectedNormalIcon(context).anniversaryEdition(PersonalAnniversaryEdition.forYear(prefs(context).value(SEED),year)?.launcherVariant,year)) return
        val p = prefs(context)
        if (!p.contains(NORMAL_ICON)) p.edit().putString(NORMAL_ICON, selectedNormalIcon(context).name).apply()
        p.edit().putString(TEMP_ICON_YEAR, year.toString()).apply()
        refresh(context)
    }

    @Synchronized fun selectNormalIcon(context: Context, icon: AppIcon) {
        if (icon.anniversaryYear != null || icon.isSeasonal) return
        val p = prefs(context)
        p.edit().putString(NORMAL_ICON, icon.name).remove(TEMP_ICON_YEAR).apply()
        refresh(context)
    }

    // UI/startup/date observers update the in-app celebration immediately,
    // but never mutate activity aliases while the player is visible.
    fun enqueueLauncherUpdate(context: Context) {
        runCatching {
            val request = OneTimeWorkRequestBuilder<SafeLauncherIconWorker>()
                .setInitialDelay(15L, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                LAUNCHER_WORK, ExistingWorkPolicy.KEEP, request,
            )
        }
    }

    @Synchronized fun reconcileLauncher(context: Context): Boolean {
        // A package-replaced broadcast must not create a membership before onboarding.
        if (!AppSettings.onboardingComplete.value) {
            return AppIcon.isOnlyActive(context, AppIcon.Default) ||
                AppIcon.applyTemporary(context, AppIcon.Default)
        }
        val p = prefs(context)
        val today = LocalDate.now()
        val dayYear = origin(context, today)?.anniversaryYear(today)
        val value = read(p, dayYear)
        val normal = selectedNormalIcon(context)
        val activeBirthday = dayYear != null && value.celebrations && value.reward != null &&
            p.value(TEMP_ICON_YEAR)?.toIntOrNull() == dayYear
        val target = (if (activeBirthday) normal.anniversaryEdition(value.reward?.launcherVariant, dayYear)
            else SeasonalCelebration.on(today)?.launcherIcon()) ?: normal
        if (!p.contains(NORMAL_ICON)) p.edit().putString(NORMAL_ICON, normal.name).apply()
        return AppIcon.applyTemporary(context, target)
    }

    private fun scheduleExpiration(context: Context, fromWorker: Boolean) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val p = prefs(context)
        val next = if (p.contains(TEMP_ICON_YEAR)) today.plusDays(1) else SeasonalCelebration.nextChange(today)
        val at = next.atStartOfDay(zone).toInstant()
        val key = at.toString()
        if (p.value(NEXT_WAKE) == key) return
        val millis = Duration.between(Instant.now(), at).toMillis()
        val request = OneTimeWorkRequestBuilder<AnniversaryExpirationWorker>()
            .setInitialDelay(millis.coerceAtLeast(1000L), TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, request)
        p.edit().putString(NEXT_WAKE, key).apply()
    }

    @Synchronized fun scheduledRefresh(context: Context) {
        prefs(context).edit().remove(NEXT_WAKE).apply()
        refresh(context, fromWorker = true)
    }

    fun snapshot(context: Context): Map<String, String> = prefs(context).all.mapNotNull { (k,v) ->
        (v as? String)?.takeIf { k in backupKeys }?.let { k to it }
    }.toMap()

    fun validate(values: Map<String, String>) = AnniversaryBackup.validate(values)

    @Synchronized fun restore(context: Context, values: Map<String, String>, rollback: Boolean = false): Boolean {
        val p = prefs(context)
        val write = AnniversaryBackup.merge(snapshot(context), values, rollback)
        val edit = p.edit()
        backupKeys.forEach(edit::remove)
        write.forEach { (key, value) -> edit.putString(key, value) }
        return edit.commit()
    }
}

class AnniversaryExpirationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        MembershipAnniversaryStore.scheduledRefresh(applicationContext)
        return Result.success()
    }
}

/** Defers icon changes until the Activity is no longer visible and music
 * is not playing. The launcher artwork never takes down the active player. */
class SafeLauncherIconWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val idle = withContext(Dispatchers.Main) {
            !ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                runCatching {
                    val audio = applicationContext.getSystemService(AudioManager::class.java)
                    audio != null && !audio.isMusicActive
                }.getOrDefault(false)
        }
        if (!idle) return Result.retry()
        val applied = runCatching { MembershipAnniversaryStore.reconcileLauncher(applicationContext) }.getOrDefault(false)
        // Let a later app resume/date boundary retry a failed package-manager
        // operation instead of spinning indefinitely on a broken OEM launcher.
        return if (applied || runAttemptCount >= 4) Result.success() else Result.retry()
    }
}

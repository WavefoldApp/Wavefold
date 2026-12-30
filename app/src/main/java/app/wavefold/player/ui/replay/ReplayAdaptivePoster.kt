package app.wavefold.player.ui.replay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import app.wavefold.player.R
import app.wavefold.player.data.stats.ReplaySummary
import app.wavefold.player.data.stats.RecapEditionArtwork
import app.wavefold.player.ui.replay.year.ListeningPersonality
import app.wavefold.player.ui.replay.year.ReplayYear
import app.wavefold.player.ui.replay.year.YearSlide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private data class PosterRow(
    val title: String, val subtitle: String? = null, val artwork: String? = null,
    val showArtwork: Boolean = artwork != null, val circular: Boolean = false,
)
private data class PosterGroup(val title: String, val rows: List<PosterRow>)
private data class PosterContent(
    val heading: String, val hero: String, val groups: List<PosterGroup>, val cover: String?, val hue: Float = 0f,
    val recapEdition: RecapEditionArtwork? = null,
    val overview: PosterOverview? = null,
    val membership: String? = null,
)

private data class PosterOverview(val minutes: String, val label: String, val details: String, val covers: List<String>)
private fun Context.overview(s: ReplaySummary) = PosterOverview(
    formatMinutes(s.totalMs), getString(R.string.replay_year_summary_minutes),
    listOf(resources.getQuantityString(R.plurals.replay_year_songs_word, s.distinctSongs),
        resources.getQuantityString(R.plurals.replay_year_artists_word, s.distinctArtists)).let {
        "${s.distinctSongs} ${it[0]} · ${s.distinctArtists} ${it[1]}"
    },
    s.songs.mapNotNull { it.song.thumbnailUrl }.distinct().take(2),
)
private fun Context.chart(title: Int, rows: List<ReplayRow>) = PosterGroup(getString(title), rows.map {
    PosterRow("${it.rank}. ${it.title}", listOfNotNull(it.subtitle, formatListening(this, it.ms)).joinToString(" · "), it.artworkUrl,
        showArtwork = title != R.string.replay_year_genres_start, circular = title == R.string.wavefold_top_artists)
})
private fun Context.totals(s: ReplaySummary) = PosterGroup(getString(R.string.replay_year_discovery_start), listOf(
    PosterRow(formatMinutes(s.totalMs), getString(R.string.replay_year_summary_minutes)),
    PosterRow(s.distinctSongs.toString(), resources.getQuantityString(R.plurals.replay_year_songs_word,s.distinctSongs)),
    PosterRow(s.distinctArtists.toString(), resources.getQuantityString(R.plurals.replay_year_artists_word,s.distinctArtists)),
    PosterRow(s.distinctAlbums.toString(), resources.getQuantityString(R.plurals.replay_year_albums_word,s.distinctAlbums)),
))
private fun Context.groups(s: ReplaySummary) = listOf(
    chart(R.string.wavefold_top_tracks,s.songRows(5)),
    chart(R.string.wavefold_top_artists,s.artistRows(5)),
    chart(R.string.wavefold_top_albums,s.albumRows(3)),
    chart(R.string.replay_year_genres_start,s.genreRows(3)),
).filter { it.rows.isNotEmpty() }

/** Ordinary Replay: compose the selected data directly into the target size. */
internal suspend fun renderAdaptiveReplayPoster(
    context: Context, s: ReplaySummary, holder: String, page: ReplayStoryPage?, aspect: ReplayImageAspect, previewOnly: Boolean = false, memberSince: String? = null,
): Bitmap {
    val c = context
    val groups = when(page) {
        ReplayStoryPage.SONGS -> listOf(c.chart(R.string.wavefold_top_tracks,s.songRows(5)))
        ReplayStoryPage.ARTISTS -> listOf(c.chart(R.string.wavefold_top_artists,s.artistRows(5)))
        ReplayStoryPage.ALBUMS -> listOf(c.chart(R.string.wavefold_top_albums,s.albumRows(5)))
        ReplayStoryPage.GENRES -> listOf(c.chart(R.string.replay_year_genres_start,s.genreRows(5)))
        ReplayStoryPage.HABITS -> listOf(c.totals(s))
        ReplayStoryPage.MINUTES, ReplayStoryPage.INTRO -> listOf(c.totals(s), c.chart(R.string.wavefold_top_tracks,s.songRows(3)))
        else -> c.groups(s)
    }
    val heading = if (holder.isBlank()) "Replay · ${s.period.localizedChip(c)}" else "Replay · ${s.period.localizedChip(c)} · $holder"
    val hero = page?.let { s.storyHeadline(c,it).joinToString("") { run -> run.text } } ?: formatListening(c,s.totalMs)
    return adaptivePoster(c, PosterContent(heading, hero, groups, s.songs.firstOrNull()?.song?.thumbnailUrl,
        page?.let(::storyHue) ?: 0f, overview = if (page == null || page == ReplayStoryPage.MINUTES) c.overview(s) else null,
        membership = memberSince?.let { c.getString(R.string.member_since_value, it) }), aspect, previewOnly)
}

/** Annual Recap: each shareable slide carries its own facts in a native layout. */
internal suspend fun renderAdaptiveYearPoster(
    context: Context, year: ReplayYear, slide: YearSlide, aspect: ReplayImageAspect, previewOnly: Boolean = false,
): Bitmap {
    val c = context
    val s = year.data.summary
    val title = "Recap ${year.year}"
    val song = s.songs.firstOrNull()?.song
    val topArtist = s.artists.firstOrNull()
    val trackRows = c.chart(R.string.wavefold_top_tracks,s.songRows(5))
    val artistRows = c.chart(R.string.wavefold_top_artists,s.artistRows(5))
    val groups: List<PosterGroup>
    val hero: String
    when (slide) {
        YearSlide.MINUTES -> {
            hero = c.getString(R.string.replay_year_minutes_start) + " " + formatListening(c,s.totalMs)
            groups = listOf(c.totals(s), trackRows.copy(rows = trackRows.rows.take(3)))
        }
        YearSlide.BUSIEST_DAY -> {
            val date = s.busiestDay?.let { LocalDate.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.orEmpty()
            hero = c.getString(R.string.replay_year_busiest_start) + " " + date
            val rows = listOfNotNull(PosterRow(date, c.getString(R.string.replay_year_busiest_minutes, formatMinutes(s.busiestDayMs))),
                year.data.busiestDaySong?.let { PosterRow(it.title,it.artist,it.thumbnailUrl) })
            val days = year.data.dayMs.entries.sortedByDescending { it.value }.take(7).map {
                PosterRow(LocalDate.parse(it.key).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)),formatListening(c,it.value))
            }
            groups = listOf(PosterGroup(c.getString(R.string.replay_year_busiest_start), rows), PosterGroup(c.getString(R.string.wavefold_daily),days))
        }
        YearSlide.CLOCK -> {
            val personality = when(year.personality) {
                ListeningPersonality.NIGHT_OWL -> R.string.replay_year_night_owl
                ListeningPersonality.EARLY_BIRD -> R.string.replay_year_early_bird
                ListeningPersonality.GOLDEN_HOUR -> R.string.replay_year_golden_hour
                ListeningPersonality.DAYTIME -> R.string.replay_year_daytime
                else -> R.string.replay_year_all_day
            }
            hero = c.getString(personality) + " · " + formatHour(c,s.peakHour ?: 0)
            val hours=s.hourOfDay.mapIndexed { h, ms -> PosterRow(formatHour(c,h),formatListening(c,ms)) }
            groups=hours.chunked(12).map { PosterGroup(c.getString(R.string.replay_year_clock_start),it) }
        }
        YearSlide.GENRES -> { hero=c.getString(R.string.replay_year_genres_start);groups=listOf(c.chart(R.string.replay_year_genres_start,s.genreRows(5))) }
        YearSlide.ARTIST_REVEAL -> { hero=topArtist?.title.orEmpty();groups=listOf(artistRows.copy(rows=artistRows.rows.take(1))) }
        YearSlide.TOP_ARTISTS -> { hero=c.getString(R.string.replay_year_top_artists);groups=listOf(artistRows) }
        YearSlide.SONG_REVEAL -> { hero=song?.title.orEmpty();groups=listOf(trackRows.copy(rows=trackRows.rows.take(1))) }
        YearSlide.TOP_SONGS -> { hero=c.getString(R.string.replay_year_top_songs);groups=listOf(trackRows) }
        YearSlide.ALBUMS -> { hero=c.getString(R.string.replay_year_albums);groups=listOf(c.chart(R.string.wavefold_top_albums,s.albumRows(5))) }
        YearSlide.MONTHS -> {
            hero=c.getString(R.string.replay_year_months)
            val months=year.data.monthTops.map {
                val label=it.month.month.getDisplayName(java.time.format.TextStyle.SHORT,Locale.getDefault())+" "+it.month.year
                PosterRow(label+" · "+it.song.song.title,it.song.song.artist,it.song.song.thumbnailUrl)
            }
            groups=months.chunked(7).map { PosterGroup(c.getString(R.string.wavefold_top_tracks),it) }
        }
        YearSlide.DISCOVERY -> { hero=c.getString(R.string.replay_year_discovery_start);groups=listOf(c.totals(s)) }
        YearSlide.SUMMARY,YearSlide.OPENER -> {
            hero=formatListening(c,s.totalMs); groups=listOf(trackRows,artistRows)
        }
    }
    return adaptivePoster(c, PosterContent(title, hero, groups, year.clips[slide]?.thumbnailUrl ?: song?.thumbnailUrl,
        recapEdition = RecapEditionArtwork.forYear(year.year), overview = if (slide == YearSlide.MINUTES) c.overview(s) else null), aspect, previewOnly)
}

private suspend fun adaptivePoster(context: Context, content: PosterContent, aspect: ReplayImageAspect, previewOnly: Boolean): Bitmap = coroutineScope {
    val groups = content.groups.filter { it.rows.isNotEmpty() }
    val overview = content.overview?.takeIf { aspect == ReplayImageAspect.STORY }
    val urls = (if (overview != null) overview.covers else groups.flatMap { it.rows }.mapNotNull { it.artwork })
        .plus(listOfNotNull(content.cover)).distinct()
    val covers = urls.associateWith { url -> async(Dispatchers.IO) { loadBitmap(context,url) } }.mapValues { it.value.await() }
    withContext(Dispatchers.Default) {
        val scale = if (previewOnly) ReplayShareGalleryPolicy.previewScale(aspect.width, aspect.height) else 1f
        val result = Bitmap.createBitmap((aspect.width * scale).toInt().coerceAtLeast(1),
            (aspect.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result).apply { this.scale(scale, scale) }
        val type = Fonts(context)
        val short = minOf(aspect.width,aspect.height).toFloat()
        val margin = short * .055f
        val edition = content.recapEdition
        if (edition != null) drawRecapEditionPosterBackdrop(canvas, edition, aspect.width.toFloat(), aspect.height.toFloat())
        else drawBackdrop(canvas,covers[content.cover],content.hue,aspect.height.toFloat(),aspect.width.toFloat())
        if (overview != null && edition == null) {
            // A lightweight contour motif belongs to the share art, not to the library theme.
            drawOverviewContours(canvas, aspect.width.toFloat(), aspect.height.toFloat())
        }
        val white=Color.WHITE
        val muted=0xD8FFFFFF.toInt()
        if (overview != null) {
            drawOverviewPoster(canvas, context, type, content, overview, covers, aspect)
            return@withContext result
        }
        drawTextBlock(canvas,content.heading,type.body(short*.034f,muted,true),margin,margin,
            aspect.width-2*margin,short*.06f,1)
        drawTextBlock(canvas,content.hero,type.heading(short*.072f,white),margin,short*.102f,
            aspect.width-2*margin,short*.12f,2)
        val panels=AdaptivePosterLayout.plan(aspect.width,aspect.height,groups.size)
        groups.zip(panels).forEach { (group,panel) ->
            canvas.drawRoundRect(RectF(panel.left,panel.top,panel.right,panel.bottom),short*.025f,short*.025f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0x19FFFFFF })
            val pad=short*.022f
            val left=panel.left+pad
            val width=panel.right-panel.left-2*pad
            val headerH=short*.060f
            drawTextBlock(canvas,group.title,type.body(short*.028f,muted,true),left,panel.top+pad,width,headerH*.8f,1)
            val start=panel.top+pad+headerH
            val rowH=(panel.bottom-pad-start)/group.rows.size
            group.rows.forEachIndexed { i,row ->
                val y=start+i*rowH
                // A one-artist panel is taller than a five-track panel. The artwork and
                // both text lines must share a centre, rather than each using a
                // different fraction of that tall slot. Sparse panels can use bigger art.
                val artFraction = if (group.rows.size == 1) .27f else .16f
                val artSize = if(row.showArtwork) minOf(rowH*.84f,width*artFraction,short*.20f) else 0f
                val x=left+if(artSize>0) artSize+pad*.65f else 0f
                val avail=panel.right-pad-x
                val titleSize=minOf(short*.043f,rowH*.39f)
                val rowGap = minOf(short*.006f,rowH*.06f)
                val subtitleLayout = row.subtitle?.takeIf { it.isNotBlank() }?.let {
                    fitTextBlock(it,type.body(minOf(short*.029f,rowH*.28f),muted),avail,rowH*.32f,1)
                }
                val subtitleHeight = subtitleLayout?.height?.toFloat() ?: 0f
                val titleLayout = fitTextBlock(row.title,type.body(titleSize,white,true),avail,
                    (rowH*.92f-subtitleHeight-(if(subtitleHeight>0) rowGap else 0f)).coerceAtLeast(2f),2)
                val titleHeight=titleLayout?.height?.toFloat() ?: 0f
                val placement=AdaptivePosterLayout.placeRow(y,rowH,artSize,titleHeight,subtitleHeight,rowGap)
                // The entire row is clipped as one unit. Neither names nor artwork can
                // overflow the panel or drift away from the associated listening time.
                canvas.save()
                canvas.clipRect(left,y,panel.right-pad,y+rowH)
                if (artSize>0) drawArtwork(canvas,covers[row.artwork],row.title,left,placement.artTop,artSize,row.circular)
                titleLayout?.let { drawLayout(canvas,it,x,placement.titleTop) }
                subtitleLayout?.let { drawLayout(canvas,it,x,placement.subtitleTop) }
                canvas.restore()
            }
        }
        val footer=type.body(short*.026f,muted,true)
        canvas.drawText("Wavefold",margin,aspect.height-short*.033f,footer)
        result
    }
}
/** The large 9:16 editorial art has one focal point and real local cover images.
 * The ranked designs retain their reflowed, measured layouts at every ratio.
 */
private fun drawOverviewPoster(
    canvas: Canvas, context: Context, type: Fonts, content: PosterContent,
    overview: PosterOverview, covers: Map<String, Bitmap?>, aspect: ReplayImageAspect,
) {
    val w = aspect.width.toFloat()
    val h = aspect.height.toFloat()
    val margin = w * .085f
    val available = w - 2 * margin
    val white = Color.WHITE
    val muted = 0xE5FFFFFF.toInt()
    drawLogo(canvas, context, margin + 66f, margin + 44f)
    drawTextBlock(canvas, "Wavefold", type.body(w * .042f, white, true),
        margin + 88f, margin, available - 88f, w * .075f, 1)
    drawTextBlock(canvas, content.heading, type.body(w * .045f, muted, true),
        margin, h * .20f, available, h * .09f, 2)
    val artwork = if (content.recapEdition == null) overview.covers.mapNotNull { covers[it] } else emptyList()
    if (artwork.isNotEmpty()) {
        val size = if (artwork.size == 1) w * .52f else w * .43f
        artwork.take(2).forEachIndexed { i, bitmap ->
            val side = if (i == 0) size else size * .80f
            drawArtwork(canvas, bitmap, "", margin + i * (size + w * .045f),
                h * .33f, side, false)
        }
    }
    val minuteTop = if (artwork.isEmpty()) h * .46f else h * .62f
    drawTextBlock(canvas, overview.minutes, type.heading(w * .22f, white),
        margin, minuteTop, available, h * .15f, 1)
    drawTextBlock(canvas, overview.label, type.body(w * .052f, muted, true),
        margin, minuteTop + h * .135f, available, h * .08f, 2)
    drawTextBlock(canvas, overview.details, type.body(w * .039f, white, true),
        margin, h * .89f, available, h * .05f, 1)
    content.membership?.let {
        drawTextBlock(canvas, it, type.body(w * .027f, muted), margin, h * .94f, available, h * .035f, 1)
    }
}

private fun drawOverviewContours(canvas: Canvas, width: Float, height: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22FFFFFF
        strokeWidth = width * .002f
        style = Paint.Style.STROKE
    }
    repeat(11) { band ->
        val y = height * (.40f + band * .028f)
        val line = Path().apply {
            moveTo(-width * .2f, y)
            cubicTo(width * .16f, y - height * .20f, width * .43f, y + height * .21f, width * .73f, y - height * .065f)
            cubicTo(width * .90f, y - height * .18f, width * 1.12f, y - height * .14f, width * 1.2f, y)
        }
        canvas.drawPath(line, paint)
    }
}

/** Fit type to actual panel, with wrapping before ellipsis at a safe margin. */
private fun fitTextBlock(value: String, paint: Paint, width: Float, height: Float, lines: Int): StaticLayout? {
    if (value.isBlank() || width < 2 || height < 2) return null
    val tp=TextPaint(paint)
    fun build(): StaticLayout = StaticLayout.Builder.obtain(value,0,value.length,tp,width.toInt().coerceAtLeast(1))
        .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
    var layout=build()
    val minimum = minOf(12f, tp.textSize)
    while ((layout.height>height || (layout.lineCount>0 && layout.getEllipsisCount(layout.lineCount-1)>0)) && tp.textSize>minimum) {
        tp.textSize = (tp.textSize*.90f).coerceAtLeast(minimum)
        layout=build()
    }
    // Very dense chart slots may fit one line even if they cannot fit two.
    if (layout.height > height && lines > 1) {
        layout = StaticLayout.Builder.obtain(value,0,value.length,tp,width.toInt().coerceAtLeast(1))
            .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build()
    }
    return layout
}

private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
    canvas.save()
    canvas.translate(x,y)
    layout.draw(canvas)
    canvas.restore()
}

private fun drawTextBlock(canvas: Canvas, value: String, paint: Paint, x: Float, y: Float, width: Float, height: Float, lines: Int) {
    val layout = fitTextBlock(value,paint,width,height,lines) ?: return
    canvas.save()
    canvas.clipRect(x,y,x+width,y+height)
    drawLayout(canvas,layout,x,y)
    canvas.restore()
}


/** Recap posters keep their annual artwork at every export aspect ratio. */
private fun drawRecapEditionPosterBackdrop(canvas: Canvas, edition: RecapEditionArtwork, width: Float, height: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, width, height,
        intArrayOf(edition.dark, edition.mid, edition.light), null, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, width, height, paint)
    paint.shader = null
    paint.color = edition.accent
    paint.alpha = 45
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = minOf(width, height) * .0016f
    repeat(11) { strand ->
        val path = Path()
        repeat(65) { step ->
            val x = step / 64f
            val y = edition.contour(x, strand)
            if (step == 0) path.moveTo(0f, y * height)
            else path.lineTo(x * width, y * height)
        }
        canvas.drawPath(path, paint)
    }
}

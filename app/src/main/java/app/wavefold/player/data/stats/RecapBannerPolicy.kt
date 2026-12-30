package app.wavefold.player.data.stats

/** An announcement belongs to exactly one offered Recap year, never the Replay page.
 * Loading, failed requests and closing without ever resolving do not mark it viewed. */
internal object RecapBannerPolicy {
    fun visible(offeredYear:Int?, viewed:Boolean):Boolean = offeredYear!=null && !viewed
    fun compactVisible(offeredYear:Int?, viewed:Boolean):Boolean = offeredYear!=null && viewed
    fun markViewed(offeredYear:Int?, storyOpen:Boolean, resolved:Boolean, failed:Boolean):Int? =
        offeredYear?.takeIf{storyOpen && resolved && !failed}
    fun preferenceKey(year:Int):String = "recap_seen_"+year
}

package app.wavefold.player.ui.player

import app.wavefold.player.ui.graphics.ColorUtils
import kotlin.math.abs

private fun rgb(v: Long): Int = v.toInt()
private fun hue(c: Int?) = FloatArray(3).also { ColorUtils.colorToHSL(checkNotNull(c), it) }[0]
private fun near(actual: Float, expected: Float) {
    val d = abs(actual - expected)
    check(minOf(d, 360-d) < 16) { "Expected hue $expected, got $actual" }
}
fun main() {
    val blue = rgb(0xff184bbb)
    val pink = rgb(0xffbc367f)
    val red = rgb(0xffc82528)
    val yellow = rgb(0xffffed00)
    check(coverThemeAccent(intArrayOf()) == null)
    check(coverThemeAccent(IntArray(1024) { rgb(0xff000000) or ((it % 256) * 0x10101) }) == null)
    check(coverThemeAccent(IntArray(1024) { if (it < 1020) 0xff777777.toInt() else red }) == null)
    near(hue(coverThemeAccent(IntArray(1024) { blue })), hue(blue))
    near(hue(coverThemeAccent(IntArray(1024) { pink })), hue(pink))
    near(hue(coverThemeAccent(IntArray(1024) { if (it < 896) blue else yellow })), hue(blue))
    near(hue(coverThemeAccent(IntArray(1024) { if (it % 2 == 0) red else 0xffbf2537.toInt() })), 0f)
    near(hue(coverThemeAccent(IntArray(1024) { if (it < 768) 0xff101010.toInt() else pink })), hue(pink))
    check(coverThemeAccent(IntArray(1024) { blue }) == coverThemeAccent(IntArray(1024) { blue }))
    println("9 cover accent checks passed (actual runtime seed selector)")
}

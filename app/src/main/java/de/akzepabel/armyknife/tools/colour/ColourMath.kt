package de.akzepabel.armyknife.tools.colour

import kotlin.math.*

/** Components use degrees for hue and fractions for saturation, value, lightness and ink. */
data class Hsv(val h: Double, val s: Double, val v: Double)
data class Hsl(val h: Double, val s: Double, val l: Double)
data class Cmyk(val c: Double, val m: Double, val y: Double, val k: Double)
data class Lab(val l: Double, val a: Double, val b: Double)

private val HEX_DIGITS = Regex("(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})")
private val RGB_TEXT = Regex("rgb\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*\\)", RegexOption.IGNORE_CASE)

data class Rgb(val r: Int, val g: Int, val b: Int) {
    init { require(r in 0..255 && g in 0..255 && b in 0..255) }
    val hex: String get() = "#%02X%02X%02X".format(r, g, b)
    fun hsv(): Hsv {
        val x = listOf(r, g, b).map { it / 255.0 }
        val hi = x.max(); val lo = x.min(); val d = hi - lo
        val h = when { d == 0.0 -> 0.0; hi == x[0] -> ((x[1] - x[2]) / d + 6) % 6; hi == x[1] -> (x[2] - x[0]) / d + 2; else -> (x[0] - x[1]) / d + 4 }
        return Hsv(h * 60, if (hi == 0.0) 0.0 else d / hi, hi)
    }
    fun hsl(): Hsl {
        val hi = maxOf(r, g, b) / 255.0; val lo = minOf(r, g, b) / 255.0
        val l = (hi + lo) / 2; val d = hi - lo
        return Hsl(hsv().h, if (d == 0.0) 0.0 else (d / (1 - abs(2 * l - 1))).coerceIn(0.0, 1.0), l)
    }
    fun cmyk(): Cmyk {
        val k = 1 - maxOf(r, g, b) / 255.0
        return if (k == 1.0) Cmyk(0.0, 0.0, 0.0, 1.0) else Cmyk((1 - r / 255.0 - k) / (1 - k), (1 - g / 255.0 - k) / (1 - k), (1 - b / 255.0 - k) / (1 - k), k)
    }
    fun lab(): Lab {
        fun linear(n: Int): Double { val v = n / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
        val red = linear(r); val green = linear(g); val blue = linear(b)
        val x = (red * .4124564 + green * .3575761 + blue * .1804375) / .95047
        val y = red * .2126729 + green * .7151522 + blue * .0721750
        val z = (red * .0193339 + green * .1191920 + blue * .9503041) / 1.08883
        fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (841.0 / 108) * t + 4.0 / 29
        return Lab(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
    }
    companion object {
        fun fromHex(text: String): Rgb? {
            val s = text.trim().removePrefix("#")
            if (!HEX_DIGITS.matches(s)) return null
            val full = if (s.length == 3) s.map { "$it$it" }.joinToString("") else s
            return Rgb(full.substring(0, 2).toInt(16), full.substring(2, 4).toInt(16), full.substring(4, 6).toInt(16))
        }
        fun fromHsv(v: Hsv): Rgb {
            require(v.h in 0.0..360.0 && v.s in 0.0..1.0 && v.v in 0.0..1.0)
            val c = v.v * v.s; val x = c * (1 - abs((v.h / 60) % 2 - 1)); val m = v.v - c
            val (r, g, b) = when ((v.h / 60).toInt() % 6) { 0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x); 3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x) }
            return fromUnit(r + m, g + m, b + m)
        }
        fun fromHsl(v: Hsl): Rgb {
            require(v.h in 0.0..360.0 && v.s in 0.0..1.0 && v.l in 0.0..1.0)
            val c = (1 - abs(2 * v.l - 1)) * v.s
            return fromHsv(Hsv(v.h, if (v.l + c / 2 == 0.0) 0.0 else (c / (v.l + c / 2)).coerceIn(0.0, 1.0), (v.l + c / 2).coerceIn(0.0, 1.0)))
        }
        fun fromCmyk(v: Cmyk): Rgb {
            require(listOf(v.c, v.m, v.y, v.k).all { it in 0.0..1.0 })
            return fromUnit((1 - v.c) * (1 - v.k), (1 - v.m) * (1 - v.k), (1 - v.y) * (1 - v.k))
        }
        fun fromLab(v: Lab): Rgb {
            val fy = (v.l + 16) / 116; val fx = fy + v.a / 500; val fz = fy - v.b / 200
            fun inv(t: Double) = if (t > 6.0 / 29) t * t * t else (t - 4.0 / 29) * 108 / 841
            val x = inv(fx) * .95047; val y = inv(fy); val z = inv(fz) * 1.08883
            fun gamma(t: Double) = if (t <= .0031308) 12.92 * t else 1.055 * t.pow(1 / 2.4) - .055
            return fromUnit(gamma(3.2404542*x - 1.5371385*y - .4985314*z), gamma(-.9692660*x + 1.8760108*y + .0415560*z), gamma(.0556434*x - .2040259*y + 1.0572252*z))
        }
        private fun fromUnit(r: Double, g: Double, b: Double) = Rgb((r * 255).roundToInt().coerceIn(0, 255), (g * 255).roundToInt().coerceIn(0, 255), (b * 255).roundToInt().coerceIn(0, 255))
        fun parseSearch(text: String): Rgb? {
            val s = text.trim()
            if (s.startsWith("#")) return fromHex(s)
            val m = RGB_TEXT.matchEntire(s) ?: return null
            return runCatching { Rgb(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }
        fun parseTyped(format: String, parts: List<String>): Rgb? = runCatching {
            fun num(i: Int) = parts[i].replace(',', '.').trim().toDouble()
            fun pc(i: Int): Double { val n = num(i); require(n in 0.0..100.0); return n / 100 }
            fun hue(): Double { val n = num(0); require(n in 0.0..360.0); return n }
            when (format.lowercase()) {
                "hex" -> fromHex(parts[0].let { if (it.startsWith('#')) it else "#$it" })
                "rgb" -> (0..2).map { i -> num(i).also { require(it % 1 == 0.0 && it in 0.0..255.0) }.toInt() }.let { Rgb(it[0], it[1], it[2]) }
                "hsl" -> fromHsl(Hsl(hue(), pc(1), pc(2)))
                "cmyk" -> fromCmyk(Cmyk(pc(0), pc(1), pc(2), pc(3)))
                else -> null
            }
        }.getOrNull()
    }
}

/** Scales each channel in linear sRGB so that the reference turns neutral at its own luminance: brightness stays. */
class WhiteBalance private constructor(private val gains: DoubleArray, private val red: IntArray, private val green: IntArray, private val blue: IntArray) {
    /** Red, green and blue factors for a live preview, which can only scale encoded values: close to [apply], not equal. */
    val screenGains: List<Float> get() = gains.map { it.pow(1 / 2.2).toFloat() }
    fun apply(rgb: Rgb) = Rgb(red[rgb.r], green[rgb.g], blue[rgb.b])
    /** Corrects ARGB pixels in place and leaves alpha alone. */
    fun apply(pixels: IntArray) {
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = (p and 0xFF000000.toInt()) or (red[p shr 16 and 255] shl 16) or (green[p shr 8 and 255] shl 8) or blue[p and 255]
        }
    }
    companion object {
        /** Past this a reference is a coloured surface, not white under coloured light. */
        private const val MAX_GAIN = 8.0
        private const val MIN_LUMINANCE = .01
        private fun linear(n: Int): Double { val v = n / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
        private fun encoded(t: Double): Int = (255 * (if (t <= .0031308) 12.92 * t else 1.055 * t.pow(1 / 2.4) - .055)).roundToInt().coerceIn(0, 255)
        private fun table(gain: Double) = IntArray(256) { encoded(linear(it) * gain) }
        /** Null when the reference is too dark or too colourful to stand for white. */
        fun from(reference: Rgb): WhiteBalance? {
            val r = linear(reference.r); val g = linear(reference.g); val b = linear(reference.b)
            val luminance = .2126729 * r + .7151522 * g + .0721750 * b
            if (luminance < MIN_LUMINANCE || minOf(r, g, b) * MAX_GAIN < luminance) return null
            return WhiteBalance(doubleArrayOf(luminance / r, luminance / g, luminance / b), table(luminance / r), table(luminance / g), table(luminance / b))
        }
    }
}

/** Sharma, Wu and Dalal's CIEDE2000, with kL = kC = kH = 1. */
fun ciede2000(a: Lab, b: Lab): Double {
    val c1 = hypot(a.a, a.b); val c2 = hypot(b.a, b.b); val cm = (c1 + c2) / 2
    val cm7 = cm.pow(7); val g = .5 * (1 - sqrt(cm7 / (cm7 + 25.0.pow(7))))
    val aa = a.a * (1 + g); val ba = b.a * (1 + g)
    val ac = hypot(aa, a.b); val bc = hypot(ba, b.b)
    fun hue(y: Double, x: Double) = (Math.toDegrees(atan2(y, x)) + 360) % 360
    val ah = hue(a.b, aa); val bh = hue(b.b, ba)
    val dl = b.l - a.l; val dc = bc - ac
    var dh = if (ac * bc == 0.0) 0.0 else bh - ah
    if (dh > 180) dh -= 360 else if (dh < -180) dh += 360
    val dH = 2 * sqrt(ac * bc) * sin(Math.toRadians(dh / 2))
    val lm = (a.l + b.l) / 2; val cc = (ac + bc) / 2
    val hm = when { ac * bc == 0.0 -> ah + bh; abs(ah - bh) <= 180 -> (ah + bh) / 2; ah + bh < 360 -> (ah + bh + 360) / 2; else -> (ah + bh - 360) / 2 }
    fun cosd(v: Double) = cos(Math.toRadians(v))
    val t = 1 - .17*cosd(hm - 30) + .24*cosd(2*hm) + .32*cosd(3*hm + 6) - .2*cosd(4*hm - 63)
    val rc = 2 * sqrt(cc.pow(7) / (cc.pow(7) + 25.0.pow(7)))
    val rt = -sin(Math.toRadians(60 * exp(-((hm - 275) / 25).pow(2)))) * rc
    val l2 = (lm - 50).pow(2); val sl = 1 + .015*l2 / sqrt(20 + l2)
    val sc = 1 + .045*cc; val sh = 1 + .015*cc*t
    return sqrt((dl/sl).pow(2) + (dc/sc).pow(2) + (dH/sh).pow(2) + rt*(dc/sc)*(dH/sh))
}

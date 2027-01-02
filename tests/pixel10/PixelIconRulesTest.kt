package app.lawnchair.icons

import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import javax.imageio.ImageIO

/** verify.py supplies an independent list of (package, fixture resource ID, PNG) triples. */
fun main(args: Array<String>) {
    val expected = args.toList().chunked(3)
    check(expected.size == 21 && pixelIconRules.keys == expected.map { it.first() }.toSet())
    val revisions = mutableSetOf<String>()
    for ((pkg, id, path) in expected) {
        val rule = pixelIconRules.getValue(pkg)
        check(rule.drawableId == id.toInt()) { "Wrong icon for $pkg" }
        check(pixelIconRules["$pkg.beta"] == null && pixelIconCacheSuffix("$pkg.beta").isEmpty())
        val png = File(path)
        val digest = MessageDigest.getInstance("SHA-256").digest(png.readBytes())
        val revision = HexFormat.of().formatHex(digest, 0, 8)
        revisions.add(revision)
        val (scale, shift) = when (pkg) {
            "deepal.com.cn.app" -> 112 to 1
            "com.kanlixiang.android" -> 110 to 3
            "com.xiaomi.smarthome" -> 105 to 0
            "cn.samsclub.app" -> 103 to 0
            "org.telegram.messenger", "org.telegram.messenger.web" -> 104 to -1
            "com.eg.android.AlipayGphone" -> 114 to 0
            else -> 100 to 0
        }
        check(rule.scalePercent == scale && rule.offsetYPercent == shift)
        val expectedSuffix = when (pkg) {
            "com.eg.android.AlipayGphone",
            "org.telegram.messenger", "org.telegram.messenger.web", "com.autonavi.minimap", "com.google.android.youtube",
            "com.MobileTicket", "com.chinarailway.globalticketing", "deepal.com.cn.app",
            "com.tencent.weread", "com.spotify.music", "notion.id",
            "com.tencent.mobileqq", "com.openai.chatgpt", "com.taobao.taobao", "com.google.earth" -> ":bundled"
            else -> ""
        }
        check(pixelIconCacheSuffix(pkg) == "|px3:$revision:${rule.edgeRgb}:$scale:$shift$expectedSuffix") {
            "Stale artwork revision for $pkg, expected $revision"
        }
        val image = ImageIO.read(png)
        check(image.width == 384 && image.height == 384) { "Wrong dimensions for $pkg" }
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        check(pixels.all { it ushr 24 == 255 }) { "Transparent pixels in $pkg" }
        check(pixels.any { it != pixels[0] }) { "Blank artwork for $pkg" }
        fun rgb(x: Int, y: Int) = pixels[y * image.width + x] and 0xffffff
        when (pkg) {
            "org.telegram.messenger" -> {
                // Aqua runs blue to green along the bottom-left to top-right diagonal.
                check(rgb(0, 383) == 0x137BE5 && rgb(383, 0) == 0x00DC6C)
                check(rgb(96, 192) == 0xFFFFFF && rgb(192, 192) == 0x02A3CC)
            }
            "com.autonavi.minimap" -> {
                check(rgb(96, 96) == 0xC9F39E && rgb(288, 288) == 0x7CDEFB)
                check(rgb(96, 288) == 0xEBEFF1 && rgb(192, 96) == 0xFFFFFF)
                check(rgb(96, 192) == 0x0087FC && rgb(192, 192) == 0x004FDE)
                // The inset arrow tip leaves the old upper-right footprint clear.
                check(rgb(305, 75) == 0x0087FC && rgb(319, 59) == 0xEBEFF1)
            }
            "com.tencent.weread" -> {
                // The book is a continuous white base, including the corners below the notch.
                check((324 until 384).all { y -> (0 until 384).all { x -> rgb(x, y) == 0xFFFFFF } })
                check(rgb(0, 294) == 0xFFFFFF && rgb(383, 294) == 0xFFFFFF && rgb(192, 310) < 0x400000)
                check(rgb(288, 193) > 0xF00000 && rgb(272, 193) < 0x400000 && rgb(306, 193) < 0x400000)
            }
            "com.MobileTicket" -> {
                check(rgb(192, 96) == 0xD94F4F && rgb(192, 192) == 0xD94F4F)
                check(rgb(192, 310) == 0xD94F4F)
            }
            "com.spotify.music" -> {
                check(pixels.indices.all { i ->
                    (i % 384 in 64..321 && i / 384 in 110..275) || (pixels[i] and 0xffffff) == 0x41BF71
                })
                check((1..383).count { y -> rgb(192, y - 1) != 0 && rgb(192, y) == 0 } == 3)
            }
            "notion.id" -> {
                check(rgb(192, 192) == 0x0B0B0B)
                // Both serifs reach the enlarged, centered footprint at the reference size.
                check(rgb(87, 116) == 0x0B0B0B && rgb(296, 116) == 0x0B0B0B)
                check(rgb(130, 104) == 0x0B0B0B && rgb(130, 279) == 0x0B0B0B)
                // There is no page curl or outline outside the N.
                check(pixels.indices.all { i ->
                    val color = pixels[i]
                    (i % 384 in 85..298 && i / 384 in 102..281) ||
                        ((color ushr 16 and 255) in 249..252 && (color ushr 8 and 255) in 244..248 &&
                            (color and 255) in 238..243)
                })
            }
            "com.google.android.youtube" -> {
                // Variant A uses a full red tile, a 73.6% white screen and a 25% red play glyph.
                val red = 0xFF0808
                for (y in 0..383) {
                    for (x in 0..383) {
                        if (x !in 50..333 || y !in 93..290) check(rgb(x, y) == red)
                    }
                }
                val white = (0..383).filter { rgb(it, 192) == 0xFFFFFF }
                check(white.last() - white.first() + 1 in 280..284)
                check((white.first()..white.last()).count { rgb(it, 192) == red } in 92..96)
                check(rgb(192, 96) == 0xFFFFFF && rgb(192, 192) == red)
            }
            "com.google.earth", "deepal.com.cn.app", "com.tencent.mobileqq" -> {
                // A white badge in the artwork itself survives the launcher mask.
                for (i in pixels.indices) {
                    val x = i % 384
                    val y = i / 384
                    if (x in 12..371 && y in 12..371) continue
                    check((pixels[i] ushr 16 and 255) < 230) { "Pale outer ring in $pkg" }
                }
                if (pkg == "deepal.com.cn.app") {
                    val mark = pixels.indices.filter { (pixels[it] ushr 16 and 255) > 128 }
                    check(mark.maxOf { it % 384 } - mark.minOf { it % 384 } + 1 in 162..168)
                    check(mark.maxOf { it / 384 } - mark.minOf { it / 384 } + 1 in 204..210)
                }
                if (pkg == "com.google.earth") {
                    // The center line crosses four broad bands of progressively darker blue.
                    val bandGreens = listOf(0, 96, 192, 370).map { rgb(192, it) ushr 8 and 255 }
                    check(bandGreens.zipWithNext().all { (a, b) -> a - b > 30 })
                }
            }
            "com.taobao.taobao", "com.openai.chatgpt", "com.eg.android.AlipayGphone" -> {
                val ink = pixels.indices.filter { pixels[it] != pixels[0] }
                val width = ink.maxOf { it % 384 } - ink.minOf { it % 384 } + 1
                val height = ink.maxOf { it / 384 } - ink.minOf { it / 384 } + 1
                check(width * rule.scalePercent / 384 in 73..77) { "Logo width in $pkg" }
                check(height * rule.scalePercent / 384 in 57..76) { "Logo height in $pkg" }
                check(kotlin.math.abs(ink.maxOf { it % 384 } + ink.minOf { it % 384 } - 383) <= 6)
                check(kotlin.math.abs(ink.maxOf { it / 384 } + ink.minOf { it / 384 } - 383) <= 6)
            }
        }
        // Odd-sized viewports can expose the bottom and right edges. Match their midpoint mean.
        val bottom = image.getRGB(image.width / 2, image.height - 1)
        val right = image.getRGB(image.width - 1, image.height / 2)
        for (shift in 0..16 step 8) {
            val average = ((bottom ushr shift and 255) + (right ushr shift and 255)) / 2
            check(rule.edgeRgb ushr shift and 255 == average) { "Stale edge color for $pkg" }
        }
    }
    check(revisions.size == 19)
    check(pixelIconRules["org.telegram.messenger"] === pixelIconRules["org.telegram.messenger.web"])
    check(pixelIconRules["com.MobileTicket"] === pixelIconRules["com.chinarailway.globalticketing"])
    check(pixelIconRules["com.mobileticket"] == null && pixelIconCacheSuffix(null).isEmpty())
    check(PixelIconRule(1, 0, "same").cacheSuffix == PixelIconRule(2, 0, "same").cacheSuffix)
    check(PixelIconRule(1, 0, "same").cacheSuffix != PixelIconRule(1, 1, "same").cacheSuffix)
    check(PixelIconRule(1, 0, "same").cacheSuffix != PixelIconRule(1, 0, "same", 108).cacheSuffix)
    check(PixelIconRule(1, 0, "same", 108).cacheSuffix != PixelIconRule(1, 0, "same", 108, offsetYPercent = 1).cacheSuffix)
    check(PixelIconRule(1, 0, "same").cacheSuffix != PixelIconRule(1, 0, "same", preferBundled = true).cacheSuffix)
    println("PASS: ${expected.size} exact packages, ${revisions.size} opaque V3 PNGs, matching edges and per-image cache revisions")
}

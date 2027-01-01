package app.lawnchair.icons

import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import javax.imageio.ImageIO

/** verify.py supplies an independent list of (package, fixture resource ID, PNG) triples. */
fun main(args: Array<String>) {
    val expected = args.toList().chunked(3)
    check(expected.size == 18 && pixelIconRules.keys == expected.map { it.first() }.toSet())
    val revisions = mutableSetOf<String>()
    for ((pkg, id, path) in expected) {
        val rule = pixelIconRules.getValue(pkg)
        check(rule.drawableId == id.toInt()) { "Wrong icon for $pkg" }
        check(pixelIconRules["$pkg.beta"] == null && pixelIconCacheSuffix("$pkg.beta").isEmpty())
        val png = File(path)
        val digest = MessageDigest.getInstance("SHA-256").digest(png.readBytes())
        val revision = HexFormat.of().formatHex(digest, 0, 8)
        revisions.add(revision)
        val expectedSuffix = when (pkg) {
            "com.eg.android.AlipayGphone" -> ":p114"
            "com.MobileTicket", "com.chinarailway.globalticketing", "deepal.com.cn.app",
            "com.tencent.mobileqq", "com.openai.chatgpt", "com.taobao.taobao", "com.google.earth" -> ":p100"
            else -> ""
        }
        check(pixelIconCacheSuffix(pkg) == "|px3:$revision:${rule.edgeRgb}$expectedSuffix") {
            "Stale artwork revision for $pkg, expected $revision"
        }
        val image = ImageIO.read(png)
        check(image.width == 384 && image.height == 384) { "Wrong dimensions for $pkg" }
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        check(pixels.all { it ushr 24 == 255 }) { "Transparent pixels in $pkg" }
        check(pixels.any { it != pixels[0] }) { "Blank artwork for $pkg" }
        when (pkg) {
            "com.google.earth", "deepal.com.cn.app", "com.tencent.mobileqq" -> {
                // A white badge in the artwork itself survives the launcher mask.
                for (i in pixels.indices) {
                    val x = i % 384
                    val y = i / 384
                    if (x in 12..371 && y in 12..371) continue
                    check((pixels[i] ushr 16 and 255) < 230) { "Pale outer ring in $pkg" }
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
    check(revisions.size == 16)
    check(pixelIconRules["org.telegram.messenger"] === pixelIconRules["org.telegram.messenger.web"])
    check(pixelIconRules["com.MobileTicket"] === pixelIconRules["com.chinarailway.globalticketing"])
    check(pixelIconRules["com.mobileticket"] == null && pixelIconCacheSuffix(null).isEmpty())
    check(PixelIconRule(1, 0, "same").cacheSuffix == PixelIconRule(2, 0, "same").cacheSuffix)
    check(PixelIconRule(1, 0, "same").cacheSuffix != PixelIconRule(1, 1, "same").cacheSuffix)
    println("PASS: 18 exact packages, 16 opaque V3 PNGs, matching edges and per-image cache revisions")
}

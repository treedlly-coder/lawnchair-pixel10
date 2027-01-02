package app.lawnchair.icons

import androidx.annotation.DrawableRes
import com.android.launcher3.R
import java.util.concurrent.atomic.AtomicLong

/** The revision is the first 16 hex digits of the bundled PNG's SHA-256, checked offline. */
internal class PixelIconRule(
    @DrawableRes val drawableId: Int,
    val edgeRgb: Int,
    revision: String,
    val scalePercent: Int = 100,
    val preferBundled: Boolean = false,
    val offsetYPercent: Int = 0,
) {
    // A render failure invalidates only writes in progress for this artwork. The next load
    // can retry immediately, even if the earlier request came from a different thread.
    val loadFailures = AtomicLong()

    // Resource IDs are reassigned between builds. Only the affected artwork should expire.
    // Global packs may supply some packages. Include geometry even when the bundled
    // art is only a fallback, so an upgrade never reuses an older framing.
    val cacheSuffix = "|px3:$revision:$edgeRgb:$scalePercent:$offsetYPercent" +
        if (preferBundled) ":bundled" else ""
}

private val rail = PixelIconRule(R.drawable.p10_v3_rail, 0x01A7F7, "de65f5665c9a480e", preferBundled = true)
private val telegram = PixelIconRule(R.drawable.p10_v3_telegram, 0x06A7BA, "18d0c934b8763aac", scalePercent = 104, preferBundled = true, offsetYPercent = -1)

// Apply measured corrections to the few narrow / light marks, not to full-bleed
// illustrations or the already sized Notion artwork. Values are percentages of the
// visible tile. Leave the One UI silhouette, original aspect ratio and tap target intact.
// Case-sensitive package matching only. Regional variants share artwork.
internal val pixelIconRules = mapOf(
    "com.autonavi.minimap" to PixelIconRule(R.drawable.p10_v3_amap, 0xF5F7F8, "b39123ab161635a8", preferBundled = true),
    "com.google.android.youtube" to PixelIconRule(R.drawable.p10_v3_youtube, 0xFF0808, "111cfbf7060a401f", preferBundled = true),
    "com.taobao.taobao" to PixelIconRule(R.drawable.p10_v3_taobao, 0xFF5300, "b4f38181bc4a03c7", preferBundled = true),
    "com.openai.chatgpt" to PixelIconRule(R.drawable.p10_v3_chatgpt, 0xFFFFFF, "8156bf7fc803aa33", preferBundled = true),
    "com.tencent.mobileqq" to PixelIconRule(R.drawable.p10_v3_qq, 0x18A7F0, "a9e7d574a76a897d", preferBundled = true),
    "deepal.com.cn.app" to PixelIconRule(R.drawable.p10_v3_deepal, 0x22282F, "7e74e9076dfbe930", scalePercent = 112, preferBundled = true, offsetYPercent = 1),
    "com.google.earth" to PixelIconRule(R.drawable.p10_v3_earth, 0x447DE6, "6b51b1785a8c510a", preferBundled = true),
    "com.eg.android.AlipayGphone" to PixelIconRule(R.drawable.p10_v3_alipay, 0x1677FF, "49c1860de17235b7", scalePercent = 114, preferBundled = true),
    "com.kanlixiang.android" to PixelIconRule(R.drawable.p10_v3_ideal, 0x171717, "84f88b2c0b5b1d70", scalePercent = 110, offsetYPercent = 3),
    "cn.samsclub.app" to PixelIconRule(R.drawable.p10_v3_sams, 0x002E7E, "91ac8e008b94bec4", scalePercent = 103),
    "com.MobileTicket" to rail,
    "com.chinarailway.globalticketing" to rail,
    "com.chinamworld.bocmbci" to PixelIconRule(R.drawable.p10_v3_boc, 0xFDF9F3, "03ff3e91d2661587"),
    "com.icbc" to PixelIconRule(R.drawable.p10_v3_icbc, 0xBB0E14, "0204e27c26a9ae9a"),
    "notion.id" to PixelIconRule(R.drawable.p10_v3_notion, 0xF9F4EE, "067c7819edb77219", preferBundled = true),
    "com.spotify.music" to PixelIconRule(R.drawable.p10_v3_spotify, 0x41BF71, "18475c893acf2fbf", preferBundled = true),
    "org.telegram.messenger" to telegram,
    "org.telegram.messenger.web" to telegram,
    "com.valvesoftware.android.steam.community" to PixelIconRule(R.drawable.p10_v3_steam, 0x135F91, "923430b1665627d4"),
    "com.tencent.weread" to PixelIconRule(R.drawable.p10_v3_weread, 0x83CFFE, "8db98991d9a5246e", preferBundled = true),
    "com.xiaomi.smarthome" to PixelIconRule(R.drawable.p10_v3_mi, 0x19CA8B, "722b13a1c65413a1", scalePercent = 105),
)

internal fun pixelIconCacheSuffix(packageName: String?): String = pixelIconRules[packageName]?.cacheSuffix.orEmpty()

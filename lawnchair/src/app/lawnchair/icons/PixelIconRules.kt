package app.lawnchair.icons

import androidx.annotation.DrawableRes
import com.android.launcher3.R

/** The revision is the first 16 hex digits of the bundled PNG's SHA-256, checked offline. */
internal class PixelIconRule(
    @DrawableRes val drawableId: Int,
    val edgeRgb: Int,
    revision: String,
) {
    // Resource IDs are reassigned between builds. Only the affected artwork should expire.
    val cacheSuffix = "|px3:$revision:$edgeRgb"
}

private val telegram = PixelIconRule(R.drawable.p10_v3_telegram, 0x2B9ED7, "a1088fcc3b490f93")

// Case-sensitive package matching only. Both official Telegram distributions share one image.
internal val pixelIconRules = mapOf(
    "com.eg.android.AlipayGphone" to PixelIconRule(R.drawable.p10_v3_alipay, 0x1677FF, "49c1860de17235b7"),
    "com.kanlixiang.android" to PixelIconRule(R.drawable.p10_v3_ideal, 0x171717, "84f88b2c0b5b1d70"),
    "cn.samsclub.app" to PixelIconRule(R.drawable.p10_v3_sams, 0x002E7E, "91ac8e008b94bec4"),
    "com.MobileTicket" to PixelIconRule(R.drawable.p10_v3_rail, 0x01A7F7, "29fbe3a4cefc6fdf"),
    "com.chinamworld.bocmbci" to PixelIconRule(R.drawable.p10_v3_boc, 0xFDF9F3, "03ff3e91d2661587"),
    "com.icbc" to PixelIconRule(R.drawable.p10_v3_icbc, 0xBB0E14, "0204e27c26a9ae9a"),
    "com.spotify.music" to PixelIconRule(R.drawable.p10_v3_spotify, 0x1ED760, "28a2f5c7d04daaa9"),
    "org.telegram.messenger" to telegram,
    "org.telegram.messenger.web" to telegram,
    "com.valvesoftware.android.steam.community" to PixelIconRule(R.drawable.p10_v3_steam, 0x135F91, "923430b1665627d4"),
    "com.tencent.weread" to PixelIconRule(R.drawable.p10_v3_weread, 0x91CFFE, "67e6d31d3b01ac4a"),
    "com.xiaomi.smarthome" to PixelIconRule(R.drawable.p10_v3_mi, 0x19CA8B, "722b13a1c65413a1"),
)

internal fun pixelIconCacheSuffix(packageName: String?): String = pixelIconRules[packageName]?.cacheSuffix.orEmpty()

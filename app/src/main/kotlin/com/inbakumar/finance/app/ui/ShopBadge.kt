package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.data.TransactionEntity

/** UI2 (0.17.0): Don's own shop pictures, by shop name in lower case. Kept only on his phone. */
val LocalShopPictures = staticCompositionLocalOf<Map<String, ImageBitmap>> { emptyMap() }

/** The shop's name a picture is kept under, or null when the spend has no shop name. */
fun shopPictureKey(t: TransactionEntity): String? =
    com.inbakumar.finance.core.names.ShopName.clean(t.merchant)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

/** The first letter or digit of a shop's name, for its badge. */
internal fun shopLetter(name: String): String? {
    val first = name.trim().firstOrNull { it.isLetterOrDigit() } ?: return null
    return first.uppercaseChar().toString()
}

/**
 * The tile at the start of a transaction row (UI2): Don's own picture for the shop, else the shop's
 * first letter on a soft tile of a steady colour, else the category's icon. No shop logos are used.
 */
@Composable
fun ShopBadge(t: TransactionEntity, size: Dp = 40.dp) {
    val key = shopPictureKey(t)
    val picture = key?.let { LocalShopPictures.current[it] }
    val shape = RoundedCornerShape(size * 0.3f)
    when {
        picture != null -> Image(
            picture, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
        key != null && shopLetter(key) != null -> {
            val colours = aagaaru.categories
            val color = colours[(key.hashCode() and Int.MAX_VALUE) % colours.size]
            Box(Modifier.size(size).background(color.copy(alpha = 0.18f), shape), contentAlignment = Alignment.Center) {
                Text(shopLetter(key)!!, color = color, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.42f).sp)
            }
        }
        else -> CategoryBadge(categoryName(t.category), size)
    }
}

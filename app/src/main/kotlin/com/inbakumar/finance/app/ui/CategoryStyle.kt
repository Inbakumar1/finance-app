package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Attractions
import androidx.compose.material.icons.rounded.CarRepair
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.core.insights.Insights

/*
 * Each category gets one colour and one icon, the same on every screen. The colour comes from the
 * category's name, so it never changes between imports; the icon from words in the name.
 */

/**
 * Each category's place in Don's category list (A to Z). Neighbouring categories then get
 * different colours, which a hash of the name can't promise. Set once for the whole app.
 */
val LocalCategoryOrder = staticCompositionLocalOf<Map<String, Int>> { emptyMap() }

/** Don's own icon and colour for a category, when he picked them (#79, #80). */
data class CategoryLook(val iconKey: String?, val colorIndex: Int?)

/** Each category's own look, by name. Set once for the whole app, like [LocalCategoryOrder]. */
val LocalCategoryLooks = staticCompositionLocalOf<Map<String, CategoryLook>> { emptyMap() }

/**
 * A stable colour for [category] from the 12-colour set: by its place in the category list, or
 * from its name when it isn't listed. "Other", "Misc" and "Uncategorised" are grey.
 */
@Composable
@ReadOnlyComposable
fun categoryColor(category: String): Color {
    val set = aagaaru.categories
    LocalCategoryLooks.current[category]?.colorIndex?.let { return set[Math.floorMod(it, set.size)] }
    val name = category.trim().lowercase()
    if (category == Insights.OTHER || name == "uncategorised" || name.startsWith("misc")) return set[GREY]
    val slot = LocalCategoryOrder.current[category]
        ?: Math.floorMod(name.fold(17) { h, c -> h * 131 + c.code * 7 + (h ushr 11) }, set.size - 1)
    // Grey is kept for "Other", so the other 11 colours take turns.
    return set[(slot % (set.size - 1)).let { if (it >= GREY) it + 1 else it }]
}

private const val GREY = 9

private val iconWords: List<Pair<List<String>, ImageVector>> = listOf(
    // Checked first, so these names don't fall into a broader word below.
    listOf("loan", "lent", "borrow", "khata") to Icons.Rounded.Handshake,
    listOf("household") to Icons.Rounded.Chair,
    listOf("maintenance", "society") to Icons.Rounded.Apartment,
    listOf("real estate", "plot", "land") to Icons.Rounded.Landscape,
    listOf("maid", "salary", "staff") to Icons.Rounded.Badge,
    listOf("meat", "chicken", "fish", "mutton") to Icons.Rounded.SetMeal,
    listOf("png", "lpg", "cylinder") to Icons.Rounded.LocalFireDepartment,
    listOf("family", "appa", "amma", "parents") to Icons.Rounded.FamilyRestroom,
    listOf("personal") to Icons.Rounded.Person,
    listOf("gadget", "electronic", "laptop") to Icons.Rounded.Devices,
    listOf("office", "work") to Icons.Rounded.Work,
    listOf("leisure", "outing", "hobby", "hobbies") to Icons.Rounded.Attractions,
    listOf("vehicle service", "car service", "bike service") to Icons.Rounded.CarRepair,
    listOf("subscription") to Icons.Rounded.Subscriptions,
    listOf("income", "refund", "cashback", "received") to Icons.Rounded.Savings,
    listOf("grocer", "vegetable", "fruit", "milk", "kirana", "supermarket") to Icons.Rounded.LocalGroceryStore,
    listOf("food", "restaurant", "dining", "eat", "swiggy", "zomato", "lunch", "dinner") to Icons.Rounded.Restaurant,
    listOf("coffee", "cafe", "tea", "snack") to Icons.Rounded.LocalCafe,
    listOf("fuel", "petrol", "diesel", "gas") to Icons.Rounded.LocalGasStation,
    listOf("health", "medic", "hospital", "doctor", "pharma") to Icons.Rounded.LocalHospital,
    listOf("educat", "school", "tuition", "course", "book") to Icons.Rounded.School,
    listOf("cloth", "apparel", "fashion", "acce") to Icons.Rounded.Checkroom,
    listOf("shop", "amazon", "flipkart") to Icons.Rounded.ShoppingBag,
    listOf("rent", "house", "home", "maintenance") to Icons.Rounded.Home,
    listOf("electric", "power", "utility", "water") to Icons.Rounded.Bolt,
    listOf("internet", "broadband", "wifi") to Icons.Rounded.Wifi,
    listOf("mobile", "phone", "recharge", "dth") to Icons.Rounded.PhoneAndroid,
    listOf("movie", "entertain", "ott", "stream", "netflix") to Icons.Rounded.Movie,
    listOf("travel", "flight", "trip", "hotel", "holiday") to Icons.Rounded.Flight,
    listOf("train", "metro", "bus") to Icons.Rounded.Train,
    listOf("car", "vehicle", "transport", "cab", "taxi", "uber", "ola", "auto") to Icons.Rounded.DirectionsCar,
    listOf("debt", "dept", "loan", "emi", "card", "credit") to Icons.Rounded.CreditCard,
    listOf("invest", "saving", "sip", "mutual", "stock", "gold") to Icons.Rounded.Savings,
    listOf("celebrat", "party", "festival", "function") to Icons.Rounded.Celebration,
    listOf("charity", "donat", "temple", "church", "mosque") to Icons.Rounded.VolunteerActivism,
    listOf("clean", "laundry") to Icons.Rounded.CleaningServices,
    listOf("print", "3d") to Icons.Rounded.Print,
    listOf("pet") to Icons.Rounded.Pets,
    listOf("salon", "beauty", "spa", "personal care", "grooming") to Icons.Rounded.Spa,
    listOf("gym", "fitness", "sport") to Icons.Rounded.FitnessCenter,
    listOf("gift") to Icons.Rounded.Redeem,
    listOf("kid", "child", "baby") to Icons.Rounded.ChildCare,
    listOf("repair", "service", "tool", "hardware") to Icons.Rounded.Build,
    listOf("bank", "fee", "charge", "tax", "insurance", "policy") to Icons.Rounded.AccountBalance,
    listOf("transfer", "cash", "atm", "upi") to Icons.Rounded.Payments,
    listOf("misc", "other", "multiple") to Icons.Rounded.MoreHoriz,
)

/**
 * The icons Don can pick for a category, by a short key that is saved with the category. Keys
 * stay the same between versions; the backup file's own icon names don't match any, so those
 * categories keep the icon picked from their name.
 */
val categoryIconChoices: List<Pair<String, ImageVector>> = listOf(
    "restaurant" to Icons.Rounded.Restaurant, "cafe" to Icons.Rounded.LocalCafe, "grocery" to Icons.Rounded.LocalGroceryStore,
    "meat" to Icons.Rounded.SetMeal, "shopping" to Icons.Rounded.ShoppingBag, "clothes" to Icons.Rounded.Checkroom,
    "fuel" to Icons.Rounded.LocalGasStation, "car" to Icons.Rounded.DirectionsCar, "car_repair" to Icons.Rounded.CarRepair,
    "train" to Icons.Rounded.Train, "flight" to Icons.Rounded.Flight, "home" to Icons.Rounded.Home,
    "apartment" to Icons.Rounded.Apartment, "furniture" to Icons.Rounded.Chair, "power" to Icons.Rounded.Bolt,
    "gas" to Icons.Rounded.LocalFireDepartment, "wifi" to Icons.Rounded.Wifi, "phone" to Icons.Rounded.PhoneAndroid,
    "devices" to Icons.Rounded.Devices, "movie" to Icons.Rounded.Movie, "subscription" to Icons.Rounded.Subscriptions,
    "fun" to Icons.Rounded.Attractions, "party" to Icons.Rounded.Celebration, "gift" to Icons.Rounded.Redeem,
    "health" to Icons.Rounded.LocalHospital, "fitness" to Icons.Rounded.FitnessCenter, "beauty" to Icons.Rounded.Spa,
    "school" to Icons.Rounded.School, "kids" to Icons.Rounded.ChildCare, "family" to Icons.Rounded.FamilyRestroom,
    "person" to Icons.Rounded.Person, "staff" to Icons.Rounded.Badge, "pets" to Icons.Rounded.Pets,
    "work" to Icons.Rounded.Work, "print" to Icons.Rounded.Print, "repair" to Icons.Rounded.Build,
    "cleaning" to Icons.Rounded.CleaningServices, "charity" to Icons.Rounded.VolunteerActivism, "bank" to Icons.Rounded.AccountBalance,
    "card" to Icons.Rounded.CreditCard, "loan" to Icons.Rounded.Handshake, "savings" to Icons.Rounded.Savings,
    "cash" to Icons.Rounded.Payments, "land" to Icons.Rounded.Landscape, "other" to Icons.Rounded.MoreHoriz,
    "category" to Icons.Rounded.Category,
)

/** The icon saved under [key], or null for no key or one this version doesn't know. */
fun iconForKey(key: String?): ImageVector? = key?.let { k -> categoryIconChoices.firstOrNull { it.first == k }?.second }

/** An icon for [category] from words in its name; a plain category shape when none match. */
fun categoryIcon(category: String): ImageVector {
    val name = category.lowercase()
    return iconWords.firstOrNull { (words, _) -> words.any { name.contains(it) } }?.second ?: Icons.Rounded.Category
}

/**
 * The category's icon on a rounded tile of its colour: one colourful set, the same on budgets,
 * transactions and the Add transaction screen.
 */
@Composable
fun CategoryBadge(category: String, size: Dp = 36.dp) {
    val color = categoryColor(category)
    Box(
        Modifier.size(size).background(color.copy(alpha = 0.18f), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        val icon = iconForKey(LocalCategoryLooks.current[category]?.iconKey) ?: categoryIcon(category)
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.56f))
    }
}

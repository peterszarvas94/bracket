package demo.hypermedia

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// HXML names the role; this renderer chooses the Material Symbol.
@Composable
fun Glyph(name: String, description: String? = null, size: Int = 24) {
    val resource = when (name) {
        "dashboard" -> R.drawable.ic_dashboard
        "calendar" -> R.drawable.ic_calendar_month
        "wallet" -> R.drawable.ic_account_balance_wallet
        "payouts" -> R.drawable.ic_payments
        "members" -> R.drawable.ic_group
        "coins" -> R.drawable.ic_toll
        "music" -> R.drawable.ic_music_note
        "back", "next" -> R.drawable.ic_arrow_back
        "vehicles" -> R.drawable.ic_car
        "menu" -> R.drawable.ic_menu
        "search" -> R.drawable.ic_search
        "add" -> R.drawable.ic_add
        "close" -> R.drawable.ic_close
        "filter" -> R.drawable.ic_filter_list
        "sort" -> R.drawable.ic_sort
        "summary" -> R.drawable.ic_functions
        "tick" -> R.drawable.ic_check
        "paid" -> R.drawable.ic_check_circle
        "partial" -> R.drawable.ic_contrast
        "pending" -> R.drawable.ic_radio_button_unchecked
        else -> return
    }
    Icon(painterResource(resource), description, Modifier.size(size.dp).rotate(if (name == "next") 180f else 0f))
}

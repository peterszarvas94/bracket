package dev.bracket.runtime

import android.content.Context
import android.text.format.DateFormat
import java.text.DecimalFormatSymbols

/** A snapshot for hosts that negotiate display preferences with their server. */
class DeviceFormats(context: Context) {
    enum class DateOrder { MonthFirst, DayFirst, YearFirst }

    val dateOrder = when (DateFormat.getDateFormatOrder(context).firstOrNull()) {
        'M' -> DateOrder.MonthFirst
        'd' -> DateOrder.DayFirst
        else -> DateOrder.YearFirst
    }
    val uses24HourClock = DateFormat.is24HourFormat(context)
    val groupingSeparator: String
    val decimalSeparator: String

    init {
        val symbols = DecimalFormatSymbols.getInstance(context.resources.configuration.locales[0])
        groupingSeparator = symbols.groupingSeparator.toString()
        decimalSeparator = symbols.decimalSeparator.toString()
    }
}

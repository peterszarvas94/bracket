import Foundation

/// A snapshot for hosts that negotiate display preferences with their server.
public struct DeviceFormats {
    public enum DateOrder { case monthFirst, dayFirst, yearFirst }
    public let dateOrder: DateOrder
    public let uses24HourClock: Bool
    public let groupingSeparator: String
    public let decimalSeparator: String

    public init(locale: Locale = .autoupdatingCurrent) {
        let date = DateFormatter.dateFormat(fromTemplate: "yMd", options: 0, locale: locale) ?? ""
        switch date.first(where: { "yMd".contains($0) }) {
        case "M": dateOrder = .monthFirst
        case "d": dateOrder = .dayFirst
        default: dateOrder = .yearFirst
        }
        let clock = DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: locale) ?? ""
        uses24HourClock = !clock.contains("h") && !clock.contains("K")
        groupingSeparator = locale.groupingSeparator ?? ""
        decimalSeparator = locale.decimalSeparator ?? "."
    }
}

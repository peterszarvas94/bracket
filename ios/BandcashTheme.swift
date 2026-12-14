import SwiftUI

// Keep the two demo hosts in sync with ui/style.css.
enum BandcashTheme {
    private static func color(_ light: Int, _ dark: Int) -> Color {
        Color(uiColor: UIColor { traits in
            let rgb = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat(rgb >> 16) / 255,
                           green: CGFloat(rgb >> 8 & 255) / 255,
                           blue: CGFloat(rgb & 255) / 255, alpha: 1)
        })
    }

    static let page = color(0xf9f9f9, 0x131313)
    static let surface = color(0xffffff, 0x1c1c1c)
    static let accent = color(0xc2410c, 0xffb86a)
    static let orange = Color(red: 1, green: 184 / 255, blue: 106 / 255)
    static let paid = color(0x147443, 0x81e3a9)
    static let partial = color(0x906114, 0xf9d679)
}

private struct PrimaryAction: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .environment(\.colorScheme, .light)
            .foregroundStyle(.black)
            .padding(.horizontal, 18)
            .frame(minHeight: 44)
            .background(BandcashTheme.orange, in: Capsule())
            .opacity(enabled ? (configuration.isPressed ? 0.8 : 1) : 0.5)
    }
}

extension View {
    func bandcashPage() -> some View {
        scrollContentBackground(.hidden)
            .background(BandcashTheme.page.ignoresSafeArea())
    }

    func bandcashPrimaryButton() -> some View {
        buttonStyle(PrimaryAction())
    }
}

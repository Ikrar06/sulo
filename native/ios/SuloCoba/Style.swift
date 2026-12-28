import Shared
import SwiftUI
import UIKit

private func color(_ hex: UInt32, _ alpha: CGFloat = 1) -> UIColor {
    UIColor(
        red: CGFloat((hex >> 16) & 0xFF) / 255,
        green: CGFloat((hex >> 8) & 0xFF) / 255,
        blue: CGFloat(hex & 0xFF) / 255,
        alpha: alpha
    )
}

private func pair(_ light: UIColor, _ dark: UIColor) -> Color {
    Color(UIColor { $0.userInterfaceStyle == .dark ? dark : light })
}

private func pair(_ light: UInt32, _ dark: UInt32) -> Color { pair(color(light), color(dark)) }

/// Read from the Figma frames "Daftar tugas" and "Rincian tugas"; Theme.kt holds the same values.
enum Palette {
    static let page = pair(0xFFFFFF, 0x101B33)
    static let card = pair(0xEDF2F9, 0x1C2A48)
    static let text = pair(0x0F2547, 0xF1F5FE)
    static let muted = pair(0x54698C, 0xA9B8D6)
    static let body = pair(0x33496E, 0xC9D6EE)
    static let late = pair(0xC4232C, 0xFF9A9A)
    static let soon = pair(0xB93A08, 0xFFB27D)
    static let ring = pair(0x9DB2D2, 0x6F84AD)
    static let ringFill = pair(color(0xFFFFFF, 0), color(0xFFFFFF, 0.14))
    static let tabs = pair(color(0xFFFFFF, 0.94), color(0x1B2948, 0.94))
    static let tabsLine = pair(color(0x0F2547, 0.10), color(0xFFFFFF, 0.10))
    static let glass = pair(color(0xFFFFFF, 0.46), color(0xFFFFFF, 0.14))
    static let chosen = pair(0x0F2547, 0xF1F5FE)
    static let onChosen = pair(0xFFFFFF, 0x101B33)
    /// Figma has #101B33 in the dark too, which cannot be seen on a page of the same colour.
    static let toast = pair(0x101B33, 0x1B2948)
    static let toastLine = pair(0x101B33, 0x3A4C73)
    static let field = pair(0xFFFFFF, 0x24345A)
    static let bone = pair(0xE6EDF6, 0x23314F)
    static let boneLight = pair(0xF5F8FC, 0x33446A)
    static let boneSky = pair(color(0xFFFFFF, 0.42), color(0xFFFFFF, 0.14))
    static let boneSkyLight = pair(color(0xFFFFFF, 0.80), color(0xFFFFFF, 0.28))
    static let pill = pair(0xFFFFFF, 0x33446A)
    static let sheet = pair(0xFFFFFF, 0x1A2744)
    static let sheetCard = pair(0xEDF2F9, 0x26365A)
    static let input = pair(0xEFF5FD, 0x26365A)
    static let grab = pair(0xCBD6E6, 0x4A5A7C)
    /// The chosen task when files are shared to Sulo.
    static let rowChosen = pair(0xE9F2FE, 0x1C3052)
    static let radio = pair(0x2467D8, 0x6FA5FF)
    static let tick = pair(0x2467D8, 0x2F74EC)
    static let link = pair(0x2061CB, 0x8DB8FF)
    static let onTime = pair(0x0B6B40, 0x8DE4BB)
    static let received = pair(0x0E8450, 0x6FD9A6)
    static let dash = pair(0xDCE6F3, 0x263657)
    static let momentGlass = pair(color(0xFFFFFF, 0.66), color(0x1E2E60, 0.62))
    static let momentLine = pair(color(0xFFFFFF, 0.55), color(0xCDE0FF, 0.17))
    static let momentHint = pair(0x3A5279, 0xECF1FF)
    static let track = pair(0xE3EAF5, 0x33446A)
    static let switchOff = pair(0xC3CFE0, 0x3A4C73)
    static let goodGround = pair(0xE2F6EC, 0x153B33)
    static let goodInk = pair(0x0B6B40, 0x7EE0B0)
    static let lateGround = pair(0xFFF1CF, 0x4A3A14)
    static let lateInk = pair(0x7A4E00, 0xFFD27A)
    static let badGround = pair(0xFDE8E8, 0x4A2128)
    static let badInk = pair(0xA81C24, 0xFFB3AE)
    static let examGround = pair(0xFFE6E3, 0x4A2128)
    static let examInk = pair(0xA81E27, 0xFFB3AE)
    static let cardGlass = pair(color(0xFFFFFF, 0.62), color(0x0E1A38, 0.40))
    static let cardHint = pair(0x3F5B86, 0xEAF2FE)
    static let softGlass = pair(color(0xFFFFFF, 0.82), color(0x08142D, 0.36))
    static let skyTrack = pair(color(0xFFFFFF, 0.50), color(0xFFFFFF, 0.26))
    static let dueGround = pair(0xFFEBE1, 0x4A2519)
    static let dueInk = pair(0xAE3206, 0xFFBE9E)
    static let tileFill = pair(0x2F74EC, 0x6FA8FF)
    static let weekPast = pair(0x9CC6FB, 0x3C6FB4)
    static let weekNow = pair(0x2467D8, 0x8EC0FF)
    static let weekAhead = pair(0xE6EDF7, 0x24345A)
    static let dayDot = pair(0xE8551C, 0xFF7A3D)
    static let onChosenHint = pair(0xC3D0E6, 0x4A5A7C)
    static let nowGround = LinearGradient(colors: [pair(0xE4F0FF, 0x1C3052), pair(0xEFF6FF, 0x1C3052)], startPoint: .top, endPoint: .bottom)

    /// The lines of a chart and under a row of grades.
    static let rule = pair(0xE3EAF4, 0x24334F)
    static let veil = pair(0xF3F7FD, 0x1C2A48)

    static let markGround = pair(0xE4EDFB, 0x1D3563)
    static let markInk = pair(0x1D55BE, 0xA9C8FF)

    // The camera's screen, the same by day and by night.
    static let lensGround = Color(color(0x2B3345))
    static let lensDim = Color(color(0x0A1020, 0.62))
    static let lensFrame = Color(color(0xFF7A3D))
    static let lensRefused = Color(color(0xFF7A70))
    static let lensRefusedInk = Color(color(0xFFB4B0))
    static let lensHint = Color(color(0xCFDBEE))
    static let lensGlass = Color.white.opacity(0.18)
    static let lensInk = Color(color(0x0F2547))
    static let scrim = Color(color(0x0A1836, 0.5))

    // The same in both looks.
    static let done = Color(color(0x138050))
    /// A button that erases. White stands on it in both looks.
    static let erase = Color(color(0xB9212A))
    static let toastText = Color(color(0xF1F5FE))
    static let toastAction = Color(color(0x9CC4FF))
    static let emberShade = Color(color(0xD43C08))
    static let shade = Color(color(0x14285A))
    static let railShade = Color(color(0x0F2547))
    static let avatarShade = Color(color(0x143278))
    static let paperShade = Color(color(0x102C60))
    /// Sulo's name under the logo.
    static let nameInk = Color(color(0x0B0B10))
    static let paperLine = Color(color(0xC9D8EC))
    static let dot = Color(color(0xF04E1E))
    static let live = pair(0x12935A, 0x4AD991)
    static let stepDone = Color(color(0x12935A))
    static let point = Color(color(0x2F74EC))
    static let due = Color(color(0xEA5418))
    static let starGold = Color(color(0xFFC13B))
    static let starOrange = Color(color(0xFF7A2E))
    static let pageShade = Color(color(0x14326E))
    static let present = Color(color(0x2FA873))
    static let lateMeeting = Color(color(0xF5B942))
    static let absent = Color(color(0xE5535A))

    static let ember = down(0xDD4B12, 0xC73706)
    static let chosenDay = down(0x2F70E2, 0x1D55BE)
    static let avatar = down(0x3E7FE8, 0x1F57C2)
    static let paper = down(0xFFFFFF, 0xEAF1FB)
    static let tag = down(0xFF7E50, 0xEF4B2B)

    static let sikola = down(0x6DB3FF, 0x2F74EC)
    static let neosia = down(0xFF8A50, 0xE0450F)
    static let sipakamase = down(0xA98BFF, 0x6C48E0)
    static let icon = down(0x2F7BEA, 0x8CCBFF)

    /// The eight course tiles, the same in both looks. Teal and pink are flat in Figma.
    static func tile(_ color: CourseColor) -> LinearGradient {
        switch color {
        case .orange: down(0xFF8A50, 0xE0450F)
        case .yellow: down(0xFFC24D, 0xD98200)
        case .green: down(0x4CCB8C, 0x12935A)
        case .teal: down(0x0E8F97, 0x0E8F97)
        case .blue: down(0x6DB3FF, 0x2F74EC)
        case .purple: down(0xA98BFF, 0x6C48E0)
        case .pink: down(0xD64A8B, 0xD64A8B)
        default: down(0xFF7D74, 0xD42B34)
        }
    }

    private static func down(_ top: UInt32, _ bottom: UInt32) -> LinearGradient {
        LinearGradient(colors: [Color(color(top)), Color(color(bottom))], startPoint: .top, endPoint: .bottom)
    }
}

/// Instrument Sans, growing with the text size chosen in iOS.
enum Face {
    static func of(_ size: CGFloat, _ weight: Font.Weight, _ style: Font.TextStyle) -> Font {
        .custom("Instrument Sans", size: size, relativeTo: style).weight(weight)
    }

    static let large = of(39, .semibold, .largeTitle)
    static let count = of(16, .medium, .body)
    static let title = of(27, .semibold, .title)
    static let panelTitle = of(30, .semibold, .title)
    static let figure = of(21, .semibold, .title3)
    static let section = of(18, .semibold, .headline)
    static let heading = of(16, .semibold, .body)
    static let row = of(16.5, .semibold, .body)
    static let body = of(16, .medium, .body)
    static let button = of(16.5, .semibold, .body)
    static let time = of(14.5, .semibold, .subheadline)
    static let timeDone = of(14.5, .medium, .subheadline)
    static let caption = of(14, .medium, .subheadline)
    /// A remark under what it is about: where a figure is from, how old it is, whom to ask.
    static let note = of(12, .medium, .footnote)
    static let pill = of(14, .semibold, .subheadline)
    static let tab = of(15, .semibold, .subheadline)
    static let toast = of(15.5, .medium, .body)
    static let toastAction = of(15.5, .semibold, .body)
    static let field = of(16.5, .semibold, .body)
    /// What a person writes: steps and the fields of a sheet.
    static let input = of(16.5, .medium, .body)
    static let emptyTitle = of(22, .semibold, .title2)
    static let emptyHint = of(15.5, .medium, .body)
    static let pointStrong = of(15.5, .semibold, .body)
    static let emptyTitleLarge = of(27.5, .semibold, .title)
    static let emptyHintLarge = of(19.375, .medium, .title3)
    static let entry = of(34, .semibold, .largeTitle)
    static let accounts = of(36, .semibold, .largeTitle)
    static let question = of(37, .semibold, .largeTitle)
    static let course = of(38, .semibold, .largeTitle)
    static let courseLine = of(17, .medium, .body)
    static let fact = of(15, .medium, .subheadline)
    static let mark = of(13.5, .semibold, .footnote)
    static let small = of(15, .semibold, .subheadline)
    static let tileLabel = of(14, .medium, .subheadline)
    static let tileValue = of(34, .semibold, .title)
    static let tileUnit = of(17, .semibold, .body)
    static let dayName = of(13.5, .medium, .footnote)
    static let gradeHero = of(58, .semibold, .largeTitle)
    static let youName = of(32, .semibold, .largeTitle)
    static let pageTitle = of(28, .semibold, .title)
    static let estimate = of(24, .semibold, .title2)
    static let cardTitle = of(17, .semibold, .body)
    static let pointChosen = of(17, .bold, .body)
    static let axis = of(12.5, .medium, .caption)
    static let rail = of(12, .medium, .caption)
    /// Inside fixed drawings, so these stay as drawn.
    static let tile = Font.custom("Instrument Sans", fixedSize: 15.5).weight(.semibold)
    static let tilePlain = Font.custom("Instrument Sans", fixedSize: 14.5).weight(.semibold)
    static let ringNumber = Font.custom("Instrument Sans", fixedSize: 13.5).weight(.semibold)
    static let ringValue = Font.custom("Instrument Sans", fixedSize: 30).weight(.semibold)
    static let ringUnit = Font.custom("Instrument Sans", fixedSize: 13.5).weight(.medium)
    static let avatar = Font.custom("Instrument Sans", fixedSize: 18).weight(.semibold)
    static let tag = Font.custom("Instrument Sans", fixedSize: 14).weight(.bold)
}

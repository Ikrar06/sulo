import Shared
import SwiftUI

/// The round letter in the corner of every page.
struct YouAvatar: View {
    @Environment(YouModel.self) private var you
    @Environment(\.openYou) private var door

    var body: some View { Avatar(initial: you.state.initial, action: door.open) }
}

struct YouTitle: View {
    let text: String

    var body: some View {
        Text(text).font(Face.large).tracking(-2).foregroundStyle(Palette.text)
            // Figma sets the line as tall as the letters; the font asks for 9 points more.
            .padding(.vertical, -4.5)
            .padding(.bottom, 16)
            .accessibilityAddTraits(.isHeader)
    }
}

struct YouWords: View {
    let text: String

    var body: some View {
        Text(text).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true)
    }
}

/// How it stands, and the one thing to do about it. `ember`: that one thing matters now.
struct StatusCard: View {
    let title: String
    let line: String
    var button = ""
    var ember = false
    var amber = false
    // Before `onClose`: a closure written after the call belongs to the first of the two.
    var action: () -> Void = {}
    var onClose: (() -> Void)?

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(Face.row).tracking(-0.3).foregroundStyle(amber ? Palette.lateInk : Palette.text)
                if !line.isEmpty { Text(line).font(Face.caption).foregroundStyle(amber ? Palette.lateInk : Palette.muted) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)
            if !button.isEmpty {
                if ember { EmberButton(label: button, height: 42, action: action).fixedSize() } else { SoftButton(label: button, ground: Palette.pill, height: 42, action: action).fixedSize() }
            }
            if let onClose {
                Button(action: onClose) {
                    Image("close").resizable().frame(width: 15, height: 15).foregroundStyle(amber ? Palette.lateInk : Palette.text)
                        .frame(width: 30, height: 44)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Tutup")
            }
        }
        .padding(.leading, 16)
        .padding(.trailing, 12)
        .padding(.vertical, 8)
        .frame(minHeight: 65)
        .background(amber ? Palette.lateGround : Palette.card, in: .rect(cornerRadius: 22))
    }
}

/// Checks in the background are held back by the phone. Closed with the cross, it stays away until Sulo starts again.
struct HeldCard: View {
    let onClose: () -> Void

    var body: some View {
        let texts = YouTexts.shared
        StatusCard(title: texts.heldTitle(phone: .here), line: texts.HELD_LINE, button: texts.heldButton(phone: .here), amber: true, action: { openLink(UIApplication.openSettingsURLString) }, onClose: onClose)
    }
}

@MainActor func openLink(_ link: String) {
    if let url = URL(string: link) { UIApplication.shared.open(url) }
}

struct SwitchCard: View {
    let title: String
    let on: Bool
    let onChange: (Bool) -> Void

    var body: some View {
        Toggle(isOn: Binding(get: { on }, set: { onChange($0) })) { Text(title).font(Face.small).foregroundStyle(Palette.text) }
            .toggleStyle(SuloSwitch())
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .frame(minHeight: 54)
            .background(Palette.card, in: .rect(cornerRadius: 22))
    }
}

/// `onWords`: the line under the name can be changed or explained, which its blue says; the switch keeps its own place.
struct SwitchLine: View {
    let title: String
    let line: String
    let on: Bool
    var onWords: (() -> Void)?
    let onChange: (Bool) -> Void

    var body: some View {
        let isOn = Binding(get: { on }, set: { onChange($0) })
        Group {
            if let onWords {
                HStack(spacing: 13) {
                    Button(action: onWords) { words(Palette.link).contentShape(.rect) }.buttonStyle(.plain)
                    Toggle(isOn: isOn) { Text(title) }.toggleStyle(SuloSwitch(bare: true))
                }
            } else {
                Toggle(isOn: isOn) { words(Palette.muted) }.toggleStyle(SuloSwitch())
            }
        }
        .frame(minHeight: 62)
    }

    private func words(_ ink: Color) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
            if !line.isEmpty { Text(line).font(Face.caption).foregroundStyle(ink) }
        }
        .multilineTextAlignment(.leading)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Two lines that lead somewhere.
struct OpenLine: View {
    let title: String
    let line: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                TwoLines(title: title, hint: line).frame(maxWidth: .infinity, alignment: .leading)
                Arrow()
            }
            .padding(.vertical, 8)
            .frame(minHeight: 62)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

/// Two lines that only tell.
struct TellLine: View {
    let title: String
    let line: String

    var body: some View { TwoLines(title: title, hint: line).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 62, alignment: .leading) }
}

struct ValueRow: View {
    let title: String
    var value = ""
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if !value.isEmpty { Text(value).font(Face.timeDone).foregroundStyle(Palette.muted) }
                Arrow()
            }
            .padding(.vertical, 6)
            .frame(minHeight: 48)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

private struct Arrow: View {
    var body: some View { Image("next").resizable().frame(width: 17, height: 17).foregroundStyle(Palette.text).accessibilityHidden(true) }
}

struct RedLine: View {
    let text: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(text).font(Face.row).tracking(-0.3).foregroundStyle(Palette.late).frame(maxWidth: .infinity, minHeight: 48, alignment: .leading).contentShape(.rect)
        }
        .buttonStyle(.plain)
        .padding(.top, 14)
    }
}

/// Five as wide as each other; large letters get as much room as they need.
struct StageChips: View {
    let chosen: Set<ReminderStage>
    let onToggle: (ReminderStage) -> Void
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        Group {
            if size.large {
                Flow(spacing: 7) { chips(side: 18, width: nil) }
            } else {
                HStack(spacing: 7) { chips(side: 2, width: .infinity) }
            }
        }
        .padding(.top, 10)
        .sensoryFeedback(.selection, trigger: chosen)
    }

    private func chips(side: CGFloat, width: CGFloat?) -> some View {
        ForEach(ReminderStage.entries, id: \.self) { stage in
            let on = chosen.contains(stage)
            Button { onToggle(stage) } label: {
                Text(stage.label).font(Face.time).lineLimit(1).foregroundStyle(on ? Palette.onChosen : Palette.text)
                    .padding(.horizontal, side)
                    .frame(maxWidth: width, minHeight: 45)
                    .background(on ? Palette.chosen : Palette.card, in: .capsule)
                    .contentShape(.capsule)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(on ? .isSelected : [])
        }
    }
}

struct RadioLine: View {
    let title: String
    var line = ""
    let on: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                    if !line.isEmpty { Text(line).font(Face.caption).foregroundStyle(Palette.muted) }
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                Circle().fill(on ? Palette.tick : Palette.radio).frame(width: 24, height: 24)
                    .overlay { Circle().fill(on ? .white : Palette.sheet).frame(width: on ? 10 : 20, height: on ? 10 : 20) }
            }
            .padding(.vertical, 6)
            .frame(minHeight: 48)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

struct IconPoints: View {
    let points: [Shared.Point]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            ForEach(points, id: \.text) { point in
                HStack(alignment: .top, spacing: 12) {
                    Image(icon(point.icon)).resizable().frame(width: 21, height: 21).foregroundStyle(Palette.link).accessibilityHidden(true)
                    Text(point.text).font(Face.emptyHint).lineSpacing(2).foregroundStyle(Palette.body).fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private func icon(_ icon: PointIcon) -> String {
        switch icon {
        case .refresh: "refresh"
        case .lock: "lock"
        case .clock: "clock"
        case .bell: "bell"
        case .shield: "shield"
        default: "show"
        }
    }
}

struct AccountTile: View {
    let account: Account

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 15, style: .continuous)
        Text(account.letter).font(Face.tile).foregroundStyle(.white)
            .frame(width: 42, height: 42)
            .background(ground, in: shape)
            .topLight(shape, 0.5, 1.5)
            .shade(shape, Palette.shade, 0.5, y: 8, blur: 14, spread: -7)
            .accessibilityHidden(true)
    }

    private var ground: LinearGradient {
        switch account {
        case .sikola: Palette.sikola
        case .neosia: Palette.neosia
        default: Palette.sipakamase
        }
    }
}

/// Sulo's own icon, as it stands on the home screen.
struct SuloTile: View {
    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 8.76, style: .continuous)
        Image("mascot").resizable().scaledToFit().frame(width: 27, height: 27)
            .frame(width: 38, height: 38)
            .background(Palette.icon, in: shape)
            .shade(shape, Palette.shade, 0.4, y: 6, blur: 12, spread: -6)
            .frame(width: 46, height: 46)
            .accessibilityHidden(true)
    }
}

struct GlassPicture: View {
    let art: String

    var body: some View { Image(art).resizable().frame(width: 46, height: 46).accessibilityHidden(true) }
}

/// A row with a picture, over the whole width. `chosen`: its page is open beside the list on an iPad.
struct PictureRow<Picture: View>: View {
    let title: String
    var line = ""
    let edge: CGFloat
    var chosen = false
    let action: () -> Void
    @ViewBuilder let picture: Picture

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                picture
                PictureWords(title: title, line: line)
                Arrow()
            }
            .rowGround(edge, chosen)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }
}

private struct PictureWords: View {
    let title: String
    let line: String

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
            if !line.isEmpty { Text(line).font(Face.caption).foregroundStyle(Palette.muted) }
        }
        .multilineTextAlignment(.leading)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// An account: its button stands beside the row, not in it, so a tap never means both. Large letters need the whole width, so there it comes under them.
struct AccountLine: View {
    let row: AccountRow
    let edge: CGFloat
    let chosen: Bool
    let onOpen: () -> Void
    let onButton: () -> Void
    @Environment(\.dynamicTypeSize) private var size

    /// The narrowest row that holds the longest name and its button side by side. One number for every row, so they all stand alike.
    private static let sideBySide: CGFloat = 300

    var body: some View {
        Group {
            if size.large {
                stacked
            } else {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 12) { words; end }.frame(idealWidth: Self.sideBySide, maxWidth: .infinity)
                    stacked
                }
            }
        }
        .rowGround(edge, chosen)
        .accessibilityElement(children: .contain)
    }

    private var stacked: some View {
        VStack(alignment: .leading, spacing: 2) {
            words
            end.padding(.leading, 55).padding(.bottom, 8)
        }
    }

    private var words: some View {
        Button(action: onOpen) {
            HStack(spacing: 13) {
                AccountTile(account: row.account)
                PictureWords(title: row.account.title, line: row.line)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder private var end: some View {
        if row.button.isEmpty {
            Mark(label: YouTexts.shared.CONNECTED, ground: Palette.goodGround, ink: Palette.goodInk, ticked: true).fixedSize().onTapGesture(perform: onOpen)
        } else if row.status == .ended {
            EmberButton(label: row.button, height: 42, action: onButton).fixedSize()
        } else {
            SoftButton(label: row.button, height: 42, action: onButton).fixedSize()
        }
    }
}

private extension View {
    /// The ground of a chosen row reaches 12 past its words.
    func rowGround(_ edge: CGFloat, _ chosen: Bool) -> some View {
        padding(.horizontal, 12)
            .frame(minHeight: 60)
            .background(chosen ? Palette.rowChosen : .clear, in: .rect(cornerRadius: 16))
            .contentShape(.rect)
            .padding(.horizontal, edge - 12)
    }
}

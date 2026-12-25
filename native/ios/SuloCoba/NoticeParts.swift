import Shared
import SwiftUI

/// The one row over "Nanti hari ini".
struct NoticeRowView: View {
    let row: NoticeRow
    let onPress: (NoticeButton) -> Void
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            if let open = row.open { Button { onPress(open) } label: { words }.buttonStyle(.plain) } else { words }
            if let button = row.button {
                if button.main {
                    EmberButton(label: button.label, height: 42) { onPress(button) }.fixedSize()
                } else {
                    SoftButton(label: button.label, height: 42) { onPress(button) }.fixedSize()
                }
            } else if row.closes {
                Button(action: onClose) {
                    Image("close").resizable().frame(width: 15, height: 15).foregroundStyle(Palette.muted)
                        .frame(width: 36, height: 44)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(NoticeTexts.shared.CLOSE_ROW)
            }
        }
    }

    private var words: some View {
        HStack(spacing: 13) {
            Image(row.icon.art).resizable().scaledToFit().frame(width: 46, height: 46).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text(row.title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                if !row.line.isEmpty { Text(row.line).font(Face.caption).foregroundStyle(Palette.muted) }
            }
            .multilineTextAlignment(.leading)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(minHeight: 62)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}

struct NewThings: View {
    let things: [NewThing]

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ForEach(things, id: \.title) { thing in
                HStack(spacing: 13) {
                    GlassPicture(art: thing.icon == .task ? "send-glass" : thing.icon.art)
                    TwoLines(title: thing.title, hint: thing.line)
                }
            }
        }
    }
}

/// The sheet of a message, a version or "Yang baru", over whichever page is open.
struct NoticeSheets: ViewModifier {
    let model: TaskListModel
    let shows: Bool

    private struct Open: Identifiable {
        let sheet: NoticeSheet
        var id: String { sheet.id }
    }

    func body(content: Content) -> some View {
        let open = Binding<Open?>(
            get: { shows ? model.notices.state.sheet.map(Open.init) : nil },
            set: { if $0 == nil { model.notices.leave() } }
        )
        content.sheet(item: open) { NoticeSheetView(sheet: $0.sheet, onPress: model.press) }
    }
}

private struct NoticeSheetView: View {
    let sheet: NoticeSheet
    let onPress: (NoticeButton) -> Void

    var body: some View {
        SheetBody(title: sheet.title) {
            VStack(alignment: .leading, spacing: 12) {
                if !sheet.line.isEmpty { Text(sheet.line).font(Face.caption).foregroundStyle(Palette.muted) }
                ForEach(sheet.body, id: \.self) { Text($0).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.body) }
            }
            .fixedSize(horizontal: false, vertical: true)
            if !sheet.things.isEmpty { NewThings(things: sheet.things) }
            VStack(spacing: 6) {
                ForEach(sheet.buttons, id: \.label) { button in
                    if button.main { EmberButton(label: button.label) { onPress(button) } } else { PlainButton(label: button.label) { onPress(button) } }
                }
            }
            .padding(.top, 20)
        }
    }
}

/// This version must go: over everything but the lock.
struct UpdateGateScreen: View {
    let gate: UpdateGate
    let onPress: (NoticeButton) -> Void

    var body: some View {
        ZStack {
            GeometryReader { space in Sky(shape: space.size.width >= Way.wideFrom ? .wide : .full) }.ignoresSafeArea()
            SkyPage { wide in
                Image("mascot-sleepy").resizable().frame(width: 150, height: 152.5).padding(.top, wide ? 0 : 104).accessibilityHidden(true)
            } title: {
                SkyTitle(title: gate.title, line: gate.line)
            } content: {
                EmptyView()
            } buttons: {
                ForEach(gate.buttons, id: \.label) { button in
                    if button.main { EmberButton(label: button.label) { onPress(button) } } else { PlainButton(label: button.label) { onPress(button) } }
                }
                Text(YouTexts.shared.UNOFFICIAL).font(Face.caption).foregroundStyle(Palette.text).padding(.top, 10)
            }
        }
        .contentShape(.rect)
        .accessibilityAddTraits(.isModal)
    }
}

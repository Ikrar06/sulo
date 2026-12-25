import Shared
import SwiftUI

/// Nothing but the sheet. `onGone` is given the chosen task after "Lanjut", or nothing.
struct ShareSpace: View {
    let share: ShareModel
    let onGone: (String?) -> Void
    @State private var shown = false
    @State private var going: String?
    /// Still drawn while it sinks.
    @State private var last: ShareSheet?

    var body: some View {
        Color.clear
            .sheet(isPresented: $shown, onDismiss: { onGone(going) }) {
                if let sheet = share.sheet ?? last {
                    ShareSheetView(sheet: sheet, onChoose: share.choose, onProceed: {
                        going = share.chosen
                        shown = false
                    }, onClose: { shown = false })
                }
            }
            .onAppear {
                last = share.sheet
                shown = true
            }
            .onChange(of: share.sheet) { _, next in
                if let next { last = next } else { shown = false }
            }
            .onChange(of: shown) { _, open in
                if !open, going == nil { share.close() }
            }
    }
}

private struct ShareSheetView: View {
    let sheet: ShareSheet
    let onChoose: (String) -> Void
    let onProceed: () -> Void
    let onClose: () -> Void
    private var reading: Bool { sheet.stage == .reading }
    private let rowHeight: CGFloat = 62
    /// Half a row shows that there is more below, and the button stays in sight.
    private let rowsSeen = 3.5

    var body: some View {
        SheetBody(title: sheet.title) {
            if reading || !sheet.fileTitle.isEmpty { files }
            if !sheet.hint.isEmpty {
                Text(sheet.hint).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
                    .padding(.top, sheet.fileTitle.isEmpty ? 0 : 16)
            }
            if reading {
                RowBones(height: rowHeight).padding(.top, 12)
                BusyButton(label: ShareTexts.shared.READING).padding(.top, 14)
            } else if sheet.stage == .choose {
                choices.padding(.top, 12)
                EmberButton(label: ShareTexts.shared.NEXT, action: onProceed).padding(.top, 14)
            }
            PlainButton(label: reading || sheet.stage == .choose ? Texts.shared.CANCEL : Texts.shared.CLOSE, action: onClose).padding(.top, 4)
        }
        .sensoryFeedback(.selection, trigger: sheet.rows.first { $0.chosen }?.id) { before, _ in before != nil }
    }

    private var files: some View {
        HStack(spacing: 15) {
            if sheet.fileTitle.isEmpty {
                Bone(width: 44, height: 44, tone: Palette.bone, light: Palette.boneLight, radius: 12)
                VStack(alignment: .leading, spacing: 9) {
                    Bone(width: 168, height: 12, tone: Palette.bone, light: Palette.boneLight)
                    Bone(width: 84, height: 10, tone: Palette.bone, light: Palette.boneLight)
                }
            } else {
                stack
                VStack(alignment: .leading, spacing: 2) {
                    Text(sheet.fileTitle).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                    Text(sheet.fileLine).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(2)
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 72, alignment: .leading)
        .background(Palette.input, in: .rect(cornerRadius: 22, style: .continuous))
        .accessibilityElement(children: .combine)
        .accessibilityHidden(sheet.fileTitle.isEmpty)
    }

    /// One icon for each of the first few files, so several never look like one.
    private var stack: some View {
        ZStack(alignment: .leading) {
            ForEach(Array(sheet.looks.enumerated()).reversed(), id: \.offset) { i, look in
                FileIcon(name: look.icon).padding(.leading, 13 * CGFloat(i))
            }
        }
    }

    @ViewBuilder private var choices: some View {
        if Double(sheet.rows.count) > rowsSeen {
            ScrollView { rows }.frame(height: rowHeight * rowsSeen).padding(.horizontal, -8)
        } else {
            rows.padding(.horizontal, -8)
        }
    }

    private var rows: some View {
        VStack(spacing: 0) { ForEach(sheet.rows, id: \.id, content: row) }
    }

    private func row(_ row: ShareRow) -> some View {
        Button { onChoose(row.id) } label: {
            HStack(spacing: 14) {
                Circle().strokeBorder(row.chosen ? Palette.radio : Palette.ring, lineWidth: row.chosen ? 7 : 2).frame(width: 24, height: 24)
                VStack(alignment: .leading, spacing: 2) {
                    Text(row.name).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2).multilineTextAlignment(.leading)
                    Text(row.line).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(1)
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: rowHeight)
            .background { if row.chosen { RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.rowChosen) } }
            .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(row.chosen ? .isSelected : [])
    }
}

private struct RowBones: View {
    let height: CGFloat

    var body: some View {
        VStack(spacing: 0) {
            ForEach([CGFloat(196), 118, 152], id: \.self) { width in
                HStack(spacing: 14) {
                    Bone(width: 24, height: 24, tone: Palette.bone, light: Palette.boneLight)
                    VStack(alignment: .leading, spacing: 9) {
                        Bone(width: width, height: 12, tone: Palette.bone, light: Palette.boneLight)
                        Bone(width: 132, height: 10, tone: Palette.bone, light: Palette.boneLight)
                    }
                }
                .padding(.leading, 6)
                .frame(maxWidth: .infinity, minHeight: height, alignment: .leading)
            }
        }
        .accessibilityHidden(true)
    }
}

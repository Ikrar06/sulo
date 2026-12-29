import Shared
import SwiftUI

@MainActor private let words = ScanTexts.shared

/// Everything a scan puts over the page it was started from.
struct ScanSpace: ViewModifier {
    let scan: ScanModel
    let onSignIn: () -> Void
    let onMissing: (String) -> Void
    @Environment(SkyModel.self) private var sky
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var scheme
    @State private var pictures = WayPictures()
    @State private var sound = StageSound()
    @State private var wide = false

    func body(content: Content) -> some View {
        content
            .accessibilityHidden(scan.state.camera != nil || scan.state.moment != nil || scan.page != nil)
            .overlay { if let view = scan.state.camera { ScanScreen(scan: scan, view: view).transition(.opacity) } }
            .overlay { if let page = scan.page { CodePage(model: page, onClose: scan.closePage).transition(.opacity) } }
            .animation(.easeOut(duration: 0.2), value: scan.page != nil)
            // It brings itself on, over the camera.
            .overlay { if let moment = scan.state.moment { ScanMomentView(moment: moment, hour: sky.hour, pictures: pictures, sound: sound, onClose: scan.close).transition(.asymmetric(insertion: .identity, removal: .opacity)) } }
            .animation(.easeOut(duration: 0.2), value: scan.state.camera != nil)
            .animation(.easeOut(duration: 0.22), value: scan.state.moment != nil)
            .sheet(item: asked) { AskedSheet(sheet: $0.sheet, onAct: act, onChoose: scan.code) }
            .sensoryFeedback(.selection, trigger: scan.state.camera != nil) { _, open in open }
            .sensoryFeedback(.impact(weight: .medium), trigger: scan.state.moment != nil) { _, taken in taken }
            .onAppear { scan.missing = onMissing }
            .onGeometryChange(for: Bool.self) { $0.size.width >= Way.wideFrom } action: { wide = $0 }
            // Read while the camera looks: at the moment itself they would hold it up. The large pictures are kept no longer
            // than they are seen.
            .task(id: scan.state.camera != nil || scan.state.moment != nil) {
                guard scan.state.camera != nil || scan.state.moment != nil else { return pictures.empty() }
                await pictures.load(Way(hour: sky.hour, wide: wide, dark: scheme == .dark))
                sound.load(ScanCue.entries.map(\.file))
            }
            .onChange(of: scan.state.moment != nil) { _, on in
                sky.onStage = on
                if !on { pictures.empty() }
            }
            .onChange(of: scan.state.camera != nil) { _, open in sky.onCamera = open }
    }

    private var asked: Binding<Asked?> {
        Binding {
            scan.state.sheet.map(Asked.init)
        } set: {
            // Pulled down. Not when a button has already moved on.
            if $0 == nil, scan.state.sheet != nil { scan.close() }
        }
    }

    private func act(_ action: ScanAction, _ link: String) {
        switch action {
        case .agree: scan.proceed()
        case .scan: scan.again()
        case .code: scan.askCode()
        case .sikola:
            scan.close()
            if let url = URL(string: link), url.scheme != nil { openURL(url) } else { onMissing(Texts.shared.OPEN_SIKOLA) }
        case .signIn:
            scan.close()
            Task {
                // The sheet is still sliding away, and a page that opens during that would be dropped.
                try? await Task.sleep(for: .milliseconds(600))
                onSignIn()
            }
        case .settings:
            scan.close()
            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
        default: scan.close()
        }
    }
}

private struct Asked: Identifiable {
    let sheet: ScanSheet
    var id: String { sheet.title }
}

private struct AskedSheet: View {
    let sheet: ScanSheet
    let onAct: (ScanAction, String) -> Void
    let onChoose: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    private let icons = ["received", "lock", "courses"]

    var body: some View {
        SheetBody(title: sheet.title) {
            if sheet.kind == .intro { points.padding(.bottom, 16) }
            if sheet.kind == .classes { classes.padding(.bottom, 12) }
            Text(sheet.hint).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted).padding(.bottom, 16)
            ScanSheetButtons(buttons: sheet.buttons) { onAct($0, sheet.link) }
        }
    }

    private var points: some View {
        VStack(alignment: .leading, spacing: 16) {
            ForEach(words.points.indices, id: \.self) { i in
                HStack(alignment: .firstTextBaseline, spacing: 14) {
                    Image(icons[i]).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.link).alignmentGuide(.firstTextBaseline) { $0[.bottom] - 4 }.accessibilityHidden(true)
                    Text(words.points[i]).font(Face.emptyHint).foregroundStyle(Palette.text)
                }
                .padding(.leading, 2)
            }
        }
    }

    private var classes: some View {
        VStack(spacing: 0) {
            ForEach(sheet.classes, id: \.id) { row in
                Button {
                    dismiss()
                    onChoose(row.id)
                } label: {
                    HStack(spacing: 13) {
                        CourseTile(initials: row.initials, color: row.color)
                        TwoLines(title: row.name, hint: row.line).padding(.vertical, 6)
                        Spacer(minLength: 0)
                        if row.now { Mark(label: words.NOW, ground: Palette.markGround, ink: Palette.markInk) }
                    }
                    .frame(minHeight: 54)
                    .contentShape(.rect)
                }
                .buttonStyle(PressStyle())
            }
        }
    }
}

private struct ScanSheetButtons: View {
    let buttons: [ScanButton]
    let onPress: (ScanAction) -> Void

    var body: some View {
        VStack(spacing: 10) {
            ForEach(buttons, id: \.label) { button in
                switch button.look {
                case .main: EmberButton(label: button.label) { onPress(button.action) }
                case .soft: SoftButton(label: button.label, ground: Palette.sheetCard) { onPress(button.action) }
                default: PlainButton(label: button.label) { onPress(button.action) }
                }
            }
        }
    }
}

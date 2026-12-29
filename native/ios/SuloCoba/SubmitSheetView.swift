import Shared
import SwiftUI
import UniformTypeIdentifiers

/// Opens the system's file picker, where several can be ticked, then the one sheet that goes with them until they have arrived.
struct Submitting: ViewModifier {
    let submit: SubmitModel
    let taskId: String
    @Binding var picking: Bool
    /// The handed-in file that what is picked takes the place of; nil: it is handed in anew or beside the others.
    var replacing: TaskFile?
    let onSikola: () -> Void
    @State private var toSikola = false

    func body(content: Content) -> some View {
        content
            .fileImporter(isPresented: $picking, allowedContentTypes: [.data], allowsMultipleSelection: replacing == nil) { result in
                guard case let .success(urls) = result, !urls.isEmpty else { return }
                Task {
                    // The picker is still sliding away, and a sheet opened during that would be dropped.
                    try? await Task.sleep(for: .milliseconds(400))
                    let files = await read(urls)
                    if let replacing { submit.replace(taskId, replacing, files) } else { submit.pick(taskId, files) }
                }
            }
            .sheet(item: Binding(get: { submit.open(taskId) }, set: { if $0 == nil { submit.close() } }), onDismiss: closed) { open in
                SubmitSheetView(submit: submit, sheet: open.sheet) {
                    // Without an address the page says so, which it can only do once this sheet is gone.
                    if open.sheet.link.isEmpty {
                        toSikola = true
                        submit.close()
                    } else {
                        onSikola()
                    }
                }
            }
            .task(id: taskId) { submit.resume(taskId) }
    }

    private func closed() {
        guard toSikola else { return }
        toSikola = false
        onSikola()
    }
}

private struct SubmitSheetView: View {
    let submit: SubmitModel
    let sheet: SubmitSheet
    let onSikola: () -> Void
    @State private var picking = false
    /// What the picker gives comes beside the files that are there already.
    @State private var adding = false
    @State private var stopped = 0
    @State private var signing = false
    /// The name being typed, without its ending.
    @State private var typed = ""
    @FocusState private var typing: Bool
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        SheetBody(title: sheet.title) {
            told
            if !sheet.busy.isEmpty { BusyButton(label: sheet.busy).padding(.top, 22) }
            buttons.padding(.top, sheet.stage == .problem ? 16 : 22)
        }
        .interactiveDismissDisabled(sheet.locked)
        .fileImporter(isPresented: $picking, allowedContentTypes: [.data], allowsMultipleSelection: true) { result in
            guard case let .success(urls) = result, !urls.isEmpty else { return }
            Task { take(await read(urls)) }
        }
        .fullScreenCover(isPresented: $signing, onDismiss: signedIn) {
            if let entry = submit.entry { OfficialSignIn(account: .sikola, entry: entry) }
        }
        .onChange(of: submit.entry?.state.signIn) { _, account in if account == nil { signing = false } }
        .task(id: sheet.stage) {
            guard sheet.stage == .sending else { return }
            let hour = submit.hour
            await submit.pictures.load(Way(hour: hour, wide: submit.wide, dark: scheme == .dark || hour == .night))
        }
        .onAppear { if sheet.stage == .problem { stopped += 1 } }
        .onChange(of: sheet.title) { if sheet.stage == .problem { stopped += 1 } }
        .sensoryFeedback(.error, trigger: stopped)
    }

    /// The files, and what there is to know about them.
    @ViewBuilder private var told: some View {
        if let field = sheet.naming { nameEntry(field) }
        if !sheet.files.isEmpty { SheetFiles(submit: submit, sheet: sheet, onChange: { pick() }, onAdd: { pick(more: true) }) }
        switch sheet.stage {
        case .naming: EmptyView()
        case .checking, .confirm:
            Arriving(loading: sheet.stage == .checking) { PointBones() } content: { Points(points: sheet.points) }
        default:
            if !sheet.hint.isEmpty {
                Text(sheet.hint).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
                    .padding(.top, sheet.files.isEmpty ? 0 : 16)
            }
            if !sheet.points.isEmpty { Points(points: sheet.points) }
        }
        if !sheet.statement.isEmpty { Statement(words: sheet.statement, agreed: sheet.agreed) { submit.ask(.agree) } }
    }

    /// The ending stands beside the field: it cannot be typed over, because the lecturer's limits go by it.
    private func nameEntry(_ field: NameField) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                TextField(SubmitTexts.shared.RENAME, text: $typed)
                    .accessibilityLabel(SubmitTexts.shared.RENAME)
                    .foregroundStyle(Palette.text)
                    .tint(Palette.text)
                    .autocorrectionDisabled()
                    .submitLabel(.done)
                    .focused($typing)
                    .onSubmit { submit.rename(typed) }
                Text(field.ending).foregroundStyle(Palette.muted)
            }
            .font(Face.input)
            .padding(.trailing, 16)
            .fieldGround()
            Text(submit.nameHint(typed)).font(Face.emptyHint).foregroundStyle(Palette.muted).padding(.leading, 2)
        }
        .onAppear {
            typed = field.text
            typing = true
        }
        // Everything is selected at first, so a new name can be typed straight over it.
        .onReceive(NotificationCenter.default.publisher(for: UITextField.textDidBeginEditingNotification)) { note in
            guard let entry = note.object as? UITextField else { return }
            DispatchQueue.main.async { entry.selectAll(nil) }
        }
    }

    private var buttons: some View {
        VStack(spacing: 0) {
            ForEach(Array(sheet.buttons.enumerated()), id: \.offset) { i, button in
                draw(button).padding(.top, i == 0 ? 0 : (button.look == .plain ? 4 : 10))
            }
        }
    }

    @ViewBuilder
    private func draw(_ button: SubmitButton) -> some View {
        switch button.look {
        case .ember: EmberButton(label: button.label) { act(button.ask) }.disabled(!(button.ask == .name ? submit.nameReady(typed) : button.enabled))
        case .soft: SoftButton(label: button.label, icon: button.ask == .openSikola ? "external" : nil, ground: Palette.sheetCard) { act(button.ask) }
        default: PlainButton(label: button.label) { act(button.ask) }
        }
    }

    private func act(_ ask: SubmitAsk) {
        switch ask {
        case .pick: pick()
        case .openSikola: onSikola()
        case .name: submit.rename(typed)
        case .signIn:
            submit.entry?.openSignInOverSheet()
            signing = submit.entry != nil
        default: submit.ask(ask)
        }
    }

    /// The sheet is still there, with "Coba lagi". Only another student's account has something to ask first.
    private func signedIn() {
        guard let entry = submit.entry else { return }
        if entry.state.signIn != nil { entry.closeSignIn() }
        if entry.state.other { submit.close() } else { entry.leftSheet() }
    }

    private func pick(more: Bool = false) {
        adding = more
        let samples = submit.sample(more: more)
        if samples.isEmpty { picking = true } else { take(samples) }
    }

    private func take(_ files: [PickedFile]) {
        if adding { submit.add(files) } else { submit.pick(sheet.taskId, files) }
    }
}

private struct SheetFiles: View {
    let submit: SubmitModel
    let sheet: SubmitSheet
    let onChange: () -> Void
    let onAdd: () -> Void
    @Environment(\.dynamicTypeSize) private var size
    /// A list longer than this scrolls by itself, so the button to send stays in sight.
    private let rowsSeen = 3.5

    var body: some View {
        VStack(spacing: 0) {
            if Double(sheet.files.count) > rowsSeen {
                ScrollView { rows }.frame(height: 72 * rowsSeen)
            } else {
                rows
            }
            if sheet.canAdd { addRow }
        }
        .background { if sheet.boxed { RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Palette.input) } }
        .clipShape(.rect(cornerRadius: sheet.boxed ? 22 : 0, style: .continuous))
    }

    private var rows: some View {
        VStack(spacing: 0) {
            ForEach(Array(sheet.files.enumerated()), id: \.offset) { i, line in
                FileRow(file: line.file, boxed: sheet.boxed, onRename: line.canRename ? { submit.startRename(line.place) } : nil) {
                    FileIcon(name: line.file.look.icon)
                        // On "Terkumpul" the file takes off from here, and is not left behind as well.
                        .onGeometryChange(for: CGPoint.self) { CGPoint(x: $0.frame(in: .global).midX, y: $0.frame(in: .global).midY) } action: {
                            if submit.arrived == nil { submit.icons[i] = $0 }
                        }
                        .opacity(submit.arrived == nil ? 1 : 0)
                } end: {
                    if sheet.canChange {
                        ChangeEnd(action: onChange)
                    } else if line.canRemove {
                        CrossEnd(says: SubmitTexts.shared.remove(file: line.file)) { submit.remove(i) }
                    } else {
                        mark(line.mark)
                    }
                }
            }
        }
    }


    /// How far this one is, while they go one after another.
    @ViewBuilder
    private func mark(_ mark: FileMark) -> some View {
        switch mark {
        case .sent:
            Image("received").resizable().frame(width: 24, height: 24).foregroundStyle(Palette.received)
                .frame(width: 44, height: 44)
                .accessibilityLabel(SubmitTexts.shared.SENT)
        case .sending: ProgressView().tint(Palette.tick).frame(width: 44, height: 44)
        default: EmptyView()
        }
    }

    private var addRow: some View {
        Button(action: onAdd) {
            HStack(spacing: 15) {
                Image("add").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.link).frame(width: 44).accessibilityHidden(true)
                // Beside large words the hint would leave them no room.
                let place = size.large ? AnyLayout(VStackLayout(alignment: .leading, spacing: 0)) : AnyLayout(HStackLayout(spacing: 15))
                place {
                    Text(SubmitTexts.shared.ADD).font(Face.tab).foregroundStyle(Palette.link)
                    if !size.large { Spacer(minLength: 0) }
                    if !sheet.room.isEmpty { Text(sheet.room).font(Face.caption).foregroundStyle(Palette.muted) }
                }
                if size.large { Spacer(minLength: 0) }
            }
            .padding(.horizontal, 16)
            .frame(maxWidth: .infinity, minHeight: 52)
            .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
    }
}

/// "Ganti" at the end of a file's line. [says]: what a screen reader hears, where the word alone does not name the file.
struct ChangeEnd: View {
    var says = SubmitTexts.shared.CHANGE
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(SubmitTexts.shared.CHANGE).font(Face.tab).foregroundStyle(Palette.link)
                .fixedSize()
                .padding(.horizontal, 12)
                .frame(minHeight: 44)
                .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(says)
    }
}

struct CrossEnd: View {
    let says: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image("close").resizable().frame(width: 18, height: 18).foregroundStyle(Palette.muted)
                .frame(width: 44, height: 44)
                .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(says)
    }
}

private struct FileRow<Icon: View, End: View>: View {
    let file: TaskFile
    let boxed: Bool
    let onRename: (() -> Void)?
    @ViewBuilder let icon: Icon
    @ViewBuilder let end: End

    var body: some View {
        HStack(spacing: 15) {
            icon
            if let onRename {
                Button(action: onRename) { words }.buttonStyle(PressStyle()).accessibilityHint(SubmitTexts.shared.RENAME)
            } else {
                words
            }
            end
        }
        .padding(.leading, boxed ? 16 : 0)
        .padding(.trailing, boxed ? 6 : 0)
        .frame(maxWidth: .infinity, minHeight: boxed ? 72 : 44, alignment: .leading)
    }

    /// The whole of the words is the button; the pencil only shows that they can be changed.
    private var words: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(file.name).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2).truncationMode(.middle)
                .multilineTextAlignment(.leading)
            HStack(spacing: 7) {
                Text([file.kind, file.size].filter { !$0.isEmpty }.joined(separator: ", ")).font(Face.caption).foregroundStyle(Palette.muted)
                if onRename != nil { Image("edit").resizable().frame(width: 15, height: 15).foregroundStyle(Palette.link).accessibilityHidden(true) }
            }
        }
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
        .contentShape(.rect)
    }
}

private struct Points: View {
    let points: [SubmitPoint]

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            ForEach(Array(points.enumerated()), id: \.offset) { _, point in
                HStack(alignment: .top, spacing: 12) {
                    Image(icon(point.kind)).resizable().frame(width: 19, height: 19).foregroundStyle(tone(point.kind))
                        .padding(.top, 1)
                        .accessibilityHidden(true)
                    (Text(point.before) + Text(point.strong).font(Face.pointStrong).foregroundStyle(Palette.text) + Text(point.after))
                        .font(Face.emptyHint)
                        .lineSpacing(2)
                        .foregroundStyle(Palette.body)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .padding(.leading, 2)
        .padding(.top, 18)
    }

    private func icon(_ kind: PointKind) -> String {
        switch kind {
        case .task: "task"
        case .onTime, .late: "clock"
        case .limits, .stays: "received"
        case .beside: "add"
        case .swap: "refresh"
        case .locks: "lock"
        default: "info"
        }
    }

    private func tone(_ kind: PointKind) -> Color {
        switch kind {
        case .late: Palette.late
        case .graded, .locks: Palette.soon
        default: Palette.point
        }
    }
}

/// SIKOLA's own words, ticked by the student and by nobody else.
private struct Statement: View {
    let words: String
    let agreed: Bool
    let onToggle: () -> Void

    var body: some View {
        Button(action: onToggle) {
            HStack(alignment: .top, spacing: 12) {
                let box = RoundedRectangle(cornerRadius: 7, style: .continuous)
                box.fill(agreed ? Palette.tick : .clear)
                    .overlay { box.strokeBorder(agreed ? Palette.tick : Palette.ring, lineWidth: 2) }
                    .overlay { if agreed { Image("check").resizable().frame(width: 14, height: 14).foregroundStyle(.white) } }
                    .frame(width: 22, height: 22)
                Text(words).font(Face.emptyHint).lineSpacing(2).foregroundStyle(Palette.body)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .background(Palette.input, in: .rect(cornerRadius: 18, style: .continuous))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .padding(.top, 18)
        .accessibilityLabel(words)
        .accessibilityAddTraits(.isToggle)
        .accessibilityValue(agreed ? "Dicentang" : "Belum dicentang")
        .sensoryFeedback(.selection, trigger: agreed)
    }
}

/// Stands where the lines will come while the form is being read; the button below says so aloud.
private struct PointBones: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            ForEach(Array(SubmitSkeleton.shared.points.enumerated()), id: \.offset) { _, lines in
                HStack(alignment: .top, spacing: 12) {
                    bone(19, 19).padding(.top, 1)
                    VStack(alignment: .leading, spacing: 0) {
                        ForEach(Array(lines.enumerated()), id: \.offset) { _, width in
                            bone(CGFloat(width.intValue), 11).frame(height: 21)
                        }
                    }
                }
            }
        }
        .padding(.leading, 2)
        .padding(.top, 18)
        .accessibilityHidden(true)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat) -> some View {
        Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight)
    }
}

/// In the main button's place while there is only waiting to do.
struct BusyButton: View {
    let label: String

    var body: some View {
        HStack(spacing: 10) {
            ProgressView().tint(Palette.tick)
            Text(label).font(Face.button).foregroundStyle(Palette.text)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 55)
        .background(Palette.sheetCard, in: .rect(cornerRadius: 27.5))
        .accessibilityElement(children: .combine)
    }
}

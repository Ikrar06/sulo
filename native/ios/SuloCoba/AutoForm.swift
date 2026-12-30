import Shared
import SwiftUI

/// The password lives in this view alone until it is sent, and is not kept when iOS puts Sulo to rest.
struct AutoForm: View {
    let state: AutoState
    let store: AutoStore
    @State private var name: String
    @State private var password = ""
    @State private var isWrong: Bool
    @State private var isShown = false
    @FocusState private var field: Field?
    @Environment(\.scenePhase) private var phase

    private enum Field { case name, hidden, shown }

    init(state: AutoState, store: AutoStore) {
        self.state = state
        self.store = store
        _name = State(initialValue: state.username)
        _isWrong = State(initialValue: state.problem != .none)
    }

    var body: some View {
        let texts = AutoTexts.shared
        VStack(alignment: .leading, spacing: 0) {
            Text(texts.formLine(account: state.account, neosiaRefused: state.neosiaRefused)).font(Face.emptyHint).foregroundStyle(Palette.text)
            Labelled(label: texts.USERNAME) {
                TextField(texts.USERNAME, text: $name, prompt: Text(""))
                    .keyboardType(.emailAddress)
                    .focused($field, equals: .name)
                    .submitLabel(.next)
                    .onSubmit { field = isShown ? .shown : .hidden }
                    .modifier(Unlearned(kind: .username))
                    .padding(.trailing, 16)
                    .fieldGround()
            }
            .padding(.top, 18)
            Labelled(label: texts.PASSWORD) { secret }.padding(.top, 16)
            HStack(alignment: .top, spacing: 10) {
                Image(isWrong ? "info" : "lock").resizable().frame(width: 18, height: 18).accessibilityHidden(true)
                Text(isWrong ? texts.problem(account: state.account, problem: state.problem) : texts.risk(phone: .here))
                    .font(Face.caption).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
            }
            .foregroundStyle(isWrong ? Palette.late : Palette.muted)
            .padding(.top, 14)
            EmberButton(label: texts.SAVE, action: save).disabled(!isFilled).padding(.top, 20)
        }
        .onChange(of: password) { isWrong = false }
        // Not readable in the picture iOS takes of the app, nor on coming back.
        .onChange(of: phase) { _, now in if now != .active { isShown = false } }
        .task {
            // After the page has come: a keyboard on its way up would hold it back.
            try? await Task.sleep(for: .milliseconds(420))
            field = name.isEmpty ? .name : .hidden
            if isWrong { UIAccessibility.post(notification: .announcement, argument: texts.problem(account: state.account, problem: state.problem)) }
        }
    }

    private var isFilled: Bool { !name.trimmingCharacters(in: .whitespaces).isEmpty && !password.isEmpty }

    private func save() {
        guard isFilled else { return }
        field = nil
        store.save(username: name, password: password)
    }

    private var secret: some View {
        let texts = AutoTexts.shared
        return HStack(spacing: 0) {
            Group {
                if isShown {
                    TextField(texts.PASSWORD, text: $password, prompt: Text("")).focused($field, equals: .shown)
                } else {
                    SecureField(texts.PASSWORD, text: $password, prompt: Text("")).focused($field, equals: .hidden)
                }
            }
            .submitLabel(.go)
            .onSubmit(save)
            .modifier(Unlearned(kind: .password))
            Button {
                let typing = field != nil
                isShown.toggle()
                if typing { field = isShown ? .shown : .hidden }
            } label: {
                Image(isShown ? "hide" : "show").resizable().frame(width: 21, height: 21).foregroundStyle(Palette.link).frame(width: 48, height: 48).contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isShown ? texts.HIDE : texts.SHOW)
        }
        .padding(.trailing, 2)
        .fieldGround()
        .overlay { if isWrong { RoundedRectangle(cornerRadius: 16).strokeBorder(Palette.late, lineWidth: 1.5) } }
    }
}

/// The keyboard neither learns nor corrects either of the two.
/// iOS may offer to keep them in its own Passwords app. That is the student's choice, and Sulo cannot turn it off.
private struct Unlearned: ViewModifier {
    let kind: UITextContentType

    func body(content: Content) -> some View {
        content.font(Face.input).foregroundStyle(Palette.text).textContentType(kind).textInputAutocapitalization(.never).autocorrectionDisabled()
    }
}

import Shared
import SwiftUI

/// Stands where the title was.
struct SearchBar: View {
    let model: TaskListModel
    /// The field owns its text: typing must never wait for the list to be filtered.
    @State private var text = ""
    @FocusState private var typing: Bool

    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 10) {
                Image("search").resizable().frame(width: 20, height: 20).accessibilityHidden(true)
                TextField(Texts.shared.SEARCH, text: $text, prompt: Text(Texts.shared.SEARCH).foregroundStyle(Palette.muted))
                    .font(Face.field)
                    .submitLabel(.search)
                    .autocorrectionDisabled()
                    .focused($typing)
                    .padding(.vertical, 10)
                    .accessibilityLabel(Texts.shared.SEARCH)
                if !text.isEmpty {
                    Button { text = "" } label: {
                        Image("close").resizable().frame(width: 18, height: 18)
                            .frame(width: 48, height: 48)
                            .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(Texts.shared.SEARCH_CLEAR)
                }
            }
            .padding(.leading, 16)
            .frame(minHeight: 48)
            .background(Palette.field, in: .rect(cornerRadius: 24))
            Button { model.closeSearch() } label: {
                Text(Texts.shared.SEARCH_CLOSE).font(Face.field)
                    .fixedSize()
                    .padding(.horizontal, 12)
                    .frame(minHeight: 48)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
        }
        .foregroundStyle(Palette.text)
        .tint(Palette.text)
        .onAppear {
            // Not when coming back from a task: the results are what they came back for, not the keyboard.
            text = model.state.query
            typing = text.isEmpty
        }
        .onChange(of: text) { _, next in model.search(next) }
    }
}

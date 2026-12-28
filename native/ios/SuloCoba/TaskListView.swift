import Shared
import SwiftUI

/// The list alone on an iPhone: its sky, title and filters stay on top, the rows scroll under them.
struct TaskListScreen: View {
    let model: TaskListModel
    let onOpen: (String) -> Void
    let onMissing: (String) -> Void
    @Environment(SkyModel.self) private var sky
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        Group {
            if model.state.searching { search } else { list }
        }
        .overlay(alignment: .bottom) {
            Floating(model: model).padding(.leading, 22).padding(.trailing, 20).padding(.bottom, 14)
        }
        .background(Palette.page)
    }

    @ViewBuilder private var search: some View {
        let results = ListSpace(model: model, edge: 22, chosen: nil, listEnd: 90, emptyEnd: 111, onOpen: onOpen)
        if sky.night, scheme == .light {
            VStack(spacing: 0) {
                SkyHead(gap: 0) { SearchBar(model: model).padding(.leading, 22).padding(.trailing, 26).padding(.top, 4) } controls: {}
                results
            }
        } else {
            VStack(spacing: 0) {
                SearchBar(model: model).onSky().padding(.leading, 22).padding(.trailing, 26).padding(.top, 15).padding(.bottom, 12)
                results
            }
            // The bar is lower than the title it replaces, so the sky goes behind the first results at its usual height.
            .background(alignment: .top) {
                GeometryReader { space in
                    let top = space.safeAreaInsets.top
                    Sky(shape: .head).frame(height: top + 141).offset(y: -top)
                }
            }
        }
    }

    private var list: some View {
        ListSpace(model: model, edge: 22, chosen: nil, listEnd: 90, emptyEnd: 81, onOpen: onOpen)
            .safeAreaInset(edge: .top, spacing: 0) {
                SkyHead(gap: 17) {
                    ListTitle(state: model.state, avatar: true, onSearch: model.openSearch, onMissing: onMissing).padding(.leading, 24).padding(.trailing, 20)
                } controls: {
                    Filters(model: model, edge: 22)
                }
            }
    }
}

/// The iPad's left panel; its title stands on the sky above it.
struct TaskListPanel: View {
    let model: TaskListModel
    let chosen: String?
    /// No list to show: this is the one wide sheet.
    let alone: Bool
    let onOpen: (String) -> Void

    var body: some View {
        VStack(spacing: 0) {
            if !model.state.searching { Filters(model: model, edge: 24).padding(.top, 16) }
            ListSpace(model: model, edge: 24, chosen: chosen, listEnd: 90, emptyEnd: alone ? 55 : 98, large: alone, onOpen: onOpen)
        }
        .overlay(alignment: .bottom) { Floating(model: model).padding(20) }
        .background(Palette.page)
    }
}

struct ListTitle: View {
    let state: TaskListState
    let avatar: Bool
    let onSearch: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Tugas").font(Face.large).tracking(-2).accessibilityAddTraits(.isHeader)
                    // Figma sets the line as tall as the letters; the font asks for 9 points more.
                    .padding(.vertical, -4.5)
                Arriving(loading: state.shows == .loading) { CountSkeleton() } content: { Text(Texts.shared.count(state: state)).font(Face.count) }
            }
            .foregroundStyle(Palette.text)
            Spacer(minLength: 0)
            GlassButton(icon: "search", label: Texts.shared.SEARCH, action: onSearch)
            if avatar { YouAvatar() }
        }
    }
}

private struct Filters: View {
    let model: TaskListModel
    let edge: CGFloat

    var body: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 6) {
                ForEach(TaskFilter.entries, id: \.self) { filter in
                    FilterPill(label: Texts.shared.label(filter: filter), chosen: filter == model.state.filter) { model.select(filter) }
                }
            }
            .padding(.horizontal, edge)
        }
        .scrollIndicators(.hidden)
        .fixedSize(horizontal: false, vertical: true)
    }
}

/// The space under the filters: the skeleton, the list, or the words for an empty one.
private struct ListSpace: View {
    let model: TaskListModel
    let edge: CGFloat
    let chosen: String?
    let listEnd: CGFloat
    let emptyEnd: CGFloat
    var large = false
    let onOpen: (String) -> Void

    var body: some View {
        Arriving(loading: model.state.shows == .loading) { ListSkeleton(edge: edge) } content: { read }
    }

    @ViewBuilder private var read: some View {
        switch model.state.shows {
        case .loading: EmptyView()
        case .list: TaskRows(model: model, edge: edge, chosen: chosen, listEnd: listEnd, onOpen: onOpen)
        default: EmptyList(state: model.state, large: large, bottom: emptyEnd).refreshable { await model.refresh() }
        }
    }
}

private struct TaskRows: View {
    let model: TaskListModel
    let edge: CGFloat
    let chosen: String?
    let listEnd: CGFloat
    let onOpen: (String) -> Void

    /// Another choice is read from its top.
    var body: some View {
        ScrollViewReader { list in
            rows
                .onChange(of: [model.state.filter.name, model.state.query]) {
                    if let first = model.state.sections.first { list.scrollTo(first.group, anchor: .top) }
                }
        }
    }

    private var rows: some View {
        let state = model.state
        return List {
            ForEach(Array(state.sections.enumerated()), id: \.element.group) { i, section in
                HStack(spacing: 12) {
                    Text(Texts.shared.title(group: section.group))
                        .font(Face.section)
                        .tracking(-0.4)
                        .foregroundStyle(section.group == .overdue ? Palette.late : Palette.text)
                        .fixedSize()
                        .accessibilityAddTraits(.isHeader)
                    Spacer(minLength: 0)
                    if i == 0, !state.updated.isEmpty { Text(state.updated).font(Face.caption).foregroundStyle(Palette.muted).multilineTextAlignment(.trailing) }
                }
                    .padding(.top, i == 0 ? 11 : 14)
                    .padding(.horizontal, edge)
                    .plainRow()
                    .id(section.group)
                ForEach(section.rows, id: \.id) { row in
                    TaskRowView(row: row, edge: edge, chosen: row.id == chosen, onToggle: { model.toggle(row.id) }, onOpen: { onOpen(row.id) })
                        .plainRow()
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .contentMargins(.bottom, listEnd, for: .scrollContent)
        .environment(\.defaultMinListRowHeight, 1)
        .animation(.snappy(duration: 0.3), value: state.sections)
        .refreshable { await model.refresh() }
    }
}

/// One row: the message fills the space beside the button, so neither has to move for the other.
private struct Floating: View {
    let model: TaskListModel
    @State private var adding = false

    var body: some View {
        HStack(spacing: 12) {
            NoticeBar(words: model.state.notice, onUndo: model.state.canUndo ? { model.undo() } : nil).frame(maxWidth: .infinity)
            if !model.state.searching { AddButton { adding = true } }
        }
        .sheet(isPresented: $adding) { OwnTaskSheet(model: model, id: nil) }
    }
}

/// One short message, with "Urungkan" when it can be taken back.
struct NoticeBar: View {
    let words: String
    let onUndo: (() -> Void)?

    var body: some View {
        ZStack {
            if !words.isEmpty {
                HStack(spacing: 4) {
                    Text(words).font(Face.toast).foregroundStyle(Palette.toastText).padding(.vertical, 8)
                    Spacer(minLength: 0)
                    if let onUndo {
                        Button(Texts.shared.UNDO, action: onUndo)
                            .font(Face.toastAction)
                            .foregroundStyle(Palette.toastAction)
                            // In the narrow list of an upright iPad the message gives way, never the word to tap.
                            .fixedSize()
                            .padding(.horizontal, 12)
                            .frame(minHeight: 50)
                    }
                }
                .frame(minHeight: 50)
                .padding(.leading, 18)
                .padding(.trailing, 6)
                .background(Palette.toast, in: .rect(cornerRadius: 20))
                .overlay { RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.toastLine, lineWidth: 1) }
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.snappy(duration: 0.25), value: words)
    }
}

extension View {
    func plainRow() -> some View {
        listRowInsets(EdgeInsets())
            .listRowSeparator(.hidden)
            .listRowBackground(Color.clear)
    }
}

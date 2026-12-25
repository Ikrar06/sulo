import Shared
import SwiftUI

private enum NewsAsk: String, Identifiable {
    case filter, notices
    var id: String { rawValue }
}

/// "Kabar" on an iPhone, pushed over Hari ini.
struct NewsScreen: View {
    let model: NewsModel
    let onOpen: (NewsRow) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var asked: NewsAsk?

    var body: some View {
        NewsSpace(model: model, edge: 22, chosen: nil, onOpen: onOpen)
            .safeAreaInset(edge: .top, spacing: 0) {
                SkyHead(gap: 19) {
                    HStack(alignment: .top, spacing: 8) {
                        NewsTitle(state: model.state)
                        Spacer(minLength: 0)
                        GlassButton(icon: "close", label: NewsTexts.shared.CLOSE) { dismiss() }
                    }
                    .padding(.leading, 24)
                    .padding(.trailing, 20)
                } controls: {
                    if model.state.shows != .noneYet {
                        NewsControls(state: model.state, onFilter: { asked = .filter }, onNotices: { asked = .notices }).padding(.horizontal, 22)
                    }
                }
            }
            .background(Palette.page)
            .background(SwipeBack())
            .modifier(NewsAsks(model: model, asked: $asked))
    }
}

private struct NewsAsks: ViewModifier {
    let model: NewsModel
    @Binding var asked: NewsAsk?

    func body(content: Content) -> some View {
        content.sheet(item: $asked) {
            switch $0 {
            case .filter: NewsFilterSheet(model: model)
            case .notices: NewsNoticesSheet(model: model)
            }
        }
    }
}

struct NewsTitle: View {
    let state: NewsState

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(NewsTexts.shared.TITLE).font(Face.large).tracking(-2).accessibilityAddTraits(.isHeader)
                // Figma sets the line as tall as the letters; the font asks for 9 points more.
                .padding(.vertical, -4.5)
            Arriving(loading: state.shows == .loading) { CountSkeleton(width: 113) } content: { Text(state.count).font(Face.count) }
        }
        .foregroundStyle(Palette.text)
    }
}

/// The iPad's left panel; its title stands on the sky above it.
struct NewsPanel: View {
    let model: NewsModel
    let chosen: String?
    let onOpen: (NewsRow) -> Void
    @State private var asked: NewsAsk?

    var body: some View {
        VStack(spacing: 0) {
            if model.state.shows != .noneYet {
                NewsControls(state: model.state, onFilter: { asked = .filter }, onNotices: { asked = .notices }).padding(.horizontal, 24).padding(.top, 18)
            }
            NewsSpace(model: model, edge: 24, chosen: chosen, onOpen: onOpen)
        }
        .background(Palette.page)
        .modifier(NewsAsks(model: model, asked: $asked))
    }
}

private struct NewsSpace: View {
    let model: NewsModel
    let edge: CGFloat
    let chosen: String?
    let onOpen: (NewsRow) -> Void

    var body: some View {
        Arriving(loading: model.state.shows == .loading) { NewsBones(edge: edge) } content: { read }
    }

    @ViewBuilder private var read: some View {
        switch model.state.shows {
        case .loading: EmptyView()
        case .list: list
        case .noMatch: middle { NewsNoMatch(hint: model.state.noMatch) { model.filter(nil, nil) } }
        default: middle { EmptyWords(art: "notice-glass", title: NewsTexts.shared.NONE_TITLE, hint: NewsTexts.shared.NONE_HINT, hintWidth: 250) { EmptyView() } }
        }
    }

    private func middle(@ViewBuilder _ words: @escaping () -> some View) -> some View {
        GeometryReader { space in
            ScrollView {
                words()
                    .padding(.horizontal, 24)
                    .padding(.top, 16)
                    .padding(.bottom, 80)
                    .frame(maxWidth: .infinity, minHeight: space.size.height)
            }
            .scrollBounceBehavior(.always)
            .refreshable { await model.refresh() }
        }
    }

    private var list: some View {
        List {
            ForEach(Array(model.state.sections.enumerated()), id: \.element.title) { i, section in
                NewsHeading(title: section.title, edge: edge, first: i == 0, onMarkAll: i == 0 && model.state.unread ? { model.markAll() } : nil)
                    .plainRow()
                ForEach(section.rows, id: \.id) { row in
                    NewsLine(row: row, edge: edge, chosen: row.id == chosen) { onOpen(row) }
                        .plainRow()
                        .swipeToRead(row.unread) { model.markRead(row.id) }
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .contentMargins(.bottom, 24, for: .scrollContent)
        .environment(\.defaultMinListRowHeight, 1)
        .refreshable { await model.refresh() }
        .overlay(alignment: .bottom) { NewsNotice(model: model).padding(.horizontal, edge).padding(.bottom, 14) }
    }
}

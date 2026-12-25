import Shared
import SwiftUI

/// What is chosen here counts only after "Tampilkan", so the list behind it does not jump with every tap.
struct NewsFilterSheet: View {
    let model: NewsModel
    @Environment(\.dismiss) private var dismiss
    @State private var category: NewsCategory?
    @State private var course: String?

    init(model: NewsModel) {
        self.model = model
        _category = State(initialValue: model.state.category)
        _course = State(initialValue: model.state.courseId)
    }

    var body: some View {
        let texts = NewsTexts.shared
        SheetBody(title: texts.FILTER) {
            VStack(alignment: .leading, spacing: 16) {
                Labelled(label: texts.KIND) {
                    Flow(spacing: 8) {
                        Chip(name: texts.label(category: nil), on: category == nil) { category = nil }
                        ForEach(NewsCategory.entries, id: \.self) { item in Chip(name: texts.label(category: item), on: category == item) { category = item } }
                    }
                }
                if !model.state.courses.isEmpty {
                    Labelled(label: texts.COURSE) {
                        Flow(spacing: 8) {
                            Chip(name: texts.ALL, on: course == nil) { course = nil }
                            ForEach(model.state.courses, id: \.id) { item in Chip(name: item.name, on: course == item.id) { course = item.id } }
                        }
                    }
                }
            }
            EmberButton(label: texts.SHOW) {
                model.filter(category, course)
                dismiss()
            }
            .padding(.top, 20)
            if model.state.category != nil || model.state.courseId != nil {
                PlainButton(label: texts.CLEAR) {
                    model.filter(nil, nil)
                    dismiss()
                }
                .padding(.top, 4)
            }
        }
        .sensoryFeedback(.selection, trigger: category)
        .sensoryFeedback(.selection, trigger: course)
    }
}

/// One of several to choose from, in a sheet.
struct Chip: View {
    let name: String
    let on: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(name).font(Face.time).lineLimit(1).truncationMode(.middle)
                .foregroundStyle(on ? Palette.onChosen : Palette.text)
                .padding(.horizontal, 15)
                .frame(minHeight: 41)
                .background(on ? Palette.chosen : Palette.sheetCard, in: .capsule)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Side by side for as long as they fit, then on the next line. One that is wider than the line is cut to it.
struct Flow: Layout {
    let spacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        let spots = place(subviews, width)
        return CGSize(width: width.isFinite ? width : spots.map(\.maxX).max() ?? 0, height: spots.map(\.maxY).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        for (view, spot) in zip(subviews, place(subviews, bounds.width)) {
            view.place(at: CGPoint(x: bounds.minX + spot.minX, y: bounds.minY + spot.minY), proposal: ProposedViewSize(spot.size))
        }
    }

    private func place(_ subviews: Subviews, _ width: CGFloat) -> [CGRect] {
        var spots: [CGRect] = []
        var x: CGFloat = 0, y: CGFloat = 0, line: CGFloat = 0
        for view in subviews {
            var size = view.sizeThatFits(.unspecified)
            size.width = min(size.width, width)
            if x > 0, x + size.width > width {
                x = 0
                y += line + spacing
                line = 0
            }
            spots.append(CGRect(origin: CGPoint(x: x, y: y), size: size))
            x += size.width + spacing
            line = max(line, size.height)
        }
        return spots
    }
}

/// Which news may also come as a notification. Every switch counts at once.
struct NewsNoticesSheet: View {
    let model: NewsModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: NewsTexts.shared.NOTICES) {
            ForEach(model.state.notices, id: \.title) { notice in
                Toggle(isOn: Binding(get: { notice.on }, set: { model.notify(notice.category, $0) })) {
                    RowWords(title: notice.title, line: notice.hint)
                }
                .toggleStyle(SuloSwitch())
                .frame(minHeight: 57)
            }
            Text(NewsTexts.shared.NOTICES_NOTE).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 8)
            SoftButton(label: NewsTexts.shared.DONE, ground: Palette.sheetCard) { dismiss() }.padding(.top, 16)
        }
    }
}

private struct ArticleWords: View {
    let article: NewsArticle

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            if !article.author.isEmpty { Text(article.author).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text) }
            Text(article.line).font(Face.caption).foregroundStyle(Palette.muted)
            if !article.body.isEmpty { Text(article.body).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.text).padding(.top, 14) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// An announcement or a message from Sulo, read on an iPhone.
struct NewsArticleSheet: View {
    let article: NewsArticle
    let onLink: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: article.title) {
            ArticleWords(article: article)
            if !article.link.isEmpty {
                SoftButton(label: Texts.shared.OPEN_SIKOLA, icon: "external", ground: Palette.sheetCard) {
                    onLink()
                    dismiss()
                }
                .padding(.top, 20)
            }
        }
    }
}

/// The same on the iPad's right sheet.
struct NewsArticlePanel: View {
    let article: NewsArticle
    let onMissing: (String) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(article.title).font(Face.title).tracking(-1.1).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader).padding(.bottom, 14)
                ArticleWords(article: article)
                if !article.link.isEmpty {
                    SoftButton(label: Texts.shared.OPEN_SIKOLA, icon: "external") { openOnSikola(article.link, onMissing) }.padding(.top, 24)
                }
            }
            .padding(.horizontal, 32)
            .padding(.vertical, 31)
        }
        .frame(maxWidth: .infinity)
        .background(Palette.page)
    }
}

/// Holds the sheet in which one is read; also over Hari ini.
struct NewsReading: ViewModifier {
    let model: NewsModel
    @Binding var reading: String?
    let onMissing: (String) -> Void
    /// Opened only once the sheet is gone.
    @State private var link: String?

    func body(content: Content) -> some View {
        content.sheet(isPresented: Binding(get: { reading != nil }, set: { if !$0 { reading = nil } }), onDismiss: {
            guard let link else { return }
            self.link = nil
            openOnSikola(link, onMissing)
        }) {
            if let article = reading.flatMap(model.article) { NewsArticleSheet(article: article) { link = article.link } }
        }
    }
}

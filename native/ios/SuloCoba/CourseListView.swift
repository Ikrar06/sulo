import Shared
import SwiftUI

/// "Kuliah" alone on an iPhone: its sky, title and scan buttons stay on top, the rows scroll under them.
struct CourseListScreen: View {
    let model: CourseModel
    let onOpen: (String) -> Void
    let onOthers: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        CourseSpace(model: model, edge: 22, chosen: nil, othersChosen: false, onOpen: onOpen, onOthers: onOthers, onMissing: onMissing)
            .safeAreaInset(edge: .top, spacing: 0) {
                VStack(spacing: 23) {
                    CourseListTitle(state: model.state, avatar: true, onMissing: onMissing).padding(.leading, 24).padding(.trailing, 20)
                    if model.state.scanOn { ScanButtons(onMissing: onMissing).padding(.horizontal, 22) }
                }
                .padding(.top, 11)
                .background {
                    // The buttons hang 11 under the sky; behind them the page's own colour hides the rows.
                    Palette.page
                        .overlay {
                            Color.clear
                                .overlay { Image("SkyShort").resizable().scaledToFill() }
                                .clipped()
                                .padding(.bottom, model.state.scanOn ? 11 : 0)
                        }
                        .ignoresSafeArea(edges: .top)
                        .accessibilityHidden(true)
                }
            }
            .overlay(alignment: .bottom) { NoticeBar(words: model.state.notice, onUndo: nil).padding(.horizontal, 22).padding(.bottom, 14) }
            .background(Palette.page)
    }
}

/// The iPad's left panel; its title stands on the sky above it.
struct CourseListPanel: View {
    let model: CourseModel
    let chosen: String?
    let othersChosen: Bool
    let onOpen: (String) -> Void
    let onOthers: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        VStack(spacing: 0) {
            if model.state.scanOn { ScanButtons(onMissing: onMissing).padding(.horizontal, 24).padding(.top, 22) }
            CourseSpace(model: model, edge: 24, chosen: chosen, othersChosen: othersChosen, onOpen: onOpen, onOthers: onOthers, onMissing: onMissing)
        }
        .overlay(alignment: .bottom) { NoticeBar(words: model.state.notice, onUndo: nil).padding(20) }
        .background(Palette.page)
    }
}

struct CourseListTitle: View {
    let state: CourseListState
    let avatar: Bool
    let onMissing: (String) -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            VStack(alignment: .leading, spacing: 6) {
                Text(CourseTexts.shared.TITLE).font(Face.large).tracking(-2).accessibilityAddTraits(.isHeader)
                    // Figma sets the line as tall as the letters; the font asks for 9 points more.
                    .padding(.vertical, -4.5)
                Arriving(loading: state.shows == .loading) { CountSkeleton(width: 155) } content: { Text(state.count).font(Face.count) }
            }
            .foregroundStyle(Palette.text)
            Spacer(minLength: 0)
            if avatar { Avatar(initial: "I") { onMissing("Halaman Kamu") } }
        }
    }
}

/// The space under the scan buttons: the skeleton, the courses, or the words when none is followed.
private struct CourseSpace: View {
    let model: CourseModel
    let edge: CGFloat
    let chosen: String?
    let othersChosen: Bool
    let onOpen: (String) -> Void
    let onOthers: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        if model.state.shows == .noneYet { empty } else { list }
    }

    private var empty: some View {
        GeometryReader { space in
            ScrollView {
                EmptyWords(art: "material-glass", title: CourseTexts.shared.NONE_TITLE, hint: CourseTexts.shared.noneHint(canChoose: model.state.canChoose)) {
                    if model.state.canChoose {
                        EmberButton(label: CourseTexts.shared.CHOOSE, height: 47, action: onOthers).fixedSize().padding(.top, 4)
                    }
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 16)
                .frame(maxWidth: .infinity, minHeight: space.size.height)
            }
            .scrollBounceBehavior(.always)
            .refreshable { await model.refresh() }
        }
    }

    private var list: some View {
        ScrollView {
            VStack(spacing: 0) {
                SectionLine(title: CourseTexts.shared.SEMESTER, end: CourseTexts.shared.PERCENT_NOTE).padding(.horizontal, edge).padding(.top, 14)
                if model.state.shows == .loading {
                    CourseRowsSkeleton(edge: edge).transition(.opacity)
                } else {
                    ForEach(model.state.rows, id: \.id) { row in
                        CourseRowView(row: row).asRow(edge, chosen: row.id == chosen) { onOpen(row.id) }
                    }
                    if !model.state.othersLabel.isEmpty { others }
                }
                study
            }
            .padding(.bottom, 20)
            .animation(.snappy(duration: 0.3), value: model.state.rows.map(\.id))
        }
        .refreshable { if model.state.shows != .loading { await model.refresh() } }
    }

    private var others: some View {
        HStack(spacing: 13) {
            Text(model.state.othersLabel).font(Face.row).tracking(-0.3).foregroundStyle(Palette.muted)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
            Chevron()
        }
        .frame(minHeight: 44)
        .asRow(edge, chosen: othersChosen, action: onOthers)
    }

    private var study: some View {
        HStack(spacing: 13) {
            Image("grade-glass").resizable().frame(width: 46, height: 46).accessibilityHidden(true)
            RowWords(title: CourseTexts.shared.STUDY, line: CourseTexts.shared.STUDY_HINT)
            Chevron()
        }
        .frame(minHeight: 65)
        .asRow(edge, chosen: false) { onMissing(CourseTexts.shared.STUDY) }
    }
}

private struct Chevron: View {
    var body: some View {
        Image("next").resizable().frame(width: 18, height: 18).foregroundStyle(Palette.text).accessibilityHidden(true)
    }
}

private struct CourseRowView: View {
    let row: CourseRow

    var body: some View {
        HStack(spacing: 13) {
            CourseTile(initials: row.initials, color: row.color)
            RowWords(title: row.name, line: row.line)
            if row.fresh { Mark(label: CourseTexts.shared.FRESH, ground: Palette.tick, ink: .white) }
            if let percent = row.percent { PercentRing(id: row.id, percent: percent.intValue) }
        }
        .frame(minHeight: 65)
    }
}

private extension View {
    /// The whole width is touched; the row whose page stands beside the list has a grey ground.
    func asRow(_ edge: CGFloat, chosen: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            padding(.horizontal, edge)
                .background {
                    if chosen { RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Palette.card).padding(.horizontal, 12) }
                }
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }
}

import Shared
import SwiftUI

/// The two filters and the bell. Both filters open the same sheet.
struct NewsControls: View {
    let state: NewsState
    let onFilter: () -> Void
    let onNotices: () -> Void

    var body: some View {
        // The pills get every point beside the bell: on the iPad's narrow list "Semua kuliah" only just fits.
        HStack(spacing: 0) {
            ViewThatFits(in: .horizontal) {
                pills(state.categoryLabel, state.courseLabel)
                pills(state.category == nil ? NewsTexts.shared.KINDS_SHORT : state.categoryLabel, state.courseId == nil ? NewsTexts.shared.COURSES_SHORT : state.courseLabel)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: onNotices) {
                Image("bell").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                    .frame(width: 40, height: 40)
                    .background(Palette.card, in: .circle)
                    .frame(width: 44, height: 44, alignment: .trailing)
                    .contentShape(.rect)
            }
            .buttonStyle(PressStyle())
            .accessibilityLabel(NewsTexts.shared.NOTICES)
            // Two long names share the room, so the bell always stays in sight.
            .layoutPriority(1)
        }
    }

    private func pills(_ kind: String, _ course: String) -> some View {
        HStack(spacing: 8) {
            DropPill(label: kind, action: onFilter)
            if !state.courses.isEmpty || state.shows == .loading { DropPill(label: course, action: onFilter) }
        }
    }
}

private struct DropPill: View {
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Text(label).font(Face.time).lineLimit(1).truncationMode(.middle)
                Image("down").resizable().frame(width: 16, height: 16).accessibilityHidden(true)
            }
            .foregroundStyle(Palette.text)
            .padding(.horizontal, 14)
            .frame(minHeight: 38)
            .background(Palette.card, in: .capsule)
            // The pill is 38 high; the touch area around it is 44.
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint(NewsTexts.shared.FILTER)
    }
}

/// A day's heading. The first one also carries "Tandai dibaca", which reaches past the heading's own height.
struct NewsHeading: View {
    let title: String
    let edge: CGFloat
    let first: Bool
    let onMarkAll: (() -> Void)?

    var body: some View {
        HStack(spacing: 4) {
            Text(title).font(Face.section).tracking(-0.4).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            if let onMarkAll {
                Button(action: onMarkAll) {
                    Text(NewsTexts.shared.MARK_ALL).font(Face.timeDone).foregroundStyle(Palette.muted).padding(.horizontal, 8).frame(minHeight: 44).contentShape(.rect)
                }
                .buttonStyle(.plain)
                .padding(.vertical, -11)
            }
        }
        .padding(.leading, edge)
        .padding(.trailing, edge - 8)
        .padding(.top, first ? 11 : 14)
    }
}

struct NewsLine: View {
    let row: NewsRow
    let edge: CGFloat
    let chosen: Bool
    let onOpen: () -> Void

    var body: some View {
        if row.opens == .nothing {
            words.padding(.horizontal, edge).accessibilityElement(children: .combine)
        } else {
            words.asRow(edge, chosen: chosen, action: onOpen)
        }
    }

    private var words: some View {
        HStack(spacing: 13) {
            Image(row.icon.art).resizable().scaledToFit().frame(width: 46, height: 46).accessibilityHidden(true)
            RowWords(title: row.title, line: row.line)
            if row.unread { Circle().fill(Palette.due).frame(width: 10, height: 10).accessibilityElement().accessibilityLabel(NewsTexts.shared.UNREAD) }
        }
        .frame(minHeight: 62)
    }
}

extension View {
    /// For a row of a `List`: swiped left, an unread one is read. The system offers the same to VoiceOver.
    func swipeToRead(_ unread: Bool, action: @escaping () -> Void) -> some View {
        swipeActions(edge: .trailing, allowsFullSwipe: true) {
            if unread { Button(NewsTexts.shared.READ, action: action).tint(Palette.done) }
        }
    }
}

/// "Ditandai dibaca", with the way back.
struct NewsNotice: View {
    let model: NewsModel

    var body: some View { NoticeBar(words: model.state.notice, onUndo: model.state.canUndo ? { model.undo() } : nil) }
}

/// The page's own shape while nothing has been read yet.
struct NewsBones: View {
    let edge: CGFloat

    var body: some View {
        // Scrollable like the list that takes its place: without a scroll view the pushed page stands 13 points higher.
        ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(NewsSkeleton.shared.groups.enumerated()), id: \.offset) { i, rows in
                        HStack {
                            bone(i == 0 ? 56 : 104, 13)
                            Spacer(minLength: 0)
                            if i == 0 { bone(93, 10) }
                        }
                        .frame(height: 24)
                        .padding(.top, i == 0 ? 11 : 14)
                        ForEach(Array(rows.enumerated()), id: \.offset) { _, row in line(row) }
                    }
                }
                .padding(.horizontal, edge)
        }
            .scrollDisabled(true)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(NewsTexts.shared.LOADING)
    }

    private func line(_ row: NewsBone) -> some View {
        HStack(spacing: 0) {
            Bone(width: 42, height: 42, tone: Palette.bone, light: Palette.boneLight, radius: 13).padding(.leading, 2).padding(.trailing, 15)
            VStack(alignment: .leading, spacing: 8.5) {
                bone(CGFloat(row.title), 12)
                bone(CGFloat(row.line), 10)
            }
            Spacer(minLength: 0)
            if row.dot { bone(10, 10) }
        }
        .frame(height: 62)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat) -> Bone { Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight) }
}

/// Nothing under these filters.
struct NewsNoMatch: View {
    let hint: String
    let onClear: () -> Void

    var body: some View {
        VStack(spacing: 8) {
            Text(NewsTexts.shared.NO_MATCH).font(Face.emptyTitle).tracking(-0.7).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
            Text(hint).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
            Button(action: onClear) {
                Text(NewsTexts.shared.CLEAR).font(Face.row).foregroundStyle(Palette.text)
                    .padding(.horizontal, 24)
                    .frame(minHeight: 47)
                    .background(Palette.card, in: .rect(cornerRadius: 26))
            }
            .buttonStyle(PressStyle())
            .padding(.top, 8)
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: 300)
    }
}

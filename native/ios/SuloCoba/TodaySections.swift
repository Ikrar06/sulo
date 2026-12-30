import Shared
import SwiftUI

private let sectionGap: CGFloat = 22

/// Everything under the lead. A part with nothing to say is not there at all.
struct TodaySections: View {
    let state: TodayState
    let calls: TodayCalls
    let edge: CGFloat
    let wide: Bool
    var inFour = false

    var body: some View {
        VStack(alignment: .leading, spacing: sectionGap) {
            if state.held { HeldCard { calls.model.today.waveHeld() }.padding(.horizontal, edge) }
            if let account = calls.model.auto.needsPassword { AutoCard(account: account, auto: calls.model.auto).padding(.horizontal, edge) }
            if let row = state.notice {
                NoticeRowView(row: row, onPress: { calls.press($0) }, onClose: { calls.model.notices.close(row) }).id(row.id).padding(.horizontal, edge)
            }
            if let krs = state.krs { Readiness(part: krs, edge: edge) }
            if let part = state.upcoming { upcoming(part) }
            if state.noTasks {
                EmptyWords(art: "tasks-glass", title: TodayTexts.shared.EMPTY_TITLE, hint: TodayTexts.shared.EMPTY_HINT) { EmptyView() }
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, edge)
                    .padding(.vertical, 14)
            } else if !state.unfinished.isEmpty {
                unfinished
            }
            if !state.needs.isEmpty { needs }
            if !state.study.isEmpty || (wide && state.semester != nil) { StudyPart(state: state, calls: calls, edge: edge, wide: wide, inFour: inFour) }
            if let semester = state.semester { SemesterView(part: semester, tiles: !wide).padding(.horizontal, edge) }
            if !wide { DaysPart(state: state, calls: calls).padding(.horizontal, edge) }
            if !state.news.isEmpty { news }
        }
    }

    private func upcoming(_ part: Upcoming) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            SectionLine(title: part.title, end: part.count).padding(.horizontal, edge)
            ForEach(Array(part.rows.enumerated()), id: \.element.id) { i, row in
                TimedLine(clock: row.time, title: row.title, words: row.line, kind: row.kind, edge: edge, first: i == 0, last: i == part.rows.count - 1) {
                    calls.calendar.open(row.opens, row.target)
                } inside: {
                    if row.kind == .deadline {
                        Mark(label: TodayTexts.shared.DEADLINE, ground: Palette.dueGround, ink: Palette.dueInk)
                    } else {
                        Mark(label: TodayTexts.shared.CLASS, ground: Palette.card, ink: Palette.body)
                    }
                } beside: {}
            }
        }
    }

    private var unfinished: some View {
        VStack(alignment: .leading, spacing: 0) {
            LineWithLink(title: TodayTexts.shared.UNFINISHED, link: state.allLabel, edge: edge) { calls.toTab(tasksPlace) }
            ForEach(state.unfinished, id: \.id) { row in
                TaskRowView(row: row, edge: edge, chosen: false, onToggle: { calls.model.today.finish(row.id) }, onOpen: { calls.calendar.toTask(row.id) })
            }
        }
        .animation(.snappy(duration: 0.3), value: state.unfinished.map(\.id))
    }

    private var needs: some View {
        VStack(alignment: .leading, spacing: 4) {
            SectionLine(title: TodayTexts.shared.NEEDS)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 16), count: wide && inFour ? 2 : 1), spacing: 0) {
                ForEach(state.needs, id: \.title) { row in IconRow(icon: row.icon, title: row.title, line: row.line) { calls.act(row.action) } }
            }
        }
        .padding(.horizontal, edge)
    }

    private var news: some View {
        VStack(alignment: .leading, spacing: 0) {
            LineWithLink(title: TodayTexts.shared.NEWS, link: TodayTexts.shared.ALL, edge: edge) { calls.toNews(nil) }
            // Only a `List` has the system's swipe, and it does not know its own height: the same rows, unseen, give it.
            VStack(spacing: 0) { newsRows }
                .hidden()
                .overlay {
                    List { newsRows }
                        .listStyle(.plain)
                        .scrollContentBackground(.hidden)
                        .environment(\.defaultMinListRowHeight, 1)
                        .scrollDisabled(true)
                }
        }
    }

    private var newsRows: some View {
        ForEach(state.news, id: \.id) { row in
            IconRow(icon: row.icon, title: row.title, line: row.line) { calls.toNews(row) }
                .padding(.horizontal, edge)
                .plainRow()
                .swipeToRead(row.unread) { calls.model.news.markRead(row.id) }
        }
    }
}

/// A heading whose quiet words lead to all of it.
struct LineWithLink: View {
    let title: String
    let link: String
    let edge: CGFloat
    let action: () -> Void

    var body: some View {
        HStack(spacing: 4) {
            Text(title).font(Face.section).tracking(-0.4).foregroundStyle(Palette.text).fixedSize(horizontal: false, vertical: true).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            Button(action: action) {
                Text(link).font(Face.timeDone).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true).padding(.horizontal, 8).frame(minHeight: 44).contentShape(.rect)
            }
            .buttonStyle(.plain)
            // Two headings can both lead to "Lihat semua".
            .accessibilityLabel("\(link), \(title)")
        }
        .padding(.leading, edge)
        .padding(.trailing, edge - 8)
        .padding(.vertical, -2)
    }
}

/// A glass icon with a name and a line: something to look after, or something new.
private struct IconRow: View {
    let icon: TodayIcon
    let title: String
    let line: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                Image(icon.art).resizable().frame(width: 46, height: 46).accessibilityHidden(true)
                RowWords(title: title, line: line)
            }
            .frame(minHeight: 62)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

/// The way to an approved KRS, and the dates around it.
private struct Readiness: View {
    let part: KrsPart
    let edge: CGFloat

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: TodayTexts.shared.KRS, end: part.read).padding(.horizontal, edge).padding(.bottom, 6)
            ForEach(part.steps, id: \.title) { Step(step: $0).padding(.horizontal, edge) }
            Text(TodayTexts.shared.KRS_NOTE).font(Face.note).foregroundStyle(Palette.muted).padding(.horizontal, edge).padding(.top, 8)
            if !part.dates.isEmpty {
                SectionLine(title: TodayTexts.shared.DATES).padding(.horizontal, edge).padding(.top, sectionGap).padding(.bottom, 4)
                ForEach(part.dates, id: \.id) { DatedLine(row: $0, edge: edge) }
            }
        }
    }
}

private struct Step: View {
    let step: KrsStep

    var body: some View {
        let urgent = step.state == .action
        HStack(spacing: 14) {
            Group {
                switch step.state {
                case .done:
                    Circle().fill(Palette.stepDone).overlay { Image("check").resizable().frame(width: 15, height: 15).foregroundStyle(.white) }.accessibilityLabel("Beres")
                case .action: Circle().strokeBorder(Palette.due, lineWidth: 2.5).accessibilityHidden(true)
                default: Circle().fill(Palette.card).accessibilityHidden(true)
                }
            }
            .frame(width: 28, height: 28)
            VStack(alignment: .leading, spacing: 1) {
                Text(step.title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                Text(step.line).font(urgent ? Face.pill : Face.caption).foregroundStyle(urgent ? Palette.soon : Palette.muted)
            }
            .padding(.vertical, 6)
            Spacer(minLength: 0)
        }
        .frame(minHeight: 58)
        .accessibilityElement(children: .combine)
    }
}

/// The sheet's own shape while nothing has been read yet. The headings are known, so they stand there already.
struct SectionBones: View {
    let edge: CGFloat

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            DayBones(edge: edge, days: 1, spoken: true)
            SectionLine(title: TodayTexts.shared.UNFINISHED).padding(.horizontal, edge).padding(.top, sectionGap).padding(.bottom, 6)
            TaskBones(rows: 3).padding(.horizontal, edge)
            SectionLine(title: TodayTexts.shared.STUDY).padding(.horizontal, edge).padding(.top, sectionGap).padding(.bottom, 10)
            HStack(spacing: 12) {
                ForEach(0 ..< 2, id: \.self) { _ in
                    VStack(alignment: .leading, spacing: 12) {
                        bone(44, 10)
                        bone(74, 28)
                        bone(112, 10)
                    }
                    .padding(17)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Palette.card, in: .rect(cornerRadius: 26))
                }
            }
            .padding(.horizontal, edge)
            .accessibilityHidden(true)
        }
    }

    private func bone(_ width: CGFloat, _ height: CGFloat) -> Bone { Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight) }
}

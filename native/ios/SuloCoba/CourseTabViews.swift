import Shared
import SwiftUI

struct CourseTabBar: View {
    @Binding var tab: CourseTab

    var body: some View {
        let tabs = CourseTab.entries
        SlidingTabs(labels: tabs.map { CourseTexts.shared.tab(tab: $0) }, chosen: Int(tab.ordinal)) { tab = tabs[$0] }
    }
}

/// The chosen tab's inside; the page and the iPad's panel show the same.
struct CourseBody: View {
    let model: TaskListModel
    let course: CourseDetail
    let onTask: (String) -> Void
    let onMissing: (String) -> Void
    @State private var tab: CourseTab

    init(model: TaskListModel, course: CourseDetail, first: CourseTab, onTask: @escaping (String) -> Void, onMissing: @escaping (String) -> Void) {
        self.model = model
        self.course = course
        self.onTask = onTask
        self.onMissing = onMissing
        _tab = State(initialValue: first)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            CourseTabBar(tab: $tab).task(id: tab) { model.study.look(course.id, tab) }
            switch tab {
            case .tasks:
                let tasks = model.study.tasks(course.id, list: model.state)
                part(tasks.shows) { TasksTab(tasks: tasks, onToggle: model.toggle, onOpen: onTask) }
            case .attendance:
                part(course.attendanceShows) {
                    if let attendance = course.attendance { AttendanceTab(id: course.id, attendance: attendance, scanOn: model.study.state.scanOn) }
                }
            case .grades:
                part(course.gradesShow) { if let grades = course.grades { GradesTab(grades: grades) } }
            default:
                part(course.materialsShow) { MaterialsTab(study: model.study, course: course, onMissing: onMissing) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private func part(_ shows: PartShows, @ViewBuilder content: () -> some View) -> some View {
        Arriving(loading: shows == .loading) { CourseBodySkeleton() } content: {
            VStack(alignment: .leading, spacing: 0) { inside(shows, content: content) }
        }
        // Another tab is there at once; only bones fade into what they stood for.
        .id(tab)
    }

    @ViewBuilder
    private func inside(_ shows: PartShows, @ViewBuilder content: () -> some View) -> some View {
        switch shows {
        case .loading: EmptyView()
        case .ready: content()
        default:
            EmptyWords(art: art, title: CourseTexts.shared.emptyTitle(tab: tab, shows: shows), hint: CourseTexts.shared.emptyHint(tab: tab, shows: shows)) {
                if shows == .off {
                    SoftButton(label: Texts.shared.OPEN_SIKOLA, icon: "external") { openOnSikola(course.link, onMissing) }.fixedSize().padding(.top, 4)
                } else if shows == .failed {
                    SoftButton(label: EntryTexts.shared.AGAIN) { model.study.look(course.id, tab) }.fixedSize().padding(.top, 4)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.top, 72)
            .padding(.bottom, 24)
        }
    }

    private var art: String {
        switch tab {
        case .tasks: "tasks-glass"
        case .attendance: "attendance-glass"
        case .grades: "grade-glass"
        default: "material-glass"
        }
    }
}

/// Opens a page of SIKOLA's, or says that there is none in the trial.
@MainActor
func openOnSikola(_ link: String, _ onMissing: (String) -> Void) {
    guard !link.isEmpty, let url = URL(string: link) else { return onMissing(Texts.shared.OPEN_SIKOLA) }
    UIApplication.shared.open(url)
}

private struct MaterialsTab: View {
    let study: CourseModel
    let course: CourseDetail
    let onMissing: (String) -> Void

    var body: some View {
        ForEach(Array(course.weeks.enumerated()), id: \.offset) { i, week in
            SectionLine(title: week.title, end: week.fresh ? CourseTexts.shared.FRESH : "").padding(.top, i == 0 ? 18 : 14)
            ForEach(week.files, id: \.id) { file in row(file) }
        }
        if let attendance = course.attendance { AttendanceSummary(id: nil, attendance: attendance) }
    }

    private func row(_ file: CourseFile) -> some View {
        HStack(spacing: 13) {
            Button { open(file) } label: {
                HStack(spacing: 13) {
                    FileIcon(name: file.kind.icon).frame(width: 44, height: 44)
                    RowWords(title: file.name, line: file.line)
                }
                .frame(minHeight: 65)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            end(file)
        }
    }

    /// The whole row does what its end says; while a file is on its way only its button does something.
    private func open(_ file: CourseFile) {
        switch file.end {
        case .openPage: openOnSikola(file.link, onMissing)
        case .saved: show(file)
        case .save: study.save(course.id, file.id)
        default: break
        }
    }

    private func show(_ file: CourseFile) {
        guard let sulo else { return onMissing("Membuka materi") }
        Task {
            let path = try? await sulo.savedFile(fileId: file.id)
            if path == nil || !SavedFile.open(path: path!, name: file.name) { study.cannotOpen() }
        }
    }

    @ViewBuilder
    private func end(_ file: CourseFile) -> some View {
        if file.end == .openPage {
            Image("external").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted).accessibilityHidden(true)
        } else {
            FileEndButton(end: file.end, name: file.name, onSave: { study.save(course.id, file.id) }, onCancel: study.cancelSave)
        }
    }
}

private struct AttendanceSummary: View {
    /// The course where the bar fills the first time. Nil at the foot of Materi, where that would pass unseen.
    let id: String?
    let attendance: Attendance

    var body: some View {
        SectionLine(title: attendance.heading, end: attendance.count).padding(.top, 14)
        if !attendance.pieces.isEmpty {
            // The legend says the same in words, so the pieces are not read out one by one.
            FillOnce(id.map { "bar \($0)" }) { fill in
                let each = 0.7 / Double(attendance.pieces.count)
                HStack(spacing: 5) {
                    ForEach(Array(attendance.pieces.enumerated()), id: \.offset) { i, status in
                        Palette.track.frame(height: 24)
                            .overlay { status.piece.scaleEffect(x: fill, y: 1, anchor: .leading) }
                            .clipShape(.rect(cornerRadius: 8, style: .continuous))
                            // One light runs along the whole bar, from the first meeting to the last.
                            .animation(.linear(duration: each).delay(each * Double(i)), value: fill)
                    }
                }
            }
            .padding(.top, 8)
            .accessibilityHidden(true)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 16) { legend }
                VStack(alignment: .leading, spacing: 6) { legend }
            }
            .padding(.top, 10)
        }
    }

    private var legend: some View {
        ForEach(attendance.legend, id: \.label) { item in
            HStack(spacing: 7) {
                RoundedRectangle(cornerRadius: 3, style: .continuous).fill(item.status.piece).frame(width: 10, height: 10).accessibilityHidden(true)
                Text(item.label).font(Face.caption).foregroundStyle(Palette.muted).fixedSize()
            }
        }
    }
}

private struct AttendanceTab: View {
    let id: String
    let attendance: Attendance
    let scanOn: Bool

    var body: some View {
        AttendanceSummary(id: id, attendance: attendance)
        if scanOn { ScanButtons(courseId: id).padding(.top, 16) }
        SectionLine(title: CourseTexts.shared.MEETINGS).padding(.top, 18).padding(.bottom, 4)
        ForEach(attendance.meetings, id: \.id) { meeting in
            HStack(spacing: 13) {
                RowWords(title: meeting.title, line: meeting.remark.isEmpty ? meeting.line : "\(meeting.line)\n\(meeting.remark)")
                Mark(label: meeting.label, ground: meeting.status.mark.ground, ink: meeting.status.mark.ink)
            }
            .frame(minHeight: 52)
            .accessibilityElement(children: .combine)
        }
    }
}

private struct TasksTab: View {
    let tasks: CourseTasks
    let onToggle: (String) -> Void
    let onOpen: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if !tasks.open.isEmpty {
                SectionLine(title: CourseTexts.shared.TASKS_OPEN, end: tasks.openCount).padding(.top, 18)
                ForEach(tasks.open, id: \.id, content: row)
            }
            if !tasks.done.isEmpty {
                SectionLine(title: CourseTexts.shared.TASKS_DONE, end: tasks.doneCount).padding(.top, tasks.open.isEmpty ? 18 : 14)
                ForEach(tasks.done, id: \.id, content: row)
            }
        }
        .animation(.snappy(duration: 0.3), value: tasks.done.map(\.id))
        .sensoryFeedback(.impact(weight: .light), trigger: tasks.done.count)
    }

    private func row(_ task: CourseTaskRow) -> some View {
        HStack(spacing: 0) {
            Button { onToggle(task.id) } label: {
                TickRing(done: task.done).frame(width: 44).frame(minHeight: 54, maxHeight: .infinity).contentShape(.rect)
            }
            .buttonStyle(.plain)
            .padding(.leading, -9)
            .accessibilityLabel("Tandai \(task.name) selesai")
            .accessibilityAddTraits(task.done ? .isSelected : [])
            Button { onOpen(task.id) } label: {
                HStack(spacing: 12) {
                    RowWords(title: task.name, line: task.line)
                    if task.graded { Mark(label: CourseTexts.shared.GRADED, ground: Palette.goodGround, ink: Palette.goodInk) }
                    if !task.end.isEmpty { Text(task.end).font(Face.time).foregroundStyle(ink(task)) }
                }
                .padding(.leading, 4)
                .frame(minHeight: 54)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityHint("Buka rincian")
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private func ink(_ task: CourseTaskRow) -> Color {
        switch task.urgency {
        case .late: Palette.late
        case .soon: Palette.soon
        default: Palette.text
        }
    }
}

/// Covered each time the tab opens: shown only for as long as someone chose to look.
private struct GradesTab: View {
    let grades: CourseGrades
    @State private var shown = false
    @Environment(YouModel.self) private var you

    var body: some View {
        HStack(spacing: 12) {
            Text(shown ? CourseTexts.shared.GRADES_SHOWN : CourseTexts.shared.GRADES_HIDDEN).font(Face.time).foregroundStyle(Palette.text)
            Spacer(minLength: 0)
            Button { shown.toggle() } label: {
                Text(shown ? Texts.shared.GRADE_HIDE : CourseTexts.shared.GRADES_SHOW).font(Face.time).foregroundStyle(Palette.text)
                    .padding(.horizontal, 16)
                    .frame(minHeight: 41)
                    .background(Palette.pill, in: .capsule)
                    .padding(.vertical, 2)
                    .contentShape(.rect)
            }
            .buttonStyle(PressStyle())
        }
        .padding(.leading, 16)
        .padding(.trailing, 11)
        .frame(minHeight: 63)
        .background(Palette.card, in: .rect(cornerRadius: 22))
        .padding(.top, 16)
        .onChange(of: you.opensGrades, initial: true) { shown = you.opensGrades }
        SectionLine(title: CourseTexts.shared.GRADES, end: grades.count).padding(.top, 18).padding(.bottom, 2)
        ForEach(Array(grades.rows.enumerated()), id: \.offset) { _, row in
            HStack(spacing: 13) {
                RowWords(title: row.name, line: row.line)
                grade(row)
            }
            .frame(minHeight: 56)
            .accessibilityElement(children: .combine)
        }
        Text(grades.source).font(Face.note).foregroundStyle(Palette.muted).padding(.top, 10)
    }

    @ViewBuilder
    private func grade(_ row: GradeRow) -> some View {
        if row.grade.isEmpty {
            Text(CourseTexts.shared.NOT_GRADED).font(Face.timeDone).foregroundStyle(Palette.muted)
        } else if shown {
            Text(row.grade).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
        } else {
            HStack(spacing: 3.5) {
                ForEach(0 ..< 3, id: \.self) { _ in Circle().fill(Palette.muted).frame(width: 5, height: 5) }
            }
            .frame(height: 20)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(CourseTexts.shared.GRADES_HIDDEN)
        }
    }
}

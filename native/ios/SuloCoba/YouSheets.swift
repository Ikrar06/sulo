import AVFoundation
import Shared
import SwiftUI

enum YouSheet: String, Identifiable {
    case profile, textSize, watch, kinds, morning, quiet, sound, subscribe, eraseSaved, neosiaAuto, target, load, dropNeosia, dropSipakamase, leave, report, whatsNew
    var id: String { rawValue }
}

struct YouSheetView: View {
    let sheet: YouSheet
    let calls: YouCalls
    @Environment(\.dismiss) private var dismiss
    private var you: YouModel { calls.you }

    var body: some View {
        let texts = YouTexts.shared
        let settings = you.state.settings
        switch sheet {
        case .profile: ProfileSheet(you: you)
        case .textSize: textSize
        case .watch:
            WatchSheet()
        case .kinds: NewsNoticesSheet(model: calls.model.news)
        case .morning:
            TimesSheet(title: texts.MORNING, labels: [texts.MORNING_AT], times: [Int(settings.reminders.morning)], hint: texts.MORNING_HINT) { you.morningAt($0[0]) }
        case .quiet:
            TimesSheet(title: texts.QUIET, labels: [texts.FROM, texts.UNTIL], times: [Int(settings.reminders.quietFrom), Int(settings.reminders.quietUntil)]) { you.quietTimes($0[0], $0[1]) }
        case .sound: SoundSheet(you: you)
        case .subscribe: AcademicSheet(state: calls.model.calendar.state)
        case .eraseSaved: EraseSheet(title: texts.ERASE_SAVED, line: texts.ERASE_SAVED_LINE, button: texts.ERASE, action: you.forgetSaved)
        case .neosiaAuto:
            SheetBody(title: texts.NEOSIA_AUTO_TITLE) {
                YouWords(text: texts.NEOSIA_AUTO_INTRO).padding(.bottom, 16)
                IconPoints(points: texts.neosiaPoints)
                EmberButton(label: texts.TURN_ON) {
                    you.neosiaAuto(true)
                    dismiss()
                }
                .padding(.top, 20)
                PlainButton(label: texts.LATER) { dismiss() }.padding(.top, 6)
            }
        case .target: TargetSheet(you: you)
        case .load:
            let loads = texts.loads.map { ($0 as? KotlinInt)?.intValue }
            SheetBody(title: texts.LOAD) {
                ForEach(loads, id: \.self) { load in
                    RadioLine(title: texts.loadChoice(load: load.map { KotlinInt(int: Int32($0)) }), on: load == settings.mkpkLoad?.intValue) { you.mkpkLoad(load) }
                }
                PlainButton(label: texts.DONE) { dismiss() }.padding(.top, 10)
            }
        case .dropNeosia: drop(.neosia)
        case .dropSipakamase: drop(.sipakamase)
        case .leave: EraseSheet(title: texts.LEAVE_TITLE, line: texts.LEAVE_LINE, button: texts.LEAVE_AND_ERASE, action: you.signOut)
        case .report: ReportSheet(lines: you.report())
        case .whatsNew: whatsNew
        }
    }

    private func drop(_ account: Account) -> some View {
        let texts = YouTexts.shared
        return EraseSheet(title: "\(texts.disconnect(account: account))?", line: texts.disconnectLine(account: account), button: texts.DISCONNECT_AND_ERASE) { you.disconnect(account) }
    }

    /// Every tap counts at once: the words above, this sheet and the page behind it show what it does.
    private var textSize: some View {
        let texts = YouTexts.shared
        return SheetBody(title: texts.TEXT_SIZE) {
            TextSizeChoice(you: you)
            SoftButton(label: texts.DONE, ground: Palette.sheetCard) { dismiss() }.padding(.top, 12)
        }
    }

    private var whatsNew: some View {
        let texts = YouTexts.shared
        return SheetBody(title: texts.NEW_TITLE) {
            VStack(alignment: .leading, spacing: 12) {
                ForEach(texts.newThings, id: \.title) { thing in
                    HStack(spacing: 13) {
                        GlassPicture(art: thing.icon == .clock ? "clock-glass" : thing.icon == .task ? "send-glass" : "attendance-glass")
                        TwoLines(title: thing.title, hint: thing.line)
                    }
                }
            }
            EmberButton(label: texts.GOT_IT) { dismiss() }.padding(.top, 20)
            PlainButton(label: texts.ALL_NEW) {
                dismiss()
                openLink(texts.LINK_NEW)
            }
            .padding(.top, 6)
        }
    }
}

struct WatchSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = YouTexts.shared
        SheetBody(title: texts.WATCH) {
            IconPoints(points: texts.watchPoints(phone: .here))
            EmberButton(label: texts.GOT_IT) { dismiss() }.padding(.top, 20).padding(.bottom, 10)
        }
    }
}

/// How large the letters are, with a sample that shows it at once.
struct TextSizeChoice: View {
    let you: YouModel
    var ground = Palette.sheetCard

    var body: some View {
        let texts = YouTexts.shared
        let chosen = you.state.settings.textSize
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 1) {
                Text(texts.SAMPLE_TITLE).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                Text(texts.SAMPLE_LINE).font(Face.caption).foregroundStyle(Palette.muted)
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(ground, in: .rect(cornerRadius: 18))
            .padding(.bottom, 10)
            ForEach(TextSize.entries, id: \.self) { size in
                RadioLine(title: size.label, line: texts.sizeHint(size: size), on: size == chosen) { you.textSize(size) }
            }
        }
        .sensoryFeedback(.selection, trigger: chosen)
    }
}

/// Says what goes and what stays, before anything goes.
private struct EraseSheet: View {
    let title: String
    let line: String
    let button: String
    let action: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: title) {
            YouWords(text: line)
            SoftButton(label: button, ground: Palette.erase, ink: .white) {
                dismiss()
                action()
            }
            .padding(.top, 18)
            PlainButton(label: YouTexts.shared.CANCEL) { dismiss() }.padding(.top, 6)
        }
    }
}

private struct ProfileSheet: View {
    let you: YouModel
    @State private var name: String
    @State private var year: Int?
    @Environment(\.dismiss) private var dismiss

    init(you: YouModel) {
        self.you = you
        _name = State(initialValue: you.state.settings.nickname)
        _year = State(initialValue: you.state.settings.year?.intValue)
    }

    var body: some View {
        let texts = YouTexts.shared
        SheetBody(title: texts.EDIT) {
            VStack(alignment: .leading, spacing: 16) {
                Labelled(label: texts.NAME) {
                    TextField(texts.NAME, text: $name, prompt: Text(you.state.name).foregroundStyle(Palette.muted))
                        .font(Face.input).foregroundStyle(Palette.text).tint(Palette.text)
                        .textInputAutocapitalization(.words)
                        .submitLabel(.done)
                        .padding(.trailing, 16)
                        .fieldGround()
                        .onChange(of: name) { _, next in name = String(next.prefix(Int(YouStore.companion.MOST_NAME))) }
                }
                Labelled(label: texts.YEAR) {
                    Menu {
                        Picker(texts.YEAR, selection: $year) {
                            Text(texts.NO_YEAR).tag(Int?.none)
                            ForEach(you.years, id: \.self) { Text(verbatim: "\($0)").tag(Int?.some($0)) }
                        }
                    } label: {
                        HStack(spacing: 12) {
                            Text(verbatim: year.map { "\($0)" } ?? texts.NO_YEAR).font(Face.input).foregroundStyle(Palette.text)
                            Spacer(minLength: 0)
                            Image("down").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted)
                        }
                        .padding(.trailing, 16)
                        .fieldGround()
                        .contentShape(.rect)
                    }
                    .accessibilityLabel("\(texts.YEAR), \(year.map { "\($0)" } ?? texts.NO_YEAR)")
                }
            }
            YouWords(text: texts.PROFILE_HINT).padding(.top, 12)
            EmberButton(label: texts.SAVE) {
                you.saveProfile(name, year)
                dismiss()
            }
            .padding(.top, 18)
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 6)
        }
    }
}

/// One time or two, counted only after "Simpan". The system's own wheel unfolds under them.
private struct TimesSheet: View {
    let title: String
    let labels: [String]
    var hint = ""
    let onSave: ([Int]) -> Void
    @State private var times: [Int]
    @State private var picking: Int?
    @Environment(\.dismiss) private var dismiss

    init(title: String, labels: [String], times: [Int], hint: String = "", onSave: @escaping ([Int]) -> Void) {
        (self.title, self.labels, self.hint, self.onSave) = (title, labels, hint, onSave)
        _times = State(initialValue: times)
    }

    var body: some View {
        let texts = YouTexts.shared
        SheetBody(title: title) {
            HStack(spacing: 12) {
                ForEach(labels.indices, id: \.self) { i in
                    Labelled(label: labels[i]) {
                        Button { picking = picking == i ? nil : i } label: {
                            Text(CalendarPartsKt.clockLabel(minute: Int32(times[i]))).font(Face.input).foregroundStyle(Palette.text).fieldGround().contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(labels[i]), \(CalendarPartsKt.clockLabel(minute: Int32(times[i])))")
                    }
                }
            }
            if let picking {
                DatePicker(labels[picking], selection: clock(picking), displayedComponents: .hourAndMinute).datePickerStyle(.wheel).labelsHidden()
                    .frame(maxWidth: .infinity)
                    .environment(\.locale, Locale(identifier: "id_ID"))
                    .id(picking)
            }
            if !hint.isEmpty { YouWords(text: hint).padding(.top, 12) }
            EmberButton(label: texts.SAVE) {
                onSave(times)
                dismiss()
            }
            .padding(.top, 18)
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 6)
        }
        .animation(.snappy(duration: 0.25), value: picking)
    }

    /// Any day will do: only its hour and minute are read.
    private func clock(_ i: Int) -> Binding<Date> {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        return Binding(get: { calendar.date(bySettingHour: times[i] / 60, minute: times[i] % 60, second: 0, of: today) ?? today }, set: {
            let parts = calendar.dateComponents([.hour, .minute], from: $0)
            times[i] = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
        })
    }
}

private struct TargetSheet: View {
    let you: YouModel
    @State private var text: String
    @Environment(\.dismiss) private var dismiss

    init(you: YouModel) {
        self.you = you
        _text = State(initialValue: "\(you.state.settings.creditsAll)")
    }

    var body: some View {
        let texts = YouTexts.shared
        SheetBody(title: texts.TARGET) {
            Labelled(label: texts.TARGET_FIELD) {
                TextField(texts.TARGET_FIELD, text: $text).font(Face.input).foregroundStyle(Palette.text).tint(Palette.text).keyboardType(.numberPad)
                    .padding(.trailing, 16)
                    .fieldGround()
                    .onChange(of: text) { _, next in text = String(next.filter(\.isNumber).prefix(3)) }
            }
            YouWords(text: texts.TARGET_HINT).padding(.top, 12)
            EmberButton(label: texts.SAVE) {
                you.target(text)
                dismiss()
            }
            .disabled(!you.targetReady(text))
            .padding(.top, 18)
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 6)
        }
    }
}

/// Plays each one as it is tapped, and stays open so they can be compared.
private struct SoundSheet: View {
    let you: YouModel
    @State private var ear = NoticeEar()
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: YouTexts.shared.SOUND) {
            ForEach(NoticeSound.entries, id: \.self) { sound in
                RadioLine(title: sound.label, on: sound == you.state.settings.sound) {
                    you.sound(sound)
                    ear.play(sound)
                }
            }
            SoftButton(label: YouTexts.shared.DONE, ground: Palette.sheetCard) { dismiss() }.padding(.top, 12)
        }
        .onDisappear { ear.hush() }
    }
}

@MainActor
private final class NoticeEar {
    private var player: AVAudioPlayer?

    func play(_ sound: NoticeSound) {
        hush()
        if sound == .device {
            // iOS tells no app which sound the phone has for notifications; this is the system's own classic one. The notification itself uses the phone's.
            AudioServicesPlaySystemSound(1007)
        } else if !sound.file.isEmpty, let url = Bundle.main.url(forResource: sound.file, withExtension: "mp3") {
            try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
            player = try? AVAudioPlayer(contentsOf: url)
            player?.play()
        }
    }

    func hush() {
        player?.stop()
        player = nil
    }
}

private struct ReportSheet: View {
    let lines: [String]
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = YouTexts.shared
        SheetBody(title: texts.REPORT) {
            YouWords(text: texts.REPORT_INTRO).padding(.bottom, 14)
            VStack(alignment: .leading, spacing: 6) { ForEach(lines, id: \.self) { Text($0).font(Face.fact).foregroundStyle(Palette.text) } }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Palette.input, in: .rect(cornerRadius: 18))
            HStack(alignment: .top, spacing: 12) {
                Image("shield").resizable().frame(width: 21, height: 21).foregroundStyle(Palette.done).accessibilityHidden(true)
                Text(texts.REPORT_SAFE).font(Face.emptyHint).foregroundStyle(Palette.text)
            }
            .padding(.top, 14)
            EmberButton(label: texts.REPORT_SEND) {
                UIPasteboard.general.string = lines.joined(separator: "\n")
                dismiss()
                openLink(texts.LINK_ASK)
            }
            .padding(.top, 18)
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 6)
        }
    }
}

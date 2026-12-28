import Shared
import SwiftUI

/// The pages of the way in, in the order they go by. The questions share one, so their bar stays where it is.
private enum Stage { case introduction, accounts, preparing, questions, ready }

private extension EntryStep {
    var stage: Stage {
        switch self {
        case .opening, .deadlines, .reminded, .yours: .introduction
        case .accounts: .accounts
        case .preparing: .preparing
        case .ready, .finished: .ready
        default: .questions
        }
    }
}

/// From the opening to "Semua siap", over one sky that stays while the pages go by.
struct EntryScreen: View {
    let model: TaskListModel
    @State private var pictures = WayPictures()
    @State private var introduction = IntroductionSkies()
    @Environment(\.colorScheme) private var scheme
    @Environment(\.still) private var still
    private var entry: EntryModel { model.entry }

    var body: some View {
        GeometryReader { space in
            let edges = space.safeAreaInsets
            let full = CGSize(width: space.size.width + edges.leading + edges.trailing, height: space.size.height + edges.top + edges.bottom)
            let way = Way(hour: model.sky.hour, wide: full.width >= Way.wideFrom, dark: scheme == .dark)
            ZStack { stage(way).transition(passing(space.size.width)) }
                .frame(width: space.size.width, height: space.size.height)
                // Behind the page and not beside it: the sky is as large as the whole screen and would push the page down.
                .background {
                    Color("opening").overlay { SkyClimb(clock: entry.opening, pictures: pictures, way: way, size: full, top: edges.top) }.ignoresSafeArea()
                }
            .task(id: way) {
                // The three large pictures of the way up are read before Sulo hops, not while it is in the air.
                await pictures.load(way)
                entry.opening.run(still: still)
            }
        }
        .onChange(of: entry.opening.onHand, initial: true) { if entry.opening.onHand, entry.state.step == .opening { entry.next() } }
        .onChange(of: lightClock, initial: true) { model.sky.entryLight = lightClock }
        .onDisappear {
            model.sky.entryLight = nil
            pictures.empty()
        }
    }

    @ViewBuilder private func stage(_ way: Way) -> some View {
        switch entry.state.step.stage {
        case .introduction: Introduction(entry: entry, skies: introduction, way: way, playing: entry.state.step != .opening)
        case .accounts: Accounts(entry: entry)
        case .preparing: Preparing(entry: entry)
        case .questions: Questions(model: model)
        case .ready: Ready(entry: entry)
        }
    }

    private func passing(_ wide: CGFloat) -> AnyTransition {
        guard !still else { return .opacity }
        let on: CGFloat = entry.forward ? 1 : -1
        return .asymmetric(insertion: .offset(x: on * wide).combined(with: .opacity), removal: .offset(x: -on * wide / 3).combined(with: .opacity))
    }

    /// Light letters in the status bar: on the night, also in light mode.
    private var lightClock: Bool {
        let step = entry.state.step
        return model.sky.night || (step.stage == .introduction && Introduction.hours(model.sky.hour)[max(0, Int(entry.state.page))] == .night)
    }
}

/// A picture and a title, what there is to read or press, and buttons that keep to the lower edge while there is room.
/// On an iPad on its side the picture has its own half.
struct SkyPage<Picture: View, Title: View, Content: View, Buttons: View>: View {
    @ViewBuilder let picture: (_ wide: Bool) -> Picture
    @ViewBuilder let title: Title
    @ViewBuilder let content: Content
    @ViewBuilder let buttons: Buttons

    var body: some View {
        GeometryReader { space in
            let wide = space.size.width >= Way.halvesFrom
            Group {
                if wide {
                    HStack(spacing: 0) {
                        VStack(spacing: 0) {
                            picture(true)
                            title
                        }
                        .frame(maxWidth: 440)
                        .frame(maxWidth: .infinity)
                        GeometryReader { half in
                            ScrollView {
                                VStack(spacing: 0) {
                                    content
                                    VStack(spacing: 0) { buttons }.padding(.top, 24)
                                }
                                .frame(maxWidth: 430)
                                .padding(.vertical, 16)
                                .frame(maxWidth: .infinity, minHeight: half.size.height)
                            }
                            .scrollBounceBehavior(.basedOnSize)
                            .scrollClipDisabled()
                        }
                    }
                    .padding(.horizontal, 40)
                } else {
                    ScrollView {
                        VStack(spacing: 0) {
                            picture(false)
                            title
                            content
                            Spacer(minLength: 20)
                            VStack(spacing: 0) { buttons }
                        }
                        .frame(maxWidth: 440)
                        .padding(.horizontal, 22)
                        .padding(.top, 20)
                        .padding(.bottom, 12)
                        .frame(maxWidth: .infinity, minHeight: space.size.height)
                    }
                    .scrollBounceBehavior(.basedOnSize)
                    .scrollClipDisabled()
                }
            }
            .modifier(LargerWhenWide())
        }
        .onSky()
    }
}

/// An iPad draws the words of these pages larger, as in Figma. One step of the text size keeps them sharp.
private struct LargerWhenWide: ViewModifier {
    @Environment(\.dynamicTypeSize) private var size

    func body(content: Content) -> some View {
        content.dynamicTypeSize(onPad && size < .xLarge ? .xLarge : size)
    }
}

struct SkyTitle: View {
    let title: String
    var line = ""

    var body: some View {
        VStack(spacing: 6) {
            Text(title).font(Face.accounts).tracking(-1.8).accessibilityAddTraits(.isHeader)
            if !line.isEmpty { Text(line).font(Face.courseLine) }
        }
        .foregroundStyle(Palette.text)
        .multilineTextAlignment(.center)
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity)
        .padding(.top, 14)
    }
}

private struct Accounts: View {
    let entry: EntryModel
    @State private var clock = PageClock()
    @State private var safety = false
    @State private var policy = false
    @State private var policyNext = false

    var body: some View {
        let texts = EntryTexts.shared
        let motion = EntryMotion.shared
        let state = entry.state
        SkyPage { _ in
            LiveSulo(clock: clock, scale: 0.575) { motion.sulo(ms: $0) }
        } title: {
            SkyTitle(title: texts.ACCOUNTS, line: texts.ACCOUNTS_LINE).arrives(clock) { motion.rise(i: 0, ms: $0) }
        } content: {
            VStack(spacing: 11) {
                ForEach(Array(state.accounts.enumerated()), id: \.element.account) { i, account in
                    AccountCard(account: account) { entry.openSignIn(account.account) }.arrives(clock) { motion.rise(i: Int32(2 + i), ms: $0) }
                }
            }
            .padding(.top, 28)
            HStack(alignment: .top, spacing: 12) {
                Image(state.note.isEmpty ? "lock" : "info").resizable().frame(width: 20, height: 20).accessibilityHidden(true)
                Text(state.note.isEmpty ? texts.OFFICIAL : state.note).font(Face.emptyHint).lineSpacing(2).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
            }
            .foregroundStyle(Palette.text)
            .padding(.top, 18)
            .arrives(clock) { motion.rise(i: 5, ms: $0) }
        } buttons: {
            // Only when there is something to go on to: before that the way on is "Masuk".
            if state.signedIn { EmberButton(label: texts.NEXT) { entry.next() } }
            PlainButton(label: texts.WHY_SAFE) { safety = true }.padding(.top, 6)
        }
        .runs(clock, lives: true)
        .onChange(of: state.note) { _, note in if !note.isEmpty { UIAccessibility.post(notification: .announcement, argument: note) } }
        .sheet(isPresented: $safety, onDismiss: {
            if policyNext { policy = true }
            policyNext = false
        }) { Safety { policyNext = true } }
        .sheet(isPresented: $policy) { Policy() }
    }
}

private struct AccountCard: View {
    let account: EntryAccount
    let onConnect: () -> Void
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 26, style: .continuous)
        Group {
            if size.large {
                VStack(alignment: .leading, spacing: 4) {
                    words
                    end.padding(.leading, 55)
                }
                .padding(.vertical, 10)
            } else {
                HStack(spacing: 12) {
                    words
                    end
                }
            }
        }
        .padding(.horizontal, 14)
        .frame(maxWidth: .infinity, minHeight: 72)
        .background(Palette.softGlass, in: shape)
    }

    private var words: some View {
        HStack(spacing: 13) {
            AccountTile(account: account.account)
            VStack(alignment: .leading, spacing: 1) {
                Text(account.account.title).font(Face.cardTitle).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(1).minimumScaleFactor(0.7)
                Text(account.line).font(Face.caption).foregroundStyle(Palette.cardHint)
            }
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var end: some View {
        if account.button.isEmpty {
            Mark(label: YouTexts.shared.CONNECTED, ground: Palette.goodGround, ink: Palette.goodInk, ticked: true).fixedSize()
        } else if account.optional {
            Text(EntryTexts.shared.OPTIONAL).font(Face.timeDone).foregroundStyle(Palette.cardHint).fixedSize()
        } else if account.account == .sikola {
            EmberButton(label: account.button, height: 42, action: onConnect).fixedSize()
        } else {
            SoftButton(label: account.button, height: 42, action: onConnect).fixedSize()
        }
    }
}

private struct Safety: View {
    let onPolicy: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = EntryTexts.shared
        SheetBody(title: texts.WHY_SAFE) {
            IconPoints(points: texts.safe(phone: .here))
            EmberButton(label: texts.GOT_IT) { dismiss() }.padding(.top, 20)
            PlainButton(label: texts.READ_POLICY) {
                onPolicy()
                dismiss()
            }
            .padding(.top, 6)
        }
    }
}

private struct Policy: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: YouTexts.shared.POLICY) {
            PrivacyWords()
            SoftButton(label: EntryTexts.shared.CLOSE, ground: Palette.sheetCard) { dismiss() }.padding(.top, 20)
        }
    }
}

private struct Preparing: View {
    let entry: EntryModel
    @State private var clock = PageClock()
    /// From when it went wrong, so that Sulo hangs its head then and not at once.
    @State private var sadFrom = 0.0

    var body: some View {
        let texts = EntryTexts.shared
        let motion = EntryMotion.shared
        let failed = entry.state.failed
        let from = sadFrom
        SkyPage { _ in
            LiveSulo(clock: clock, scale: 0.71) { failed ? motion.sad(ms: $0 - from) : motion.sulo(ms: $0) }.padding(.top, 26)
        } title: {
            SkyTitle(title: failed ? texts.FAILED : texts.PREPARING, line: failed ? texts.FAILED_LINE : texts.PREPARING_LINE)
        } content: {
            if !failed {
                VStack(spacing: 0) { ForEach(entry.state.parts, id: \.part) { PartRow(part: $0) } }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(Palette.softGlass, in: .rect(cornerRadius: 26))
                    .padding(.top, 32)
                    .arrives(clock) { motion.rise(i: 2, ms: $0) }
            }
        } buttons: {
            if failed {
                EmberButton(label: texts.AGAIN) { entry.again() }
                PlainButton(label: texts.WITHOUT_DATA) { entry.withoutData() }.padding(.top, 6)
            }
        }
        .runs(clock, lives: true)
        .onChange(of: failed, initial: true) {
            sadFrom = clock.ms
            UIAccessibility.post(notification: .announcement, argument: failed ? texts.FAILED : texts.PREPARING)
        }
    }
}

private struct PartRow: View {
    let part: EntryPart

    var body: some View {
        HStack(spacing: 12) {
            GlassPicture(art: art)
            VStack(alignment: .leading, spacing: 1) {
                Text(part.title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                Text(part.line).font(Face.caption).foregroundStyle(Palette.cardHint)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            ZStack {
                switch part.stands {
                case .done: Tick(on: true).transition(.scale(scale: 0.6).combined(with: .opacity))
                case .now: ProgressView().tint(Palette.text).transition(.opacity)
                default: EmptyView()
                }
            }
            .frame(width: 26, height: 26)
        }
        .frame(minHeight: 58)
        .animation(.snappy(duration: 0.25), value: part.stands)
        .accessibilityElement(children: .combine)
    }

    private var art: String {
        switch part.part {
        case .tasks: "tasks-glass"
        case .courses: "material-glass"
        case .calendar: "calendar-glass"
        default: "attendance-glass"
        }
    }
}

/// 26 across: filled and ticked, or an empty ring.
struct Tick: View {
    let on: Bool

    var body: some View {
        Circle().fill(on ? Palette.tick : Palette.ring).frame(width: 26, height: 26)
            .overlay { if on { Image("check").resizable().frame(width: 16, height: 16).foregroundStyle(.white) } else { Circle().fill(Palette.page).frame(width: 22, height: 22) } }
            .accessibilityHidden(true)
    }
}

private struct Ready: View {
    let entry: EntryModel
    @State private var clock = PageClock()
    @State private var sound = StageSound()

    var body: some View {
        let motion = EntryMotion.shared
        let state = entry.state
        SkyPage { _ in
            LiveSulo(clock: clock, scale: 0.98) { motion.ready(ms: $0) }.padding(.top, 40)
        } title: {
            SkyTitle(title: state.readyTitle).arrives(clock) { motion.rise(i: 4, ms: $0) }
        } content: {
            HStack(spacing: 12) {
                GlassPicture(art: "tasks-glass")
                VStack(alignment: .leading, spacing: 1) {
                    Text(state.readyHead).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                    if !state.readyLine.isEmpty { Text(state.readyLine).font(Face.caption).foregroundStyle(Palette.cardHint) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 74)
            .background(Palette.softGlass, in: .rect(cornerRadius: 24))
            .padding(.top, 24)
            .arrives(clock) { motion.rise(i: 6, ms: $0) }
        } buttons: {
            Text(YouTexts.shared.UNOFFICIAL).font(Face.caption).foregroundStyle(Palette.text).padding(.bottom, 14)
            EmberButton(label: EntryTexts.shared.OPEN_SULO) { entry.next() }
        }
        .runs(clock, lives: true, beat: motion.READY_LAND_MS)
        .sensoryFeedback(.success, trigger: clock.beaten)
        .onAppear { sound.load([CelebrationCue.land.file]) }
        .onChange(of: clock.beaten) { sound.play(CelebrationCue.land.file, volume: motion.READY_VOLUME) }
        .onDisappear { sound.empty() }
    }
}

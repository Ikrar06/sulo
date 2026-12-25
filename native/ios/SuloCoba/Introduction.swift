import Observation
import Shared
import SwiftUI

private let pages = 3

/// The later two skies, large, so they are read while the first page is still being looked at.
@MainActor
@Observable
final class IntroductionSkies {
    private(set) var pictures: [Int: UIImage] = [:]
    @ObservationIgnored private var way: Way?

    func load(_ way: Way) async {
        guard way != self.way else { return }
        for i in 1 ..< pages {
            let page = Way(hour: Introduction.hours(way.hour)[i], wide: way.wide, dark: way.dark)
            let picture = page.picture(page.sky)
            let ready = await picture.byPreparingForDisplay() ?? picture
            guard !Task.isCancelled else { return }
            pictures[i] = ready
        }
        self.way = way
    }
}

/// Three pages to swipe through, each under its own hour.
struct Introduction: View {
    let entry: EntryModel
    let skies: IntroductionSkies
    let way: Way
    /// False: the opening still covers it.
    let playing: Bool
    @State private var at: Int? = 0
    /// How far it is drawn aside, in pages.
    @State private var turned: CGFloat = 0
    @Environment(\.still) private var still

    /// This hour's sky, the afternoon the clock on the second page shows, and the night.
    static func hours(_ here: SkyMood) -> [SkyMood] { [here, .afternoon, .night] }

    private var near: Int { at ?? 0 }
    private func scheme(_ page: Int) -> ColorScheme { way.dark || Self.hours(way.hour)[page] == .night ? .dark : .light }

    var body: some View {
        ZStack(alignment: .topTrailing) {
            ForEach(1 ..< pages, id: \.self) { i in
                if let picture = skies.pictures[i] {
                    Color.clear.overlay { Image(uiImage: picture).resizable().scaledToFill() }.clipped()
                        .opacity(min(1, max(0, turned - CGFloat(i - 1))))
                        .ignoresSafeArea()
                        .accessibilityHidden(true)
                }
            }
            GeometryReader { space in
                if space.size.width >= Way.halvesFrom { beside } else { below }
            }
            .opacity(playing ? 1 : 0)
            SkipPill { entry.skip() }.environment(\.colorScheme, scheme(near)).padding(.top, 6).padding(.trailing, 24).opacity(playing ? 1 : 0)
        }
        .animation(still ? nil : .easeOut(duration: 0.26), value: playing)
        .task(id: way) { await skies.load(way) }
        .onAppear { at = max(0, Int(entry.state.page)) }
        // The button and "Kembali" turn the page; a finger does too, and then the store is told.
        .onChange(of: entry.state.page) { _, page in
            if page >= 0, Int(page) != at { withAnimation(still ? nil : .easeInOut(duration: 0.48)) { at = Int(page) } }
        }
        .onChange(of: at) { _, page in if playing, let page, page != Int(entry.state.page) { entry.page(page) } }
    }

    private var below: some View {
        VStack(spacing: 0) {
            pager { i in
                VStack(spacing: 0) {
                    Art(page: i, running: playing && near == i).frame(maxHeight: .infinity)
                    Words(page: i)
                }
                .padding(.top, 44)
            }
            dots.padding(.vertical, 22)
            next.frame(maxWidth: 420).padding(.horizontal, 22)
        }
        .padding(.bottom, 12)
    }

    /// The picture is drawn aside, the words and the button stay on their side.
    private var beside: some View {
        HStack(spacing: 0) {
            // The pages may leave their half while they move, so the one beside it fades: at rest nothing of it shows at the edge.
            pager { page in
                Art(page: page, running: playing && near == page)
                    .scrollTransition(.interactive, axis: .horizontal) { art, phase in art.opacity(1 - abs(phase.value)) }
            }
            .frame(maxWidth: .infinity)
            VStack(spacing: 34) {
                Words(page: near).environment(\.colorScheme, scheme(near)).id(near).transition(.opacity).animation(.easeInOut(duration: 0.24), value: near)
                dots
                next.frame(maxWidth: 430)
            }
            .frame(maxWidth: .infinity)
            .dynamicTypeSize(.xxLarge...)
        }
        .padding(.horizontal, 40)
    }

    private func pager(@ViewBuilder _ page: @escaping (Int) -> some View) -> some View {
        ScrollView(.horizontal) {
            // Only as wide as the screen: as high as it too, a page would push the button off the lower edge.
            HStack(spacing: 0) {
                ForEach(0 ..< pages, id: \.self) { i in page(i).environment(\.colorScheme, scheme(i)).containerRelativeFrame(.horizontal) }
            }
            .scrollTargetLayout()
            .onGeometryChange(for: CGFloat.self) { -$0.frame(in: .scrollView).minX / max(1, $0.size.width / CGFloat(pages)) } action: { turned = $0 }
        }
        .scrollTargetBehavior(.paging)
        .scrollPosition(id: $at)
        .scrollIndicators(.hidden)
        .scrollClipDisabled()
    }

    private var dots: some View {
        HStack(spacing: 7) {
            ForEach(0 ..< pages, id: \.self) { i in Capsule().fill(Palette.text.opacity(i == near ? 1 : 0.3)).frame(width: i == near ? 24 : 8, height: 8) }
        }
        .environment(\.colorScheme, scheme(near))
        .animation(.snappy(duration: 0.25), value: near)
        .accessibilityElement()
        .accessibilityLabel(EntryTexts.shared.pageLabel(index: Int32(near)))
    }

    private var next: some View {
        EmberButton(label: near == pages - 1 ? EntryTexts.shared.START : EntryTexts.shared.NEXT) { entry.next() }
    }
}

private struct SkipPill: View {
    let onSkip: () -> Void

    var body: some View {
        Button(action: onSkip) {
            Text(EntryTexts.shared.SKIP).font(Face.time).foregroundStyle(Palette.text).padding(.horizontal, 16).frame(minHeight: 44)
                .background(Palette.momentGlass, in: .capsule)
                .overlay { Capsule().strokeBorder(Palette.momentLine, lineWidth: 1) }
                .contentShape(.capsule)
        }
        .buttonStyle(PressStyle())
    }
}

private struct Words: View {
    let page: Int

    var body: some View {
        let texts = EntryTexts.shared
        let (title, line) = switch page {
        case 0: (texts.DEADLINES, texts.DEADLINES_LINE)
        case 1: (texts.REMINDED, texts.REMINDED_LINE)
        default: (texts.yours(phone: .here), texts.YOURS_LINE)
        }
        VStack(spacing: 8) {
            // Two lines in all three, so that nothing jumps.
            Text(title).font(Face.entry).tracking(-1.5).lineLimit(2 ... 4).frame(maxWidth: 320).accessibilityAddTraits(.isHeader)
            Text(line).font(Face.emptyHint)
        }
        .foregroundStyle(Palette.text)
        .multilineTextAlignment(.center)
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, 24)
    }
}

/// One picture for all sizes: drawn 390 by 424, and as large as its room allows. Everything in it is laid out at that size, so it
/// is never a picture blown up, and its letters keep the size they are drawn in: the words under it are the ones to read.
private struct Art: View {
    let page: Int
    let running: Bool
    @State private var clock = PageClock()

    var body: some View {
        GeometryReader { space in
            let unit = min(space.size.width / 390, space.size.height / 424, 1.5)
            ZStack(alignment: .top) {
                switch page {
                case 0: DeadlinesArt(clock: clock, unit: unit)
                case 1: RemindedArt(clock: clock, unit: unit)
                default: YoursArt(clock: clock, unit: unit)
                }
            }
            .frame(width: 390 * unit, height: 424 * unit, alignment: .top)
            .frame(width: space.size.width, height: space.size.height)
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
        .runs(clock, running, lives: page == 0, beat: page == pages - 1 ? EntryMotion.shared.CLICK_MS : .infinity)
        .sensoryFeedback(.impact(weight: .light), trigger: clock.beaten)
    }
}

private func drawn(_ size: CGFloat, _ weight: Font.Weight, _ unit: CGFloat) -> Font { .custom("Instrument Sans", fixedSize: size * unit).weight(weight) }

/// Sulo behind three cards that are dealt in front of it.
private struct DeadlinesArt: View {
    let clock: PageClock
    let unit: CGFloat

    var body: some View {
        LiveSulo(clock: clock, scale: 0.83 * unit) { EntryMotion.shared.sulo(ms: $0) }.padding(.top, 4 * unit)
        ForEach(Array(EntryTexts.shared.cards.enumerated()), id: \.offset) { i, card in
            paper(card)
                .arrives(clock, unit: unit) { EntryMotion.shared.card(i: Int32(i), ms: $0) }
                .offset(x: [-3, 7, -5][i] * unit)
                .padding(.top, CGFloat(166 + 86 * i) * unit)
        }
    }

    private func paper(_ card: EntryCard) -> some View {
        let shape = RoundedRectangle(cornerRadius: 22 * unit, style: .continuous)
        let (ground, ink) = switch card.tone {
        case .red: (Palette.badGround, Palette.badInk)
        case .orange: (Palette.dueGround, Palette.dueInk)
        default: (Palette.markGround, Palette.markInk)
        }
        return HStack(spacing: 8 * unit) {
            VStack(alignment: .leading, spacing: 1) {
                Text(card.title).font(drawn(16.5, .semibold, unit)).tracking(-0.3).foregroundStyle(Palette.text)
                Text(card.course).font(drawn(14, .medium, unit)).foregroundStyle(Palette.muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Text(card.due).font(drawn(14.5, .semibold, unit)).foregroundStyle(ink).padding(.horizontal, 11 * unit).padding(.vertical, 7 * unit).background(ground, in: .rect(cornerRadius: 14 * unit))
        }
        .lineLimit(1)
        .padding(.leading, 20 * unit)
        .padding(.trailing, 16 * unit)
        .frame(width: 318 * unit, height: 74 * unit)
        .background(Palette.sheet, in: shape)
        .shade(shape, Palette.paperShade, 0.3, y: 16 * unit, blur: 32 * unit, spread: -12 * unit)
    }
}

/// The phone's own lock screen, on which the clock turns and the notices drop in.
private struct RemindedArt: View {
    let clock: PageClock
    let unit: CGFloat

    var body: some View {
        let motion = EntryMotion.shared
        VStack(spacing: -4 * unit) {
            Text(EntryTexts.shared.CLOCK_DAY).font(drawn(16.5, .semibold, unit)).tracking(-0.3)
            Text(motion.clock(ms: clock.coming)).font(drawn(84, .semibold, unit)).tracking(-4 * unit)
        }
        .foregroundStyle(Palette.text)
        .arrives(clock, unit: unit) { motion.rise(i: 0, ms: $0) }
        .padding(.top, 14 * unit)
        ForEach(Array(EntryTexts.shared.notices.enumerated()), id: \.offset) { i, notice in
            NoticeCard(title: notice.title, line: notice.line, art: ["reminder-glass", "grade-glass", "calendar-glass"][i], ground: Palette.sheet, drawnAt: unit)
                .frame(width: 346 * unit)
                .arrives(clock, unit: unit) { motion.notice(i: Int32(i), ms: $0) }
                .padding(.top, CGFloat(156 + 80 * i) * unit)
        }
    }
}

struct NoticeCard: View {
    let title: String
    let line: String
    let art: String
    let ground: Color
    /// Inside a picture its letters have the picture's size; else the one chosen in Sulo.
    var drawnAt: CGFloat?

    var body: some View {
        let unit = drawnAt ?? 1
        HStack(spacing: 12 * unit) {
            Image(art).resizable().frame(width: 46 * unit, height: 46 * unit).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(drawnAt == nil ? Face.row : drawn(16.5, .semibold, unit)).tracking(-0.3).foregroundStyle(Palette.text)
                Text(line).font(drawnAt == nil ? Face.caption : drawn(14, .medium, unit)).foregroundStyle(Palette.muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 12 * unit)
        .padding(.vertical, 8 * unit)
        .frame(minHeight: 70 * unit)
        .background(ground, in: .rect(cornerRadius: 24 * unit))
        .accessibilityElement(children: .combine)
    }
}

/// The lock clicks shut over what it keeps.
private struct YoursArt: View {
    let clock: PageClock
    let unit: CGFloat

    var body: some View {
        let motion = EntryMotion.shared
        let shape = RoundedRectangle(cornerRadius: 26 * unit, style: .continuous)
        LockArt(clock: clock, unit: unit).padding(.top, 18 * unit)
        VStack(spacing: 0) {
            ForEach(Array(EntryTexts.shared.kept.enumerated()), id: \.offset) { i, kept in
                HStack(spacing: 12 * unit) {
                    Image(["tasks-glass", "grade-glass", "attendance-glass"][i]).resizable().frame(width: 40 * unit, height: 40 * unit)
                    Text(kept).font(drawn(16.5, .semibold, unit)).tracking(-0.3).foregroundStyle(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    Text(EntryTexts.shared.keptHere(phone: .here)).font(drawn(14, .medium, unit)).foregroundStyle(Palette.momentHint)
                    Image("received").resizable().frame(width: 22 * unit, height: 22 * unit).foregroundStyle(Palette.received)
                }
                .lineLimit(1)
                .frame(height: 56 * unit)
                .arrives(clock, unit: unit) { motion.rise(i: Int32(3 + 2 * i), ms: $0) }
            }
        }
        .padding(.horizontal, 14 * unit)
        .padding(.vertical, 12 * unit)
        .frame(width: 310 * unit)
        .background(Palette.momentGlass, in: shape)
        .overlay { shape.strokeBorder(Palette.momentLine, lineWidth: 1) }
        .arrives(clock, unit: unit) { motion.rise(i: 1, ms: $0) }
        .padding(.top, 186 * unit)
    }
}

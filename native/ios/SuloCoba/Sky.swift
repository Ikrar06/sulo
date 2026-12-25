import Observation
import Shared
import SwiftUI

/// The sky over every page right now. All of them read it here, so no two can differ.
@MainActor
@Observable
final class SkyModel {
    /// Morning, noon, afternoon or night. Dark mode dims the first three: the pictures hold both looks.
    private(set) var hour: SkyMood
    /// The iPhone pages whose sky is scrolled away, so that the clock above them stands on the page's own ground.
    private var covers: Set<UUID> = []
    @ObservationIgnored private let clock: SuloClock

    init(clock: SuloClock) {
        self.clock = clock
        hour = SkyMood.companion.at(now: clock.now(), dark: false)
    }

    var night: Bool { hour == .night }
    /// The system's clock and battery have to be light on the night sky, also in light mode.
    var lightClock: Bool {
        if opensOnPlain { return false }
        if locked { return night }
        return entryLight ?? (onCamera || (night && (onStage || covers.isEmpty)))
    }
    /// The opening still stands on its plain colour.
    var opensOnPlain = false
    var locked = false
    /// On the way in, where every page has its own hour. Nil: no longer there.
    var entryLight: Bool?
    /// The camera's screen lies over the page.
    var onCamera = false
    /// "Presensi berhasil", under a sky of its own, lies over it.
    var onStage = false

    func look() {
        let next = SkyMood.companion.at(now: clock.now(), dark: false)
        if next != hour { hour = next }
    }

    func cover(_ page: UUID, _ covered: Bool) {
        if covered { covers.insert(page) } else if covers.contains(page) { covers.remove(page) }
    }

    var name: String {
        switch hour {
        case .morning: "Morning"
        case .noon: "Noon"
        case .afternoon: "Afternoon"
        default: "Night"
        }
    }
}

enum SkyShape: String {
    /// Behind a list's title; it fades into the page below.
    case head = "SkyShort"
    /// Behind a page whose sheet lies over it.
    case tall = "SkyDetail"
    /// Behind both sheets of an iPad.
    case wide = "SkyWide"
}

/// Takes the size it is given; the picture only fills it.
struct Sky: View {
    let shape: SkyShape
    @Environment(SkyModel.self) private var sky
    @Environment(\.colorScheme) private var scheme

    /// The moon would hide half behind the round button in the corner. Drawn a little larger, still no larger than the picture's own pixels, it stands clear below it; beside an iPad's sheet it leaves the screen.
    private var closer: CGFloat {
        guard sky.night else { return 1 }
        return switch shape {
        case .head: 1
        case .tall: 1.17
        case .wide: 1.06
        }
    }

    var body: some View {
        // Over a white page the night's head is the whole sky: a fade from black to white looks like fog.
        let picture = (shape == .head && sky.night && scheme == .light ? SkyShape.tall : shape).rawValue + sky.name
        Color.clear
            // The fade at a head's lower edge must never be cut off, and the night's moon stays above it, clear of the buttons.
            .overlay(alignment: shape == .head ? .bottom : shape == .tall && sky.night ? .top : .center) { Image(picture).resizable().scaledToFill().scaleEffect(closer, anchor: shape == .wide ? .topLeading : .topTrailing).id(picture).transition(.opacity) }
            .clipped()
            .animation(.easeOut(duration: 0.6), value: picture)
            .accessibilityHidden(true)
    }
}

/// A list's head: the title on the sky, the controls where the page begins. By day the sky fades into the page.
/// At night in light mode it stays whole, and the page lies over it as a sheet.
struct SkyHead<Title: View, Controls: View>: View {
    let gap: CGFloat
    /// How far the controls hang under the sky.
    var hang: CGFloat = 0
    @ViewBuilder let title: Title
    @ViewBuilder let controls: Controls
    @Environment(SkyModel.self) private var sky
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let sheet = sky.night && scheme == .light
        VStack(spacing: 0) {
            title.onSky()
            VStack(spacing: 0) { controls }
                .frame(maxWidth: .infinity)
                .padding(.top, sheet ? 14 : gap)
                .background { if sheet { SkyHead<EmptyView, EmptyView>.sheetShape.fill(Palette.page) } }
                .padding(.top, sheet ? 14 : 0)
        }
        .padding(.top, 11)
        .background {
            Palette.page
                .overlay { Sky(shape: .head).padding(.bottom, sheet ? 0 : hang) }
                .ignoresSafeArea(edges: .top)
        }
    }

    static var sheetShape: UnevenRoundedRectangle { UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28, style: .continuous) }
}

extension View {
    /// Words that stand on the sky itself. The night looks the same in light mode, so they are the light ones there too.
    func onSky(_ still: Bool = true) -> some View { modifier(OnSky(still: still)) }

    /// Tells the status bar that this page has covered its sky.
    func coveringSky(_ covered: Bool) -> some View { modifier(CoveringSky(covered: covered)) }
}

private struct OnSky: ViewModifier {
    let still: Bool
    @Environment(SkyModel.self) private var sky
    @Environment(\.colorScheme) private var scheme

    func body(content: Content) -> some View { content.environment(\.colorScheme, still && sky.night ? .dark : scheme) }
}

private struct CoveringSky: ViewModifier {
    let covered: Bool
    @Environment(SkyModel.self) private var sky
    @State private var page = UUID()

    func body(content: Content) -> some View {
        content
            .onAppear { sky.cover(page, covered) }
            .onChange(of: covered) { sky.cover(page, covered) }
            .onDisappear { sky.cover(page, false) }
    }
}

/// Runs `look` at once and at every full minute, for as long as the page is shown: a class begins, a day ends.
@MainActor
func everyMinute(_ look: @MainActor () -> Void) async {
    while !Task.isCancelled {
        look()
        let second = Date().timeIntervalSince1970.truncatingRemainder(dividingBy: 60)
        try? await Task.sleep(for: .seconds(60 - second))
    }
}

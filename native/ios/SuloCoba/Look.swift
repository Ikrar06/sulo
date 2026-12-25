import Shared
import SwiftUI

extension EnvironmentValues {
    /// Whether things stand at their end at once instead of moving there: by Sulo's own setting first, then by the phone's.
    @Entry var still = false
    /// Where the round letter in the corner of every page leads.
    @Entry var openYou = YouDoor {}
}

/// Every one of them opens the same page, so a new one is no reason to draw anything again.
struct YouDoor: Equatable {
    let open: () -> Void
    nonisolated static func == (_: YouDoor, _: YouDoor) -> Bool { true }
}

/// The letters and the movements as chosen in Sulo. Every window of the app wears this once.
private struct Look: ViewModifier {
    let you: YouModel
    @Environment(\.dynamicTypeSize) private var phone
    @Environment(\.accessibilityReduceMotion) private var reduced

    func body(content: Content) -> some View {
        let calm = you.state.settings.motion == .light
        content
            .transaction {
                guard calm else { return }
                $0.animation = nil
                $0.disablesAnimations = true
            }
            .environment(\.still, calm || (reduced && you.state.settings.motion != .full))
            .environment(you)
            .dynamicTypeSize(size)
            // A name too long for its place keeps its beginning and its end.
            .truncationMode(.middle)
    }

    /// The pages are drawn for their own size, so a phone set to large letters enlarges them only one step. Whoever needs more chooses it in Sulo.
    private var size: DynamicTypeSize {
        switch you.state.settings.textSize {
        case .small: .small
        case .large: .xxxLarge
        case .largest: .accessibility1
        default: min(phone, .xLarge)
        }
    }
}

extension View {
    func suloLook(_ you: YouModel) -> some View { modifier(Look(you: you)) }
}

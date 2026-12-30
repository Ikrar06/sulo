import ActivityKit
import Foundation

/// The class that is on now, on the Lock Screen and in the Dynamic Island. It travels through the system, which shows it to
/// nobody but whoever holds the phone. Part of both the app and its widgets.
struct ClassLive: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        /// "MF", where there is no room for more.
        var initials: String
        var room: String
        /// "14.40"
        var until: String
        var start: Date
        var end: Date
        /// Whether scanning is possible at all.
        var scan: Bool
    }

    /// The course and the day.
    let key: String
}

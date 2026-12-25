import Shared
import SwiftUI

/// Tap the ring to tick, tap the row to open, swipe left for the same tick as a button.
/// `edge` is the margin of the page or panel; `chosen` marks the task open in the panel beside the list.
struct TaskRowView: View {
    let row: TaskRow
    let edge: CGFloat
    let chosen: Bool
    let onToggle: () -> Void
    let onOpen: () -> Void
    @Environment(\.dynamicTypeSize) private var size
    @Environment(\.horizontalSizeClass) private var width

    /// Beside the open task the list is narrow, and large letters need the whole of it for the name.
    private var under: Bool { size.large && width == .regular }

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onToggle) {
                TickRing(done: row.done).frame(width: 44).frame(minHeight: 54, maxHeight: .infinity).contentShape(.rect)
            }
            .buttonStyle(.plain)
            .padding(.leading, edge - 9)
            .accessibilityLabel("Tandai \(row.name) selesai")
            .accessibilityAddTraits(row.done ? .isSelected : [])

            Button(action: onOpen) {
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(row.name).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                        Text(row.course).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(1)
                        if under { due }
                    }
                    Spacer(minLength: 0)
                    if !under { due }
                }
                .padding(.leading, 4)
                .padding(.trailing, edge)
                .padding(.vertical, 8)
                .frame(minHeight: 54)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityHint("Buka rincian")
            .accessibilityAddTraits(chosen ? .isSelected : [])
        }
        .fixedSize(horizontal: false, vertical: true)
        .background {
            if chosen { RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Palette.card).padding(.horizontal, 12) }
        }
        .swipeActions(edge: .trailing, allowsFullSwipe: false) {
            Button(row.done ? "Belum" : "Selesai", action: onToggle).tint(Palette.done)
        }
        .sensoryFeedback(.impact(weight: .light), trigger: row.done)
    }

    private var due: some View {
        Text(row.due).font(row.done ? Face.timeDone : Face.time).foregroundStyle(dueColor)
    }

    private var dueColor: Color {
        if row.done { return Palette.muted }
        return switch row.urgency {
        case .late: Palette.late
        case .soon: Palette.soon
        default: Palette.text
        }
    }
}

/// The round tick of a task.
struct TickRing: View {
    let done: Bool

    var body: some View {
        ZStack {
            Circle().fill(done ? Palette.done : Palette.ringFill)
            Circle().strokeBorder(done ? Palette.done : Palette.ring, lineWidth: 2)
            Image("check")
                .resizable()
                .frame(width: 16, height: 16)
                .foregroundStyle(.white)
                .opacity(done ? 1 : 0)
                .scaleEffect(done ? 1 : 0.6)
        }
        .frame(width: 26, height: 26)
        .animation(.snappy(duration: 0.2), value: done)
    }
}

import ActivityKit
import SwiftUI
import WidgetKit

private let flame = Color(red: 0xFF / 255, green: 0x8A / 255, blue: 0x3D / 255)
private let ember = Color(red: 0xD2 / 255, green: 0x41 / 255, blue: 0x0C / 255)
private let night = Color(red: 0x0E / 255, green: 0x1D / 255, blue: 0x3D / 255)

private extension Font {
    static func sulo(_ size: CGFloat, _ weight: Font.Weight = .medium) -> Font { .custom("Instrument Sans", size: size).weight(weight) }
}

struct ClassActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: ClassLive.self) { one in
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .top, spacing: 12) {
                    Names(one: one)
                    Spacer(minLength: 0)
                    Left(one: one, size: 28)
                }
                if !one.isStale {
                    HStack(spacing: 14) {
                        ProgressView(timerInterval: one.state.start...one.state.end, countsDown: false) {} currentValueLabel: {}.tint(flame)
                        if one.state.scan { ScanLink().fixedSize() }
                    }
                }
            }
            .foregroundStyle(.white)
            .padding(16)
            .activityBackgroundTint(night)
            .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { one in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading, priority: 1) { Names(one: one).padding(.leading, 6) }
                DynamicIslandExpandedRegion(.trailing) { Left(one: one, size: 24).padding(.trailing, 6) }
                DynamicIslandExpandedRegion(.bottom) {
                    if one.state.scan, !one.isStale { ScanLink(wide: true).padding(.top, 6) }
                }
            } compactLeading: {
                Text(one.state.initials).font(.sulo(15, .semibold)).foregroundStyle(flame)
            } compactTrailing: {
                Count(state: one.state, isOver: one.isStale).font(.sulo(14, .semibold)).frame(width: 52)
            } minimal: {
                ProgressView(timerInterval: one.state.start...one.state.end, countsDown: true) {} currentValueLabel: {
                    Text(one.state.initials).font(.sulo(11, .semibold))
                }
                .progressViewStyle(.circular).tint(flame)
            }
            .keylineTint(flame)
        }
    }
}

private struct Names: View {
    let one: ActivityViewContext<ClassLive>

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(one.state.title).font(.sulo(18, .semibold)).tracking(-0.4).lineLimit(2).minimumScaleFactor(0.8)
            if !one.state.room.isEmpty { Text(one.state.room).font(.sulo(14)).opacity(0.75).lineLimit(1).truncationMode(.middle) }
        }
    }
}

private struct Left: View {
    let one: ActivityViewContext<ClassLive>
    let size: CGFloat

    var body: some View {
        VStack(alignment: .trailing, spacing: 1) {
            Count(state: one.state, isOver: one.isStale).font(.sulo(size, .semibold)).tracking(-0.6)
            if !one.isStale { Text("sampai \(one.state.until)").font(.sulo(13)).opacity(0.75) }
        }
        .fixedSize(horizontal: false, vertical: true)
        .frame(width: 104, alignment: .trailing)
    }
}

/// Runs by itself. Without Sulo nothing can take it away at the end, so it says that the class is over.
private struct Count: View {
    let state: ClassLive.ContentState
    let isOver: Bool

    var body: some View {
        Group {
            if isOver { Text("Selesai") } else { Text(timerInterval: state.start...state.end, countsDown: true) }
        }
        .multilineTextAlignment(.trailing).lineLimit(1).minimumScaleFactor(0.6)
    }
}

/// Only opens the camera page, as the widget does.
private struct ScanLink: View {
    var wide = false

    var body: some View {
        Link(destination: ScanShortcut.address) {
            HStack(spacing: 7) {
                Image("scan").resizable().frame(width: 18, height: 18).accessibilityHidden(true)
                Text("Pindai presensi").font(.sulo(15, .semibold)).lineLimit(1)
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 16)
            .frame(maxWidth: wide ? .infinity : nil, minHeight: 40)
            .background(ember, in: .capsule)
        }
    }
}

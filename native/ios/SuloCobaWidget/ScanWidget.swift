import SwiftUI
import WidgetKit

@main
struct SuloWidgets: WidgetBundle {
    var body: some Widget {
        ScanWidget()
        ClassWidget()
        TaskWidget()
        TodayWidget()
        MonthWidget()
        WeekWidget()
        ClassActivity()
        if #available(iOS 18, *) { ScanControl() }
    }
}

/// One button to the camera. It holds nothing about the student.
struct ScanWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "pindai", provider: Still()) { _ in ScanFace() }
            .configurationDisplayName("Pindai presensi")
            .description("Sekali ketuk, kamera langsung terbuka.")
            .supportedFamilies([.systemSmall, .accessoryCircular])
    }
}

@available(iOS 18, *)
struct ScanControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "pindai-kontrol") {
            ControlWidgetButton(action: OpenScan()) { Label("Pindai presensi", systemImage: "qrcode.viewfinder") }
        }
        .displayName("Pindai presensi")
        .description("Sekali ketuk, kamera langsung terbuka.")
    }
}

private struct Now: TimelineEntry { let date: Date }

/// Nothing on it ever changes.
private struct Still: TimelineProvider {
    func placeholder(in _: Context) -> Now { Now(date: .now) }
    func getSnapshot(in _: Context, completion: @escaping (Now) -> Void) { completion(Now(date: .now)) }
    func getTimeline(in _: Context, completion: @escaping (Timeline<Now>) -> Void) { completion(Timeline(entries: [Now(date: .now)], policy: .never)) }
}

private struct ScanFace: View {
    @Environment(\.widgetFamily) private var family

    var body: some View {
        Group {
            if family == .accessoryCircular {
                ZStack {
                    AccessoryWidgetBackground()
                    Image("scan").resizable().frame(width: 30, height: 30).widgetAccentable()
                }
                .accessibilityElement()
                .accessibilityLabel("Pindai presensi")
            } else {
                VStack(alignment: .leading, spacing: 0) {
                    Image("scan").resizable().frame(width: 46, height: 46).widgetAccentable().accessibilityHidden(true)
                    Spacer(minLength: 8)
                    Text("Pindai\npresensi").font(.custom("Instrument Sans", size: 21, relativeTo: .title3).weight(.semibold)).tracking(-0.6)
                        .minimumScaleFactor(0.7)
                }
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            }
        }
        .widgetURL(ScanShortcut.address)
        .containerBackground(for: .widget) {
            // The same orange as the button inside Sulo.
            LinearGradient(colors: [Color(red: 0xDD / 255, green: 0x4B / 255, blue: 0x12 / 255), Color(red: 0xC7 / 255, green: 0x37 / 255, blue: 0x06 / 255)], startPoint: .top, endPoint: .bottom)
        }
    }
}

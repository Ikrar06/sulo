import Shared
import SwiftUI

/// Asked of the device: inside its window in the middle an iPad calls itself as narrow as a phone.
@MainActor var onPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

/// The inside of every sheet: from below on an iPhone, as tall as what it holds; a window in the middle on an iPad.
struct SheetBody<Content: View>: View {
    let title: String
    @ViewBuilder let content: Content
    @State private var height: CGFloat = 480

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(title).font(Face.title).tracking(-1.1).foregroundStyle(Palette.text)
                    .accessibilityAddTraits(.isHeader)
                    .padding(.bottom, 16)
                content
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 24)
            .padding(.top, 37)
            .padding(.bottom, 12)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .overlay(alignment: .top) {
            if !onPad {
                Capsule().fill(Palette.grab).frame(width: 40, height: 5).padding(.top, 12).accessibilityHidden(true)
            }
        }
        .presentationDetents([.height(height)])
        .presentationDragIndicator(.hidden)
        .roundedSheet()
        .presentationBackground(Palette.sheet)
        .fittedOnPad()
    }
}

private extension View {
    /// Since iOS 26 a sheet floats just inside the screen, and only the system knows how round this device's corners are.
    @ViewBuilder
    func roundedSheet() -> some View {
        if #available(iOS 26, *) { self } else { presentationCornerRadius(36) }
    }

    /// As tall as its content on an iPad too; iOS 17 has one fixed size for it.
    @ViewBuilder
    func fittedOnPad() -> some View {
        if #available(iOS 18, *) {
            presentationSizing(.form.fitted(horizontal: false, vertical: true))
        } else {
            self
        }
    }
}

/// The quiet last button: "Batal", "Tutup".
struct PlainButton: View {
    let label: String
    var color = Palette.text
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label).font(Face.button).foregroundStyle(color).multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 44)
                .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
    }
}

/// A field's name above it.
struct Labelled<Content: View>: View {
    let label: String
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(label).font(Face.time).foregroundStyle(Palette.text).accessibilityHidden(true)
            content
        }
    }
}

extension View {
    func fieldGround() -> some View {
        padding(.leading, 16)
            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
            .background(Palette.input, in: .rect(cornerRadius: 16))
    }
}

/// A day and a time side by side; the system's own picker unfolds under them. Without a day there is no time to choose.
struct DueFields: View {
    @Binding var due: Int64?
    @State private var picking: Picking?

    private enum Picking { case day, clock }
    private var deadlines: Deadlines { Deadlines.shared }

    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 12) {
                Labelled(label: Texts.shared.DUE) {
                    HStack(spacing: 0) {
                        field(Texts.shared.DUE, due.map { deadlines.dayText(at: $0) } ?? Texts.shared.NO_DUE) { toggle(.day) }
                        if due != nil {
                            Button { due = nil; picking = nil } label: {
                                Image("close").resizable().frame(width: 16, height: 16).foregroundStyle(Palette.muted)
                                    .frame(width: 44, height: 52)
                                    .contentShape(.rect)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(Texts.shared.DUE_CLEAR)
                        }
                    }
                    .fieldGround()
                }
                Labelled(label: Texts.shared.CLOCK) {
                    field(Texts.shared.CLOCK, due.map { deadlines.clockText(at: $0) } ?? "23.59") { toggle(.clock) }
                        .fieldGround()
                }
                .frame(width: 128)
                .disabled(due == nil)
            }
            switch picking {
            case .day: DatePicker(Texts.shared.DUE, selection: day, displayedComponents: .date).datePickerStyle(.graphical).labelsHidden().tint(Palette.tick)
            case .clock: DatePicker(Texts.shared.CLOCK, selection: clock, displayedComponents: .hourAndMinute).datePickerStyle(.wheel).labelsHidden()
            case nil: EmptyView()
            }
        }
        .environment(\.locale, Locale(identifier: "id_ID"))
        .animation(.snappy(duration: 0.25), value: picking)
    }

    private func field(_ label: String, _ value: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(value).font(Face.input).foregroundStyle(Palette.text)
                .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
                .contentShape(.rect)
        }
        .buttonStyle(FadeWhenOff())
        .accessibilityLabel("\(label), \(value)")
    }

    private func toggle(_ next: Picking) {
        // The day shown first is the one that counts, so opening the calendar on an empty deadline already picks today.
        if next == .day, due == nil { day.wrappedValue = Date() }
        picking = picking == next ? nil : next
    }

    private var minute: Int32 { due.map { deadlines.minuteOf(at: $0) } ?? deadlines.END_OF_DAY }

    private var shown: Date { Date(timeIntervalSince1970: TimeInterval(due ?? Int64(Date().timeIntervalSince1970))) }

    private var day: Binding<Date> {
        Binding(get: { shown }, set: { due = deadlines.at(day: deadlines.dayOf(at: Int64($0.timeIntervalSince1970)), minute: minute) })
    }

    private var clock: Binding<Date> {
        Binding(get: { shown }, set: { due = Int64($0.timeIntervalSince1970) })
    }
}

private struct FadeWhenOff: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(enabled ? (configuration.isPressed ? 0.6 : 1) : 0.5)
    }
}

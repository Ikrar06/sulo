import Shared
import SwiftUI

@MainActor private let words = ScanTexts.shared
/// Beside the camera on a landscape iPad; under it on one that stands upright.
private let sidePanel: CGFloat = 394
private let panelBelow: CGFloat = 600

/// The camera with its frame: alone on an iPhone, with a panel beside or under it where there is room.
struct ScanScreen: View {
    let scan: ScanModel
    let view: Shared.ScanView
    @State private var lens = Lens()
    @State private var opened = false
    @State private var pinched: CGFloat?

    var body: some View {
        GeometryReader { space in
            let (w, h) = (space.size.width, space.size.height)
            Group {
                if w > h {
                    HStack(spacing: 0) {
                        finder(side: min(w * 0.4, h * 0.48))
                        ScanPanel(scan: scan, view: view, small: h < panelBelow).frame(width: min(sidePanel + 48, w * 0.45))
                    }
                } else if w >= panelBelow {
                    VStack(spacing: 0) {
                        finder(side: min(w * 0.5, h * 0.31))
                        ScanPanel(scan: scan, view: view, small: false).frame(height: min(528, h * 0.46))
                    }
                } else {
                    phone(side: min(w * 0.728, h * 0.36))
                }
            }
            .frame(width: w, height: h)
        }
        .backgroundPreferenceValue(FramePlace.self) { place in
            GeometryReader { space in
                if let place { Dimmed(frame: space[place], ink: view.refused ? Palette.lensRefused : Palette.lensFrame) }
            }
            .ignoresSafeArea()
        }
        .background { ground.ignoresSafeArea() }
        .simultaneousGesture(MagnifyGesture().onChanged {
            let from = pinched ?? lens.zoom
            pinched = from
            lens.zoom(to: from * $0.magnification)
        }.onEnded { _ in pinched = nil })
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, scan.close)
        .task {
            await lens.open(onRead: { _ = scan.read($0) }, refused: scan.refusedPermission, none: { if scan.plays { lens.pretend() } else { scan.noCamera() } })
            opened = lens.camera != nil
        }
        .onChange(of: view.hint) { _, hint in UIAccessibility.post(notification: .announcement, argument: hint) }
        .onDisappear { lens.close() }
    }

    private var ground: some View {
        ZStack {
            Palette.lensGround
            if opened { LivePicture(lens: lens, camera: lens.camera) }
        }
    }

    private func phone(side: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            tools
            Text(words.TITLE).font(Face.title).tracking(-1.1).foregroundStyle(.white).accessibilityAddTraits(.isHeader).padding(.top, 34)
            if !view.course.isEmpty { Text(view.course).font(Face.emptyHint).foregroundStyle(Palette.lensHint).lineLimit(2).padding(.top, 4) }
            Spacer(minLength: 16)
            hole(side)
            hint(Face.row).padding(.top, 34)
            zoom.frame(maxWidth: .infinity).padding(.top, 20)
            Spacer(minLength: 16)
            Spacer(minLength: 0)
            Text(words.NOT_KEPT).font(Face.caption).foregroundStyle(Palette.lensHint).frame(maxWidth: .infinity)
            CodeButton(scan: scan, ground: .white, ink: Palette.lensInk).padding(.top, 16)
        }
        .padding(.horizontal, 24)
        .padding(.top, 6)
        .padding(.bottom, 8)
    }

    private func finder(side: CGFloat) -> some View {
        VStack(spacing: 0) {
            hole(side)
            hint(Face.courseLine).padding(.top, side * 0.13)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .overlay(alignment: .top) { tools }
        .overlay(alignment: .bottom) { zoom }
        .padding(.leading, 24)
        .padding(.trailing, 8)
        .padding(.vertical, 12)
    }

    /// The empty place the frame is drawn around.
    private func hole(_ side: CGFloat) -> some View {
        Color.clear.frame(width: side, height: side)
            .anchorPreference(key: FramePlace.self, value: .bounds) { $0 }
            .frame(maxWidth: .infinity)
    }

    private func hint(_ font: Font) -> some View {
        Text(view.hint).font(font).tracking(-0.3).foregroundStyle(view.refused ? Palette.lensRefusedInk : .white)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
    }

    /// 1×, 2×, 3× and on, as far as this camera goes. Its place is kept, so that nothing moves once the camera is open.
    private var zoom: some View {
        let choices = ScanZoom.shared.choices(most: Float(lens.most), zoom: Float(lens.zoom))
        return HStack(spacing: 0) {
            ForEach(choices, id: \.ratio) { choice in
                Button { lens.zoom(to: CGFloat(choice.ratio)) } label: {
                    Text(choice.label).font(Face.time).dynamicTypeSize(...DynamicTypeSize.large).lineLimit(1).fixedSize()
                        .foregroundStyle(choice.lit ? Palette.lensInk : .white)
                        .frame(width: 40, height: 40)
                        .background(choice.lit ? .white : .clear, in: .circle)
                        .frame(width: 48, height: 48)
                        .contentShape(.circle)
                }
                .buttonStyle(PressStyle())
                .accessibilityLabel(words.zoomSpoken(ratio: choice.lit ? Float(lens.zoom) : choice.ratio))
                .accessibilityAddTraits(choice.lit ? .isSelected : [])
            }
        }
        .padding(.horizontal, choices.isEmpty ? 0 : 2)
        .frame(height: 48)
        .background(Palette.lensGlass, in: .capsule)
    }

    /// Close at the left; the light at the right, where the camera has one.
    private var tools: some View {
        HStack(spacing: 8) {
            Button(action: scan.close) {
                Image("close").resizable().frame(width: 20, height: 20).frame(width: 44, height: 44).background(Palette.lensGlass, in: .circle).contentShape(.circle)
            }
            .accessibilityLabel(words.CLOSE)
            Spacer()
            if lens.hasTorch {
                Button(action: lens.toggleTorch) {
                    Text(lens.torch ? words.TORCH_OFF : words.TORCH_ON).font(Face.time).padding(.horizontal, 18).frame(minHeight: 44).background(Palette.lensGlass, in: .capsule).contentShape(.capsule)
                }
            }
        }
        .foregroundStyle(.white)
        .buttonStyle(PressStyle())
    }
}

private struct FramePlace: PreferenceKey {
    static let defaultValue: Anchor<CGRect>? = nil
    static func reduce(value: inout Anchor<CGRect>?, nextValue: () -> Anchor<CGRect>?) { value = value ?? nextValue() }
}

/// Dark everywhere but in the frame, and the frame's four corners.
private struct Dimmed: View {
    let frame: CGRect
    let ink: Color

    var body: some View {
        let round = frame.width * 0.12
        ZStack {
            Path {
                $0.addRect(CGRect(x: -2000, y: -2000, width: 6000, height: 6000))
                $0.addRoundedRect(in: frame, cornerSize: CGSize(width: round, height: round), style: .circular)
            }
            .fill(Palette.lensDim, style: FillStyle(eoFill: true))
            corners(round).stroke(ink, style: StrokeStyle(lineWidth: frame.width * 0.021, lineCap: .round))
        }
        .animation(.easeOut(duration: 0.2), value: ink)
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }

    private func corners(_ round: CGFloat) -> Path {
        let arm = round + frame.width * 0.14
        return Path { path in
            for (x, y) in [(-1.0, -1.0), (1, -1), (1, 1), (-1, 1)] {
                let corner = CGPoint(x: x < 0 ? frame.minX : frame.maxX, y: y < 0 ? frame.minY : frame.maxY)
                path.move(to: CGPoint(x: corner.x, y: corner.y - y * arm))
                path.addArc(tangent1End: corner, tangent2End: CGPoint(x: corner.x - x * arm, y: corner.y), radius: round)
                path.addLine(to: CGPoint(x: corner.x - x * arm, y: corner.y))
            }
        }
    }
}

/// What to do, beside or under the camera. `small`: a phone on its side has room for the name and the button only.
private struct ScanPanel: View {
    let scan: ScanModel
    let view: Shared.ScanView
    let small: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    if !small { Image("attendance-glass").resizable().frame(width: 64, height: 64).padding(.bottom, 20).accessibilityHidden(true) }
                    Text(words.TITLE).font(small ? Face.emptyTitle : Face.panelTitle).tracking(-1).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
                    if !view.course.isEmpty { Text(view.course).font(Face.courseLine).foregroundStyle(Palette.muted).lineLimit(2).padding(.top, 5) }
                    if !small {
                        VStack(alignment: .leading, spacing: 18) { ForEach(words.steps.indices, id: \.self) { step($0 + 1, words.steps[$0]) } }.padding(.top, 25)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .scrollBounceBehavior(.basedOnSize)
            CodeButton(scan: scan, ground: Palette.card, ink: Palette.text).padding(.top, 14)
            if !small { Text(words.NOT_KEPT).font(Face.caption).foregroundStyle(Palette.muted).frame(maxWidth: .infinity).padding(.top, 16) }
        }
        .padding(small ? 20 : 28)
        .background(Palette.page, in: .rect(cornerRadius: 32, style: .continuous))
        .padding(small ? 12 : 24)
    }

    private func step(_ number: Int, _ line: String) -> some View {
        HStack(spacing: 12) {
            Text("\(number)").font(Face.pill).foregroundStyle(Palette.markInk).frame(width: 30, height: 30).background(Palette.markGround, in: .circle)
            Text(line).font(Face.body).foregroundStyle(Palette.body)
        }
        .accessibilityElement(children: .combine)
    }
}

private struct CodeButton: View {
    let scan: ScanModel
    let ground: Color
    let ink: Color

    var body: some View {
        SoftButton(label: CourseTexts.shared.CODE, icon: "code", ground: ground, ink: ink, action: scan.askCode)
    }
}

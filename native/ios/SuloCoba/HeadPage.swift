import Shared
import SwiftUI

/// A small page behind another: the way back on a strip of sky, and everything else, its title too, under it. `title` moves up
/// beside the way back once it has scrolled away.
struct HeadPage<Content: View>: View {
    let title: String
    /// For one that lies over the pages instead of behind another.
    var onBack: (() -> Void)?
    @ViewBuilder let content: Content
    @Environment(\.dismiss) private var dismiss
    @Environment(SkyModel.self) private var sky
    @Environment(\.colorScheme) private var scheme
    @State private var leftSky = false

    var body: some View {
        GeometryReader { space in
            let top = space.safeAreaInsets.top
            ScrollView {
                // The title is dark at night in light mode, so there the page lies over the sky as a sheet.
                let sheet = sky.night && scheme == .light
                VStack(alignment: .leading, spacing: 0) { content }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 22)
                    .padding(.top, sheet ? 26 : 0)
                    .background { if sheet { SkyHead<EmptyView, EmptyView>.sheetShape.fill(Palette.page) } }
                    .padding(.top, top + (sheet ? 65 : 75))
                    .padding(.bottom, 24)
                    .background(alignment: .top) { Sky(shape: .head).frame(height: top + 143) }
                    .onGeometryChange(for: Bool.self) { $0.frame(in: .global).minY < -62 } action: { leftSky = $0 }
            }
            .ignoresSafeArea(edges: .top)
        }
        .background(Palette.page)
        .background { if onBack == nil { SwipeBack() } }
        .overlay(alignment: .top) { PageBar(title: title, more: "", covered: leftSky, onBack: { if let onBack { onBack() } else { dismiss() } }, onMore: nil) }
    }
}

/// The same page on an iPad's right sheet.
struct SidePage<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 32)
                .padding(.vertical, 31)
        }
        .background(Palette.page)
    }
}

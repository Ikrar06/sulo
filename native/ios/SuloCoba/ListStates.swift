import Shared
import SwiftUI

/// What stands where the list would be. In the middle while it fits; with large text it scrolls instead of being cut.
/// `large`: alone on the iPad's one wide sheet, where Figma draws everything a quarter bigger.
struct EmptyList: View {
    let state: TaskListState
    let large: Bool
    let bottom: CGFloat
    private var scale: CGFloat { large ? 1.25 : 1 }

    var body: some View {
        GeometryReader { space in
            ScrollView {
                VStack(spacing: 8 * scale) {
                    art
                    let title = Texts.shared.emptyTitle(shows: state.shows)
                    if !title.isEmpty {
                        Text(title).font(large ? Face.emptyTitleLarge : Face.emptyTitle).tracking(-0.7 * scale)
                            .foregroundStyle(Palette.text)
                            .accessibilityAddTraits(.isHeader)
                    }
                    Text(Texts.shared.emptyHint(state: state)).font(large ? Face.emptyHintLarge : Face.emptyHint)
                        .lineSpacing(3 * scale)
                        .foregroundStyle(Palette.muted)
                }
                .multilineTextAlignment(.center)
                .frame(maxWidth: 300 * scale)
                .padding(.horizontal, 24)
                .padding(.top, 16)
                .padding(.bottom, bottom)
                .frame(maxWidth: .infinity, minHeight: space.size.height)
            }
            .scrollBounceBehavior(.always)
        }
    }

    @ViewBuilder private var art: some View {
        switch state.shows {
        case .noneYet: Image("tasks-glass").resizable().frame(width: 92 * scale, height: 92 * scale).accessibilityHidden(true)
        case .allClear: Image("mascot").resizable().frame(width: 150 * scale, height: 152.6 * scale).accessibilityHidden(true)
        case .noMatch: Image("search").resizable().frame(width: 44 * scale, height: 44 * scale).foregroundStyle(Palette.text).accessibilityHidden(true)
        default: EmptyView()
        }
    }
}

/// The bar on the sky that stands for the line under "Tugas", as tall as that line.
struct CountSkeleton: View {
    var width: CGFloat = 114

    var body: some View {
        Bone(width: width, height: 11.5, tone: Palette.boneSky, light: Palette.boneSkyLight)
            .frame(height: 20)
            .accessibilityHidden(true)
    }
}

/// The list's own shape while nothing has been read yet.
struct ListSkeleton: View {
    let edge: CGFloat

    var body: some View {
        // The bars are only laid over the free space, so a short screen cuts them instead of growing.
        Color.clear
            .overlay(alignment: .top) {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(TaskSkeleton.shared.groups.enumerated()), id: \.offset) { i, rows in
                        bone(104, 13).padding(.top, i == 0 ? 15.5 : 18.5).padding(.bottom, 4.5)
                        ForEach(Array(rows.enumerated()), id: \.offset) { _, row in TaskBone(row: row) }
                    }
                }
                .padding(.horizontal, edge)
            }
            .clipped()
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Texts.shared.LOADING)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat) -> some View {
        Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight)
    }
}

private struct TaskBone: View {
    let row: SkeletonRow

    var body: some View {
        HStack(spacing: 13) {
            bone(26, 26)
            VStack(alignment: .leading, spacing: 8.5) {
                bone(CGFloat(row.name), 11.9, gives: true)
                bone(CGFloat(row.course), 10.1, gives: true)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            bone(CGFloat(row.due), 10.4)
        }
        .frame(height: 54)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat, gives: Bool = false) -> some View {
        Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight, gives: gives)
    }
}

/// Only a few rows, for a page that shows more than tasks.
struct TaskBones: View {
    let rows: Int

    var body: some View {
        VStack(spacing: 0) {
            ForEach(Array(TaskSkeleton.shared.groups.flatMap { $0 }.prefix(rows).enumerated()), id: \.offset) { _, row in TaskBone(row: row) }
        }
        .accessibilityHidden(true)
    }
}

/// The iPad's right panel while the list beside it is still being read; that list already says so aloud.
struct DetailBones: View {
    var body: some View {
        Palette.page
            .overlay {
                GeometryReader { space in
                    ForEach(Array(DetailSkeleton.shared.bars(width: space.size.width).enumerated()), id: \.offset) { _, bar in
                        Bone(width: bar.width, height: bar.height, tone: Palette.bone, light: Palette.boneLight, radius: bar.radius)
                            .offset(x: bar.x, y: bar.y)
                    }
                }
            }
            .clipped()
            .accessibilityHidden(true)
    }
}

/// One grey bar with a light passing over it; still when the phone asks for less motion.
struct Bone: View {
    let width: CGFloat
    let height: CGFloat
    let tone: Color
    let light: Color
    /// Half the height when not given.
    var radius: CGFloat?
    /// Gets shorter where the column is thinner than drawn, instead of pushing the row out of it.
    var gives = false
    @Environment(\.still) private var still
    @State private var middle: CGFloat = -0.5

    var body: some View {
        RoundedRectangle(cornerRadius: radius ?? height / 2, style: .continuous)
            .fill(LinearGradient(colors: [tone, light, tone], startPoint: UnitPoint(x: middle - 0.5, y: 0.5), endPoint: UnitPoint(x: middle + 0.5, y: 0.5)))
            .frame(minWidth: gives ? 0 : width, maxWidth: width)
            .frame(height: height)
            .onAppear {
                guard !still else { return }
                withAnimation(.linear(duration: 1.6).repeatForever(autoreverses: false)) { middle = 1.5 }
            }
    }
}

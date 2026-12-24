import Shared
import SwiftUI

@MainActor
private func bone(_ width: CGFloat, _ height: CGFloat, _ radius: CGFloat? = nil) -> Bone {
    Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight, radius: radius)
}

struct CourseRowsSkeleton: View {
    let edge: CGFloat

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(CourseSkeleton.shared.rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: 13) {
                    bone(42, 42, 12)
                    VStack(alignment: .leading, spacing: 8.5) {
                        bone(CGFloat(row.name), 11.9)
                        bone(CGFloat(row.line), 10.1)
                    }
                    Spacer(minLength: 0)
                    if row.fresh { bone(52, 29) }
                    bone(44, 44)
                }
                .frame(height: 65)
            }
            bone(104, 11.9).frame(height: 44)
        }
        .padding(.horizontal, edge)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(CourseTexts.shared.LOADING)
    }
}

/// The inside of a course page while SIKOLA has not answered yet.
struct CourseBodySkeleton: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(CourseSkeleton.shared.files.enumerated()), id: \.offset) { i, files in
                HStack {
                    bone(i == 0 ? 96 : 104, 13)
                    Spacer(minLength: 0)
                    if i == 0 { bone(32, 10.4) }
                }
                .padding(.top, i == 0 ? 22 : 18)
                .padding(.bottom, 4.5)
                ForEach(Array(files.enumerated()), id: \.offset) { _, file in line(file) }
            }
            HStack {
                bone(108, 13)
                Spacer(minLength: 0)
                bone(90, 10.4)
            }
            .padding(.top, 18)
            .padding(.bottom, 12)
            pieces
            HStack(spacing: 16) {
                ForEach(Array(CourseSkeleton.shared.legend.enumerated()), id: \.offset) { _, width in bone(CGFloat(width.intValue), 10.1) }
            }
            .padding(.top, 14)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(CourseTexts.shared.LOADING_PART)
    }

    private func line(_ file: FileBones) -> some View {
        HStack(spacing: 13) {
            bone(40, 40, 12).frame(width: 44)
            VStack(alignment: .leading, spacing: 8.5) {
                bone(CGFloat(file.name), 11.9)
                bone(CGFloat(file.line), 10.1)
            }
            Spacer(minLength: 0)
            bone(CGFloat(file.pill), CGFloat(file.pillHeight))
        }
        .frame(height: 65)
    }

    private var pieces: some View {
        GeometryReader { space in
            let count = Int(CourseSkeleton.shared.PIECES)
            HStack(spacing: 5) {
                ForEach(0 ..< count, id: \.self) { _ in bone(max(0, (space.size.width - 5 * CGFloat(count - 1)) / CGFloat(count)), 24, 8) }
            }
        }
        .frame(height: 24)
    }
}

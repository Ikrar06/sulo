package dev.ikrar.sulo.shared

/** The thirteen expressions, as in the extension (components/mascot/life.ts). */
public enum class MascotMood { NEUTRAL, HAPPY, PROUD, WINK, CELEBRATE, BUSY, KEEN, WORRIED, SURPRISED, SAD, STALE, SLEEPY, DIZZY }

/** An expression that stands still: for small sizes, less motion, and pictures. */
public fun still(mood: MascotMood): MascotMoment {
    fun moment(pose: MascotPose, eyes: MascotEyes) = MascotMoment(0.0, 0.0, 0.0, pose, eyes)
    return when (mood) {
        MascotMood.NEUTRAL -> moment(MascotPose(), MascotEyes())
        MascotMood.HAPPY -> moment(MascotPose(bright = 0.8, stretch = 0.02, puff = 0.05), MascotEyes(EyeForm.HAPPY))
        MascotMood.PROUD -> moment(MascotPose(bright = 0.45, stretch = 0.085, puff = -0.05, lean = -0.014, ear = 0.35), MascotEyes(EyeForm.HAPPY, lookY = -1.25))
        MascotMood.WINK -> moment(MascotPose(bright = 0.35, lean = 0.045, stretch = 0.015, ear = 0.25), MascotEyes(wink = 1.0))
        MascotMood.CELEBRATE -> moment(MascotPose(bright = 1.0, stretch = 0.045, puff = 0.05, ear = 0.6), MascotEyes(EyeForm.STAR))
        MascotMood.BUSY -> moment(MascotPose(bright = 0.3, lean = 0.085, tip = 0.03, stretch = -0.015), MascotEyes(cut = 0.1, slant = 5.0, scale = 0.94, lookY = 0.1))
        MascotMood.KEEN -> moment(MascotPose(alarm = 0.3, stretch = 0.05, puff = -0.01, ear = 0.9), MascotEyes(cut = 0.17, slant = 9.0, scale = 1.04, lookY = 0.15))
        MascotMood.WORRIED -> moment(MascotPose(alarm = 1.0, stretch = -0.03), MascotEyes(scale = 0.74, brow = 9.0, lookY = -0.2))
        MascotMood.SURPRISED -> moment(MascotPose(bright = 0.35, stretch = 0.075, puff = 0.02, ear = 1.15), MascotEyes(EyeForm.WIDE, scale = 1.06, lookY = -0.3))
        MascotMood.SAD -> moment(MascotPose(blue = 0.85, stretch = -0.055, puff = -0.04, droop = 0.1, ear = -0.55), MascotEyes(cut = 0.24, slant = -16.0, scale = 1.05, lookY = 0.7))
        MascotMood.STALE -> moment(MascotPose(dim = 0.9, droop = 0.11, stretch = -0.07, puff = -0.05), MascotEyes(lid = 0.24, brow = 9.0, lookY = 0.6))
        MascotMood.SLEEPY -> moment(MascotPose(dim = 0.5, stretch = -0.09, puff = 0.02, droop = 0.085, ear = -0.35), MascotEyes(EyeForm.SLEEP, lookY = 0.35))
        MascotMood.DIZZY -> moment(MascotPose(dim = 0.35, stretch = -0.03, droop = 0.03, ear = -0.35), MascotEyes(EyeForm.DIZZY))
    }
}

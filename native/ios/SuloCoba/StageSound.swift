import AVFoundation
import Shared

/// What is heard at "Terkumpul". Ambient: the silent switch silences it, and music that is playing goes on.
@MainActor
final class StageSound {
    private var players: [String: AVAudioPlayer] = [:]

    /// While the files are on their way: opened only when they are heard, they would hold up a frame.
    func load() {
        guard players.isEmpty else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        for cue in CelebrationCue.entries {
            guard let url = Bundle.main.url(forResource: cue.file, withExtension: "m4a"), let player = try? AVAudioPlayer(contentsOf: url) else { continue }
            player.prepareToPlay()
            players[cue.file] = player
        }
    }

    @discardableResult
    func play(_ cue: CelebrationCue) -> Bool {
        players[cue.file]?.play() ?? false
    }

    /// What is still sounding fades out; cut off it would click.
    func hush() {
        for player in players.values where player.isPlaying { player.setVolume(0, fadeDuration: 0.12) }
    }

    func empty() {
        players.values.forEach { $0.stop() }
        players = [:]
    }
}

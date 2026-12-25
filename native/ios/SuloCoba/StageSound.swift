import AVFoundation
import Shared

/// What is heard at the great moments, each sound by the name of its file. Ambient: the silent switch silences it, and music that is playing goes on.
@MainActor
final class StageSound {
    /// The student may want none of them.
    static var on = true
    private var players: [String: AVAudioPlayer] = [:]

    /// Ahead of time: opened only when they are heard, they would hold up a frame.
    func load(_ files: [String]) {
        guard players.isEmpty else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        for file in files {
            guard let url = Bundle.main.url(forResource: file, withExtension: "m4a"), let player = try? AVAudioPlayer(contentsOf: url) else { continue }
            player.prepareToPlay()
            players[file] = player
        }
    }

    @discardableResult
    func play(_ file: String, volume: Float = 1) -> Bool {
        guard Self.on, let player = players[file] else { return false }
        // Hushed the last time, perhaps.
        player.volume = volume
        player.currentTime = 0
        return player.play()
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

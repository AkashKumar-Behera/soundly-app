import SwiftUI

struct FloatingMiniPlayer: View {
    @ObservedObject var player: AudioPlayerService
    let onOpen: () -> Void

    var body: some View {
        if let song = player.currentSong {
            HStack(spacing: 12) {
                AsyncImage(url: APIClient.shared.thumbURL(for: song)) { img in
                    img.resizable().scaledToFill()
                } placeholder: {
                    RoundedRectangle(cornerRadius: 10).fill(Color.gray.opacity(0.25))
                }
                .frame(width: 46, height: 46)
                .clipShape(RoundedRectangle(cornerRadius: 10))

                VStack(alignment: .leading, spacing: 2) {
                    Text(song.title).font(.subheadline.bold()).foregroundColor(.white).lineLimit(1)
                    Text(song.artist).font(.caption).foregroundColor(.secondary).lineLimit(1)
                }
                Spacer()
                Button(action: { player.togglePlayPause() }) {
                    Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                        .font(.title3)
                        .foregroundColor(SoundlyGreen)
                        .frame(width: 36, height: 36)
                        .background(SoundlyGreen.opacity(0.15))
                        .clipShape(Circle())
                }
                Button(action: { player.next() }) {
                    Image(systemName: "forward.end.fill")
                        .foregroundColor(.white)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(SoundlySurface.opacity(0.96))
            .clipShape(RoundedRectangle(cornerRadius: 22))
            .shadow(color: .black.opacity(0.45), radius: 10, y: 4)
            .onTapGesture(perform: onOpen)
        }
    }
}

struct FullPlayerView: View {
    @ObservedObject var vm: AppViewModel
    @State private var showQueue = false
    @State private var showLyrics = false

    var body: some View {
        VStack(spacing: 22) {
            Capsule().fill(Color.secondary.opacity(0.4)).frame(width: 40, height: 5).padding(.top, 12)
            if let song = vm.player.currentSong {
                AsyncImage(url: APIClient.shared.thumbURL(for: song)) { img in
                    img.resizable().scaledToFill()
                } placeholder: {
                    RoundedRectangle(cornerRadius: 24).fill(SoundlySurface)
                }
                .frame(width: 280, height: 280)
                .clipShape(RoundedRectangle(cornerRadius: 24))

                VStack(spacing: 4) {
                    Text(song.title).font(.title2.bold()).foregroundColor(.white).lineLimit(2).multilineTextAlignment(.center)
                    Text(song.artist).font(.subheadline).foregroundColor(.secondary)
                }

                Slider(
                    value: Binding(
                        get: { vm.player.positionSec },
                        set: { vm.player.seek(to: $0) }
                    ),
                    in: 0...max(vm.player.durationSec, 1)
                )
                .tint(SoundlyGreen)
                .padding(.horizontal, 24)

                HStack(spacing: 36) {
                    Button(action: { vm.player.previous() }) {
                        Image(systemName: "backward.end.fill").font(.title).foregroundColor(.white)
                    }
                    Button(action: { vm.player.togglePlayPause() }) {
                        Image(systemName: vm.player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                            .font(.system(size: 62))
                            .foregroundColor(SoundlyGreen)
                    }
                    Button(action: { vm.player.next() }) {
                        Image(systemName: "forward.end.fill").font(.title).foregroundColor(.white)
                    }
                }

                HStack(spacing: 24) {
                    Button { showLyrics = true; Task { await vm.loadLyricsForCurrent() } } label: {
                        Label("Lyrics", systemImage: "quote.bubble")
                    }
                    Button { showQueue = true } label: {
                        Label("Queue (\(vm.player.queue.count))", systemImage: "list.bullet")
                    }
                }
                .foregroundColor(.white)
            }
            Spacer()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(SoundlyGraphite.ignoresSafeArea())
        .sheet(isPresented: $showQueue) {
            NavigationStack {
                List(Array(vm.player.queue.enumerated()), id: \.element.id) { idx, s in
                    Button {
                        vm.player.play(songs: vm.player.queue, startIndex: idx)
                        showQueue = false
                    } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(s.title).foregroundColor(idx == vm.player.currentIndex ? SoundlyGreen : .white)
                                Text(s.artist).font(.caption).foregroundColor(.secondary)
                            }
                            Spacer()
                        }
                    }
                }
                .navigationTitle("Up Next")
            }
        }
        .sheet(isPresented: $showLyrics) {
            NavigationStack {
                ScrollView {
                    Text(vm.lyricsText ?? "No lyrics available for this track.")
                        .foregroundColor(.white)
                        .padding(20)
                }
                .background(SoundlyGraphite.ignoresSafeArea())
                .navigationTitle("Lyrics")
            }
        }
    }
}

import SwiftUI
import AVFoundation

@main
struct SoundlyApp: App {
    @StateObject private var player = SoundlyAudioPlayer()
    @AppStorage("showRequestButton") private var showRequestButton: Bool = false

    var body: some Scene {
        WindowGroup {
            TabView {
                NavigationStack {
                    VStack(spacing: 16) {
                        Text("Soundly for iOS")
                            .font(.title.bold())
                            .foregroundColor(.white)
                        Text("KMP Shared Core + AVPlayer + Lock Screen Controls")
                            .font(.subheadline)
                            .foregroundColor(.gray)
                            .multilineTextAlignment(.center)
                        if let title = player.currentTitle {
                            VStack(spacing: 8) {
                                Text(title).font(.headline).foregroundColor(.white)
                                Text(player.currentArtist ?? "").font(.caption).foregroundColor(.gray)
                                Button(player.isPlaying ? "Pause" : "Play") {
                                    player.togglePlayPause()
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(Color(red: 0.12, green: 0.84, blue: 0.38))
                            }
                            .padding()
                            .background(Color.white.opacity(0.08))
                            .cornerRadius(18)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color(red: 0.07, green: 0.07, blue: 0.08).ignoresSafeArea())
                    .navigationTitle("Home")
                }
                .tabItem { Label("Home", systemImage: "house.fill") }

                SettingsView(showRequestButton: $showRequestButton)
                    .tabItem { Label("Settings", systemImage: "gearshape.fill") }
            }
            .preferredColorScheme(.dark)
        }
    }
}

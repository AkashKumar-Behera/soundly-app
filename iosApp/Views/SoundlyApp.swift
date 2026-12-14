import SwiftUI

let SoundlyGraphite = Color(red: 0.07, green: 0.07, blue: 0.08)
let SoundlySurface = Color(red: 0.11, green: 0.11, blue: 0.13)
let SoundlyGreen = Color(red: 0.12, green: 0.84, blue: 0.38)

@main
struct SoundlyApp: App {
    @StateObject private var vm = AppViewModel()
    @State private var showFullPlayer = false
    @State private var showProfile = false

    var body: some Scene {
        WindowGroup {
            ZStack(alignment: .bottom) {
                TabView {
                    HomeView(vm: vm, onOpenProfile: { showProfile = true })
                        .tabItem { Label("Home", systemImage: "house.fill") }

                    SearchView(vm: vm)
                        .tabItem { Label("Search", systemImage: "magnifyingglass") }

                    LibraryView(vm: vm)
                        .tabItem { Label("Library", systemImage: "music.note.list") }

                    JamView(vm: vm)
                        .tabItem { Label("Jam", systemImage: "person.3.fill") }
                }
                .tint(SoundlyGreen)

                if vm.player.currentSong != nil {
                    FloatingMiniPlayer(player: vm.player, onOpen: { showFullPlayer = true })
                        .padding(.horizontal, 12)
                        .padding(.bottom, 58)
                }
            }
            .preferredColorScheme(.dark)
            .sheet(isPresented: $showFullPlayer) {
                FullPlayerView(vm: vm)
            }
            .sheet(isPresented: $showProfile) {
                ProfileView(vm: vm)
            }
        }
    }
}

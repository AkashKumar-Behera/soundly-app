import SwiftUI

struct HomeView: View {
    @ObservedObject var vm: AppViewModel
    let onOpenProfile: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    if vm.user == nil {
                        LoginCardView(vm: vm)
                    }
                    if !vm.songs.isEmpty {
                        Text("Recently Added").font(.title3.bold()).foregroundColor(.white)
                        LazyVStack(spacing: 10) {
                            ForEach(Array(vm.songs.enumerated()), id: \.element.id) { idx, song in
                                SongRowView(song: song, showRequest: false, onPlay: {
                                    vm.player.play(songs: vm.songs, startIndex: idx)
                                }, onRequest: {})
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 120)
            }
            .background(SoundlyGraphite.ignoresSafeArea())
            .navigationTitle("Soundly")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: onOpenProfile) {
                        Image(systemName: "person.crop.circle.fill")
                            .font(.title2)
                            .foregroundColor(SoundlyGreen)
                    }
                }
            }
        }
    }
}

struct SearchView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                HStack {
                    TextField("Search songs & YouTube", text: $vm.searchQuery)
                        .textFieldStyle(.roundedBorder)
                        .onSubmit { Task { await vm.performSearch() } }
                    Button("Go") { Task { await vm.performSearch() } }
                        .buttonStyle(.borderedProminent)
                        .tint(SoundlyGreen)
                }
                .padding(.horizontal, 16)

                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(Array(vm.searchResults.enumerated()), id: \.element.id) { idx, song in
                            SongRowView(
                                song: song,
                                showRequest: vm.showRequestButton && song.isYouTube,
                                onPlay: { vm.player.play(songs: vm.searchResults, startIndex: idx) },
                                onRequest: { vm.requestSong(song) }
                            )
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 120)
                }
            }
            .background(SoundlyGraphite.ignoresSafeArea())
            .navigationTitle("Search")
        }
    }
}

struct LibraryView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Playlists") {
                    ForEach(vm.playlists) { pl in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(pl.name).font(.headline)
                            Text("\(pl.songCount) songs").font(.caption).foregroundColor(.secondary)
                        }
                    }
                }
                Section("Song Requests") {
                    if vm.requests.isEmpty {
                        Text("No requests yet").foregroundColor(.secondary)
                    } else {
                        ForEach(vm.requests) { r in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(r.title).font(.headline)
                                Text("\(r.channel) · \(r.status)").font(.caption).foregroundColor(.secondary)
                            }
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(SoundlyGraphite.ignoresSafeArea())
            .navigationTitle("Library")
        }
    }
}

struct SongRowView: View {
    let song: Song
    let showRequest: Bool
    let onPlay: () -> Void
    let onRequest: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            AsyncImage(url: APIClient.shared.thumbURL(for: song)) { img in
                img.resizable().scaledToFill()
            } placeholder: {
                RoundedRectangle(cornerRadius: 10).fill(SoundlySurface)
            }
            .frame(width: 48, height: 48)
            .clipShape(RoundedRectangle(cornerRadius: 10))

            VStack(alignment: .leading, spacing: 2) {
                Text(song.title).font(.subheadline.bold()).foregroundColor(.white).lineLimit(1)
                Text(song.artist).font(.caption).foregroundColor(.secondary).lineLimit(1)
            }
            Spacer()
            if showRequest {
                Button("Request", action: onRequest)
                    .font(.caption.bold())
                    .buttonStyle(.bordered)
                    .tint(SoundlyGreen)
            }
        }
        .padding(10)
        .background(SoundlySurface)
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .onTapGesture(perform: onPlay)
    }
}

import SwiftUI

struct JamView: View {
    @ObservedObject var vm: AppViewModel
    @State private var chatText = ""
    @State private var showChat = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                VStack(spacing: 12) {
                    Text("Jam Star Network").font(.headline).foregroundColor(SoundlyGreen)
                    ZStack {
                        ForEach(Array(vm.jamMembers.dropFirst().enumerated()), id: \.element.id) { idx, m in
                            let angle = (2 * Double.pi * Double(idx)) / Double(max(vm.jamMembers.count - 1, 1))
                            VStack(spacing: 4) {
                                Circle().fill(SoundlySurface).frame(width: 44, height: 44)
                                    .overlay(Text(String(m.name.prefix(1))).bold().foregroundColor(.white))
                                Text(m.name).font(.caption2).foregroundColor(.white)
                            }
                            .offset(x: cos(angle) * 78, y: sin(angle) * 78)
                        }
                        if let host = vm.jamMembers.first {
                            VStack(spacing: 4) {
                                Circle().fill(SoundlyGreen).frame(width: 58, height: 58)
                                    .overlay(Text(String(host.name.prefix(1))).bold().foregroundColor(.black))
                                Text(host.name).font(.caption).foregroundColor(.white)
                            }
                        }
                    }
                    .frame(height: 210)
                    Button("Open Room Chat") { showChat = true }
                        .buttonStyle(.borderedProminent)
                        .tint(SoundlyGreen)
                }
                .padding()
                .frame(maxWidth: .infinity)
                .background(SoundlySurface)
                .clipShape(RoundedRectangle(cornerRadius: 22))
                .padding(.horizontal, 16)
                Spacer()
            }
            .background(SoundlyGraphite.ignoresSafeArea())
            .navigationTitle("Jam")
            .sheet(isPresented: $showChat) {
                NavigationStack {
                    VStack {
                        List(vm.jamChat) { msg in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(msg.name).font(.caption.bold()).foregroundColor(SoundlyGreen)
                                Text(msg.text).foregroundColor(.white)
                            }
                        }
                        if vm.user?.hasPro == true {
                            HStack {
                                TextField("Message", text: $chatText).textFieldStyle(.roundedBorder)
                                Button("Send") { vm.sendJamChat(chatText); chatText = "" }
                                    .buttonStyle(.borderedProminent)
                                    .tint(SoundlyGreen)
                            }
                            .padding()
                        } else {
                            Label("Room chat is a Pro perk", systemImage: "lock.fill")
                                .foregroundColor(SoundlyGreen)
                                .padding()
                        }
                    }
                    .navigationTitle("Room Chat")
                }
            }
        }
    }
}

struct ProfileView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        NavigationStack {
            List {
                if let u = vm.user {
                    Section {
                        HStack(spacing: 14) {
                            Circle().fill(SoundlyGreen).frame(width: 56, height: 56)
                                .overlay(Text(String(u.name.prefix(1))).font(.title2.bold()).foregroundColor(.black))
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(u.name).font(.headline)
                                    if u.hasPro {
                                        Text("PRO").font(.caption2.bold()).padding(.horizontal, 6).padding(.vertical, 2)
                                            .background(SoundlyGreen.opacity(0.2)).foregroundColor(SoundlyGreen).clipShape(Capsule())
                                    }
                                }
                                Text("\(u.email) · \(u.role)").font(.caption).foregroundColor(.secondary)
                            }
                        }
                    }
                }

                Section("Account & Social") {
                    NavigationLink("Friends Search") { FriendsSearchView(vm: vm) }
                    NavigationLink("Soundly Pro") { ProPerksView(isPro: vm.user?.hasPro == true) }
                    NavigationLink("Settings & Themes") { SettingsView(vm: vm) }
                    if vm.user?.isAdmin == true {
                        NavigationLink("Admin Overview") {
                            Text("Admin panel synced with soundly.zemx.in").padding()
                        }
                    }
                }

                if vm.user != nil {
                    Section {
                        Button("Sign Out", role: .destructive) { vm.signOut() }
                    }
                }
            }
            .navigationTitle("Profile")
        }
    }
}

struct FriendsSearchView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        VStack {
            HStack {
                TextField("Search people on Soundly", text: $vm.friendQuery)
                    .textFieldStyle(.roundedBorder)
                    .onSubmit { Task { await vm.searchFriends() } }
                Button("Search") { Task { await vm.searchFriends() } }
            }
            .padding()
            List(vm.friends) { f in
                HStack {
                    VStack(alignment: .leading) {
                        Text(f.name).font(.headline)
                        Text("@\(f.username)").font(.caption).foregroundColor(.secondary)
                    }
                    Spacer()
                    Button(f.isFollowing ? "Following" : "Follow") { vm.toggleFollow(f) }
                        .buttonStyle(.bordered)
                        .tint(SoundlyGreen)
                }
            }
        }
        .navigationTitle("Friends")
    }
}

struct ProPerksView: View {
    let isPro: Bool
    private let perks = [
        "Alternate app icons & custom themes",
        "Animated avatar & profile banner",
        "Up to 20 listeners in Jam + Room Chat + Host controls",
        "25+ daily song requests",
        "Highest audio quality & Monthly Wrapped",
    ]

    var body: some View {
        List {
            Section {
                Text(isPro ? "Soundly Pro is active on your account." : "Ask your server admin to enable Pro.")
                    .foregroundColor(isPro ? SoundlyGreen : .secondary)
            }
            Section("Perks") {
                ForEach(perks, id: \.self) { p in
                    Label(p, systemImage: isPro ? "checkmark.circle.fill" : "lock.fill")
                        .foregroundColor(isPro ? .white : .secondary)
                }
            }
        }
        .navigationTitle("Soundly Pro")
    }
}

struct SettingsView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        Form {
            Section("Appearance") {
                Picker("Theme", selection: $vm.appTheme) {
                    ForEach(AppTheme.allCases) { t in Text(t.rawValue).tag(t.rawValue) }
                }
                Picker("Dynamic style", selection: $vm.dynamicStyle) {
                    ForEach(DynamicStyle.allCases) { s in Text(s.rawValue).tag(s.rawValue) }
                }
            }
            Section("Playback & Library") {
                Toggle("Show Request button", isOn: $vm.showRequestButton)
            }
        }
        .navigationTitle("Settings")
    }
}

struct LoginCardView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        VStack(spacing: 12) {
            Text("Sign in to Soundly").font(.title3.bold()).foregroundColor(.white)
            TextField("New user invite code (optional)", text: $vm.inviteCode)
                .textFieldStyle(.roundedBorder)
                .onChange(of: vm.inviteCode) { _ in vm.validateInvite() }
            if let valid = vm.inviteValid {
                Text(valid ? "Invite code is valid" : "Invalid or expired invite")
                    .font(.caption)
                    .foregroundColor(valid ? SoundlyGreen : .red)
            }
            Button("Sign in with Google") { vm.startGoogleLogin() }
                .buttonStyle(.borderedProminent)
                .tint(SoundlyGreen)
                .frame(maxWidth: .infinity)
            Button("Link with watch code") { vm.startWatchCode() }
                .buttonStyle(.bordered)
            if let code = vm.watchCode {
                Text("Watch code: \(code)").font(.headline.monospaced()).foregroundColor(SoundlyGreen)
            }
        }
        .padding(18)
        .background(SoundlySurface)
        .clipShape(RoundedRectangle(cornerRadius: 20))
    }
}

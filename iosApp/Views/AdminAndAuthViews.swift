import SwiftUI

// MARK: - Sign In Overlay (Full Android SignIn.kt Parity)

struct SignInOverlayView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 24) {
                    Spacer(minLength: 40)

                    // Soundly Mark
                    VStack(spacing: 12) {
                        Image(systemName: "waveform")
                            .font(.system(size: 42, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .frame(width: 84, height: 84)
                            .background(theme.accent, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                            .shadow(color: theme.accent.opacity(0.4), radius: 20, y: 8)

                        Text("Sign in to Soundly")
                            .font(.system(size: 28, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Text("Your personal music server, everywhere.")
                            .font(.system(size: 15))
                            .foregroundStyle(theme.onSurfaceMuted)
                    }

                    if let pairing = vm.pairing {
                        // Watch-code Pairing State
                        VStack(spacing: 18) {
                            Text(pairing.code)
                                .font(.system(size: 38, weight: .heavy, design: .monospaced))
                                .tracking(6)
                                .foregroundStyle(theme.accent)
                                .padding(.vertical, 18)
                                .frame(maxWidth: .infinity)
                                .liquidGlass(cornerRadius: 20)

                            HStack(spacing: 8) {
                                ProgressView().tint(theme.accent)
                                Text("Waiting for approval…")
                                    .font(.system(size: 14, weight: .medium))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }

                            VStack(alignment: .leading, spacing: 10) {
                                stepRow("1", "Open Soundly on the web or another signed-in device.")
                                stepRow("2", "Go to Settings → Link a device.")
                                stepRow("3", "Enter the 6-character code above and approve.")
                            }
                            .padding(16)
                            .liquidGlass(cornerRadius: 18)

                            Button("Cancel") {
                                vm.cancelPairing()
                            }
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(theme.onSurfaceMuted)
                        }
                        .padding(.horizontal, 24)
                    } else {
                        // Normal Sign-In Options
                        VStack(spacing: 14) {
                            // Optional Invite Code Field
                            HStack {
                                TextField("New user invite code (optional)", text: $vm.inviteCode)
                                    .foregroundStyle(theme.onSurface)
                                    .autocorrectionDisabled()
                                    .textInputAutocapitalization(.never)
                                    .onChange(of: vm.inviteCode) { _ in
                                        Task { await vm.validateInvite() }
                                    }
                                if let valid = vm.inviteValid {
                                    Image(systemName: valid ? "checkmark.circle.fill" : "xmark.circle.fill")
                                        .foregroundStyle(valid ? .green : .red)
                                }
                            }
                            .padding(14)
                            .liquidGlass(cornerRadius: 16)

                            // Google Sign-In (only shown if googleIOSClientId is configured)
                            if GoogleAuthService.shared.isConfigured {
                                Button {
                                    Task { await vm.signInWithGoogle() }
                                } label: {
                                    Label("Sign in with Google", systemImage: "person.badge.key.fill")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(theme.onAccent)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 15)
                                        .background(theme.accent, in: Capsule())
                                }
                                .buttonStyle(ScalePressStyle())
                                .disabled(vm.authBusy)
                            }

                            // Link with Code (Watch Pairing Flow)
                            Button {
                                Task { await vm.startWatchPairing() }
                            } label: {
                                Label("Link with code", systemImage: "qrcode")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(GoogleAuthService.shared.isConfigured ? theme.onSurface : theme.onAccent)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(
                                        GoogleAuthService.shared.isConfigured ? AnyShapeStyle(theme.surfaceContainer) : AnyShapeStyle(theme.accent),
                                        in: Capsule()
                                    )
                            }
                            .buttonStyle(ScalePressStyle())
                            .disabled(vm.authBusy)

                            // Preview as Guest
                            Button {
                                Task { await vm.signInAsGuest() }
                            } label: {
                                Text("Preview as guest")
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .liquidGlass(cornerRadius: 24)
                            }
                            .buttonStyle(ScalePressStyle())
                            .disabled(vm.authBusy)

                            // Skip / Continue with Demo Data
                            Button {
                                vm.continueWithDemo()
                            } label: {
                                Text("Continue with demo data")
                                    .font(.system(size: 14, weight: .medium))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .padding(.vertical, 8)
                            }
                        }
                        .padding(.horizontal, 24)
                    }

                    if let err = vm.signInError {
                        Text(err)
                            .font(.system(size: 13))
                            .foregroundStyle(.red)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }
                }
                .padding(.bottom, 40)
            }
        }
    }

    private func stepRow(_ num: String, _ text: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text(num)
                .font(.system(size: 12, weight: .bold, design: .monospaced))
                .foregroundStyle(theme.onAccent)
                .frame(width: 22, height: 22)
                .background(theme.accent, in: Circle())
            Text(text)
                .font(.system(size: 14))
                .foregroundStyle(theme.onSurface)
            Spacer()
        }
    }
}

// MARK: - Update Overlay (version.json + "What's new" + /apps IPA download)

struct UpdateOverlayView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    let info: UpdateInfo

    private var isRequired: Bool {
        info.isRequired(current: UpdaterService.shared.currentBuildCode)
    }

    var body: some View {
        ZStack {
            Color.black.opacity(isRequired ? 0.92 : 0.55).ignoresSafeArea()

            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Image(systemName: "arrow.down.app.fill")
                        .font(.system(size: 26))
                        .foregroundStyle(theme.accent)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Update available · v\(info.versionName)")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        if !info.notes.isEmpty {
                            Text(info.notes)
                                .font(.system(size: 13))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }
                    }
                    Spacer()
                }

                if !info.changes.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("What's new")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(theme.accent)
                        ForEach(info.changes, id: \.self) { point in
                            HStack(alignment: .top, spacing: 8) {
                                Text("•").foregroundStyle(theme.accent)
                                Text(point)
                                    .font(.system(size: 14))
                                    .foregroundStyle(theme.onSurface)
                            }
                        }
                    }
                }

                HStack(spacing: 10) {
                    if !isRequired {
                        Button("Not now") {
                            vm.updateInfo = nil
                        }
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .liquidGlass(cornerRadius: 20)
                    }

                    if let appsURL = UpdaterService.shared.appsPageURL(baseURL: APIClient.shared.baseURL) {
                        Link(destination: appsURL) {
                            Text("Download IPA")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(theme.accent, in: Capsule())
                        }
                    }
                }
            }
            .padding(22)
            .liquidGlass(cornerRadius: 26, opacity: 0.94)
            .padding(.horizontal, 22)
        }
    }
}

// MARK: - Alarm Ringing Overlay

struct AlarmRingingOverlayView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 24) {
                Image(systemName: "alarm.fill")
                    .font(.system(size: 56))
                    .foregroundStyle(theme.accent)
                Text("Wake up")
                    .font(.system(size: 34, weight: .heavy))
                    .foregroundStyle(theme.onSurface)
                Text(player.currentSong?.title ?? "Soundly Alarm")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundStyle(theme.onSurfaceMuted)

                HStack(spacing: 14) {
                    Button("Snooze \(SessionStore.shared.alarmSnooze) min") {
                        player.pause()
                        vm.alarmRinging = false
                        vm.toast("Snoozed for \(SessionStore.shared.alarmSnooze) min")
                    }
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .padding(.horizontal, 22).padding(.vertical, 14)
                    .liquidGlass(cornerRadius: 24)

                    Button("Stop") {
                        player.pause()
                        vm.alarmRinging = false
                    }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 32).padding(.vertical, 14)
                    .background(theme.accent, in: Capsule())
                }
            }
        }
    }
}

// MARK: - Admin Panel (11 Tabs — Exact Android Admin.kt Endpoint & Action Parity)

struct AdminPanelView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    private let tabs = ["Overview", "Queue", "Songs", "Repair list", "Users", "Invites", "Artists", "Categories", "Lyrics", "Karaoke", "Settings", "Activity"]
    @State private var selectedTab = "Overview"
    @State private var payload: [String: Any] = [:]
    @State private var secondaryPayload: [String: Any] = [:]
    @State private var loading = false
    @State private var error: String? = nil
    @State private var songSearch = ""

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 12) {
                PageHeaderView(title: "Admin panel") { dismiss() }

                if !vm.user.isAdmin {
                    Spacer()
                    EmptyStateView(icon: "lock.shield", title: "Admins only", message: "You do not have permission to view this dashboard.")
                    Spacer()
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(tabs, id: \.self) { t in
                                Button(t) {
                                    selectedTab = t
                                    Task { await loadTab() }
                                }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(selectedTab == t ? theme.onAccent : theme.onSurface)
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(selectedTab == t ? theme.accent : theme.surfaceContainer, in: Capsule())
                            }
                        }
                        .padding(.horizontal, 20)
                    }

                    if loading {
                        Spacer()
                        ProgressView().tint(theme.accent)
                        Spacer()
                    } else if let error {
                        Spacer()
                        EmptyStateView(icon: "exclamationmark.triangle", title: "Could not load", message: error, buttonTitle: "Retry") {
                            Task { await loadTab() }
                        }
                        Spacer()
                    } else {
                        ScrollView(showsIndicators: false) {
                            LazyVStack(alignment: .leading, spacing: 12) {
                                adminTabContent
                            }
                            .padding(.horizontal, 20)
                            .padding(.bottom, 100)
                        }
                    }
                }
            }
        }
        .task { await loadTab() }
    }

    @ViewBuilder
    private var adminTabContent: some View {
        switch selectedTab {
        case "Overview":
            let users = (payload["users"] as? Int) ?? 0
            let songs = (payload["songs"] as? Int) ?? 0
            let plays7d = (payload["plays7d"] as? Int) ?? (secondaryPayload["totalPlays"] as? Int) ?? 0
            HStack(spacing: 10) {
                metricBox("Users", "\(users)")
                metricBox("Songs", "\(songs)")
                metricBox("Plays 7d", "\(plays7d)")
            }
            .frame(maxWidth: .infinity)

            if let byDay = secondaryPayload["byDay"] as? [[String: Any]], !byDay.isEmpty {
                let maxVal = max(1, byDay.compactMap { $0["plays"] as? Int }.max() ?? 1)
                VStack(alignment: .leading, spacing: 10) {
                    Text("Plays (last 14 days)")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    HStack(alignment: .bottom, spacing: 4) {
                        ForEach(Array(byDay.suffix(14).enumerated()), id: \.offset) { _, d in
                            let v = (d["plays"] as? Int) ?? 0
                            let h = max(6, CGFloat(v) / CGFloat(maxVal) * 72)
                            RoundedRectangle(cornerRadius: 4)
                                .fill(theme.accent)
                                .frame(maxWidth: .infinity)
                                .frame(height: h)
                        }
                    }
                    .frame(height: 76, alignment: .bottom)
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 16)
            }

            if let topSongs = secondaryPayload["topSongs"] as? [[String: Any]], !topSongs.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Top songs")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    ForEach(Array(topSongs.prefix(5).enumerated()), id: \.offset) { _, s in
                        HStack {
                            Text((s["title"] as? String) ?? "")
                                .font(.system(size: 14, weight: .medium))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Spacer()
                            Text("\((s["plays"] as? Int) ?? 0)")
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundStyle(theme.accent)
                        }
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 16)
            }

        case "Queue":
            let list = (payload["requests"] as? [[String: Any]]) ?? []
            if list.isEmpty {
                EmptyStateView(icon: "tray", title: "Queue is empty", message: "No song requests right now.")
            }
            ForEach(Array(list.enumerated()), id: \.offset) { _, item in
                let id = (item["id"] as? String) ?? ""
                let st = (item["status"] as? String) ?? ""
                let yid = item["youtubeId"] as? String
                let sid = item["songId"] as? String
                let thumbSong = Song(
                    id: sid ?? (yid.map { "yt:\($0)" } ?? id),
                    title: (item["title"] as? String) ?? "Request",
                    artist: (item["channel"] as? String) ?? "",
                    hasThumb: true,
                    youtubeId: yid
                )
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        CoverArtView(song: thumbSong, size: 50, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(thumbSong.title)
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Text("\(thumbSong.artist) · \(st.replacingOccurrences(of: "_", with: " ").capitalized)")
                                .font(.system(size: 12))
                                .foregroundStyle(st == "done" ? .green : theme.onSurfaceMuted)
                                .lineLimit(1)
                        }
                        Spacer()
                    }

                    // Status-gated actions matching Android Admin.kt
                    HStack(spacing: 8) {
                        if st == "pending_approval" {
                            adminActionBtn("Approve", accent: true) { await runAdmin("POST", "/requests/\(id)/approve") }
                            adminActionBtn("Reject") { await runAdmin("POST", "/requests/\(id)/reject", body: ["reason": "Rejected by admin"]) }
                        }
                        if st == "failed" || st == "rejected" {
                            adminActionBtn("Retry") { await runAdmin("POST", "/requests/\(id)/retry") }
                        }
                        if st == "failed" || st == "rejected" || st == "done" {
                            adminActionBtn("Remove", destructive: true) { await runAdmin("DELETE", "/requests/\(id)") }
                        }
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 16)
            }

        case "Repair list":
            let repairs = (payload["items"] as? [[String: Any]]) ?? []
            if repairs.isEmpty {
                EmptyStateView(icon: "wrench.and.screwdriver", title: "No repair reports", message: "Broken song reports from listeners will appear here.")
            } else {
                ForEach(Array(repairs.enumerated()), id: \.offset) { _, r in
                    let id = (r["id"] as? String) ?? ""
                    let title = (r["title"] as? String) ?? (r["songId"] as? String) ?? "Song"
                    let artist = (r["artist"] as? String) ?? ""
                    let by = (r["reportedBy"] as? String) ?? "Listener"
                    let status = (r["status"] as? String) ?? "checking"
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(title).font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface).lineLimit(1)
                                Text("\(artist.isEmpty ? "" : "\(artist) · ")by \(by)").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted).lineLimit(1)
                            }
                            Spacer()
                            Text(status)
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(status == "failed" ? Color.red : theme.accent)
                                .padding(.horizontal, 10).padding(.vertical, 4)
                                .background((status == "failed" ? Color.red : theme.accent).opacity(0.16), in: Capsule())
                        }
                        HStack {
                            Spacer()
                            Button("Re-download") {
                                Task {
                                    _ = try? await APIClient.shared.adminCall(method: "POST", path: "/repairs/\(id)/redownload")
                                    vm.toast("Queued for re-download")
                                    await loadTab()
                                }
                            }
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(theme.onAccent)
                            .padding(.horizontal, 14).padding(.vertical, 6)
                            .background(theme.accent, in: Capsule())
                        }
                    }
                    .padding(14)
                    .plainCard(cornerRadius: 16)
                }
            }

        case "Songs":
            HStack(spacing: 8) {
                TextField("Search songs…", text: $songSearch)
                    .foregroundStyle(theme.onSurface)
                    .padding(10)
                    .plainCard(cornerRadius: 12)
                Button("Go") { Task { await loadTab() } }
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(theme.accent, in: Capsule())
            }
            let list = (payload["songs"] as? [[String: Any]]) ?? []
            ForEach(Array(list.enumerated()), id: \.offset) { _, item in
                let id = (item["id"] as? String) ?? ""
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text((item["title"] as? String) ?? "").font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface).lineLimit(1)
                        Text((item["artist"] as? String) ?? "").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted).lineLimit(1)
                    }
                    Spacer()
                    Button("Delete") { Task { await runAdmin("DELETE", "/songs/\(id)") } }
                        .font(.system(size: 12, weight: .bold)).foregroundStyle(.red)
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 14)
            }

        case "Users":
            let list = (payload["users"] as? [[String: Any]]) ?? []
            ForEach(Array(list.enumerated()), id: \.offset) { _, u in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text((u["name"] as? String) ?? "User").font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface)
                        Text("\((u["email"] as? String) ?? "") · \((u["role"] as? String) ?? "member")")
                            .font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                    }
                    Spacer()
                    if (u["isPro"] as? Bool) == true { ProBadge() }
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 14)
            }

        case "Invites":
            Button("New member invite") {
                Task {
                    let res = try? await APIClient.shared.adminCall(method: "POST", path: "/invites", body: ["role": "member", "expiresInDays": 7])
                    if let code = res?["code"] as? String {
                        UIPasteboard.general.string = "\(APIClient.shared.baseURL)/s/invite/\(code)"
                        vm.toast("Invite link copied!")
                    }
                    await loadTab()
                }
            }
            .font(.system(size: 14, weight: .bold))
            .foregroundStyle(theme.onAccent)
            .padding(.horizontal, 18).padding(.vertical, 10)
            .background(theme.accent, in: Capsule())

            let accessReqs = (secondaryPayload["requests"] as? [[String: Any]]) ?? []
            ForEach(Array(accessReqs.enumerated()), id: \.offset) { _, a in
                let id = (a["id"] as? String) ?? ""
                HStack {
                    VStack(alignment: .leading) {
                        Text((a["email"] as? String) ?? "Access request").font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                    }
                    Spacer()
                    adminActionBtn("Send invite", accent: true) { await runAdmin("POST", "/access-requests/\(id)/invite") }
                    adminActionBtn("Dismiss") { await runAdmin("DELETE", "/access-requests/\(id)") }
                }
                .padding(12).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 14)
            }

            let list = (payload["invites"] as? [[String: Any]]) ?? []
            ForEach(Array(list.enumerated()), id: \.offset) { _, inv in
                let code = (inv["code"] as? String) ?? ""
                HStack {
                    Text(code).font(.system(size: 14, weight: .bold, design: .monospaced)).foregroundStyle(theme.onSurface)
                    Spacer()
                    Button("Copy") {
                        UIPasteboard.general.string = "\(APIClient.shared.baseURL)/s/invite/\(code)"
                        vm.toast("Copied")
                    }.foregroundStyle(theme.accent)
                    Button("Revoke") { Task { await runAdmin("DELETE", "/invites/\(code)") } }
                        .foregroundStyle(.red)
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .plainCard(cornerRadius: 14)
            }

        case "Artists":
            let list = (payload["requests"] as? [[String: Any]]) ?? []
            if list.isEmpty { Text("No pending artist requests.").foregroundStyle(theme.onSurfaceMuted) }
            ForEach(Array(list.enumerated()), id: \.offset) { _, r in
                let id = (r["id"] as? String) ?? ""
                HStack {
                    Text((r["name"] as? String) ?? "Artist").font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                    Spacer()
                    adminActionBtn("Approve", accent: true) { await runAdmin("POST", "/artists/requests/\(id)/approve") }
                    adminActionBtn("Reject") { await runAdmin("POST", "/artists/requests/\(id)/reject") }
                }
                .padding(12).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 14)
            }

        case "Categories":
            Button("Re-check genres") {
                Task { await runAdmin("POST", "/categories/recheck") }
            }
            .font(.system(size: 14, weight: .bold))
            .foregroundStyle(theme.onAccent)
            .padding(.horizontal, 18).padding(.vertical, 10)
            .background(theme.accent, in: Capsule())

            let list = (payload["categories"] as? [[String: Any]]) ?? []
            ForEach(Array(list.enumerated()), id: \.offset) { _, c in
                HStack {
                    Text((c["label"] as? String) ?? "").foregroundStyle(theme.onSurface)
                    Spacer()
                    Text("\((c["count"] as? Int) ?? 0) songs").font(.system(size: 12, design: .monospaced)).foregroundStyle(theme.onSurfaceMuted)
                }
                .padding(12).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 14)
            }

        case "Karaoke":
            let list = (payload["items"] as? [[String: Any]]) ?? []
            if list.isEmpty { Text("No karaoke requests.").foregroundStyle(theme.onSurfaceMuted) }
            ForEach(Array(list.enumerated()), id: \.offset) { _, k in
                let sid = (k["songId"] as? String) ?? ""
                let st = (k["status"] as? String) ?? ""
                VStack(alignment: .leading, spacing: 8) {
                    Text((k["title"] as? String) ?? sid).font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface)
                    Text("Status: \(st)").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                    HStack(spacing: 8) {
                        if ["pending", "failed", "rejected"].contains(st) {
                            adminActionBtn("Approve", accent: true) { await runAdmin("POST", "/karaoke/\(sid)/approve") }
                        }
                        if ["pending", "approved"].contains(st) {
                            adminActionBtn("Reject") { await runAdmin("POST", "/karaoke/\(sid)/reject") }
                        }
                        adminActionBtn("Delete", destructive: true) { await runAdmin("DELETE", "/karaoke/\(sid)") }
                    }
                }
                .padding(14).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 16)
            }

        case "Activity":
            let entries = (payload["entries"] as? [[String: Any]]) ?? []
            if entries.isEmpty { Text("No recent activity.").foregroundStyle(theme.onSurfaceMuted) }
            ForEach(Array(entries.enumerated()), id: \.offset) { _, e in
                VStack(alignment: .leading, spacing: 3) {
                    Text((e["action"] as? String) ?? "Action").font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                    Text("\((e["actor"] as? String) ?? "") · \((e["target"] as? String) ?? "")")
                        .font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                }
                .padding(12).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 14)
            }

        default:
            let keys = payload.keys.sorted()
            if keys.isEmpty {
                Text("No items in \(selectedTab).").foregroundStyle(theme.onSurfaceMuted)
            } else {
                ForEach(keys, id: \.self) { k in
                    HStack {
                        Text(k).font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                        Spacer()
                        Text("\(String(describing: payload[k] ?? ""))")
                            .font(.system(size: 12, design: .monospaced))
                            .foregroundStyle(theme.onSurfaceMuted)
                            .lineLimit(1)
                    }
                    .padding(12).frame(maxWidth: .infinity, alignment: .leading).plainCard(cornerRadius: 14)
                }
            }
        }
    }

    private func metricBox(_ label: String, _ value: String) -> some View {
        VStack(spacing: 4) {
            Text(value).font(.system(size: 22, weight: .bold, design: .monospaced)).foregroundStyle(theme.accent)
            Text(label).font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 16)
        .plainCard(cornerRadius: 16)
    }

    private func adminActionBtn(_ title: String, accent: Bool = false, destructive: Bool = false, action: @escaping () async -> Void) -> some View {
        Button(title) { Task { await action() } }
            .font(.system(size: 12, weight: .bold))
            .foregroundStyle(accent ? theme.onAccent : (destructive ? .red : theme.onSurface))
            .padding(.horizontal, 12).padding(.vertical, 7)
            .background(accent ? theme.accent : theme.surfaceContainerHigh, in: Capsule())
    }

    private func runAdmin(_ method: String, _ path: String, body: [String: Any]? = nil) async {
        _ = try? await APIClient.shared.adminCall(method: method, path: path, body: body)
        await loadTab()
    }

    private func loadTab() async {
        guard vm.user.isAdmin else { return }
        loading = true
        error = nil
        secondaryPayload = [:]
        do {
            switch selectedTab {
            case "Overview":
                async let s = APIClient.shared.adminCall(method: "GET", path: "/stats")
                async let a = APIClient.shared.adminCall(method: "GET", path: "/analytics?days=14")
                payload = try await s
                secondaryPayload = (try? await a) ?? [:]
            case "Queue":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/requests")
            case "Repair list":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/repairs")
            case "Songs":
                let q = songSearch.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/songs?limit=100&q=\(q)")
            case "Users":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/users")
            case "Invites":
                async let inv = APIClient.shared.adminCall(method: "GET", path: "/invites")
                async let acc = APIClient.shared.adminCall(method: "GET", path: "/access-requests")
                payload = try await inv
                secondaryPayload = (try? await acc) ?? [:]
            case "Artists":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/artists/requests")
            case "Categories":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/categories")
            case "Lyrics":
                async let subs = APIClient.shared.lyricsAdmin(path: "/submissions/pending")
                async let jobs = APIClient.shared.lyricsAdmin(path: "/enhanced-jobs")
                payload = try await subs
                secondaryPayload = (try? await jobs) ?? [:]
            case "Karaoke":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/karaoke")
            case "Settings":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/settings")
            case "Activity":
                payload = try await APIClient.shared.adminCall(method: "GET", path: "/audit?limit=100")
            default:
                payload = [:]
            }
        } catch {
            self.error = error.localizedDescription
        }
        loading = false
    }
}

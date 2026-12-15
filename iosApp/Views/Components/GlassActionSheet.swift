import SwiftUI

// MARK: - Shared Custom Glass Action Sheet (Replaces all system Menu dropdowns)

struct GlassActionItem: Identifiable {
    let id = UUID()
    let title: String
    let icon: String
    var destructive: Bool = false
    var requiresConfirmation: Bool = false
    let action: () -> Void
}

struct GlassActionSection: Identifiable {
    let id = UUID()
    let items: [GlassActionItem]
}

struct GlassActionSheetConfig: Identifiable {
    let id = UUID()
    let title: String
    var subtitle: String? = nil
    var artworkSong: Song? = nil
    var artworkIcon: String? = nil
    let sections: [GlassActionSection]
}

struct GlassActionSheetOverlay: View {
    @EnvironmentObject var theme: ThemeManager
    let config: GlassActionSheetConfig
    let onDismiss: () -> Void

    @State private var dragOffset: CGFloat = 0
    @State private var confirmingItem: GlassActionItem? = nil

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.black.opacity(0.48)
                .ignoresSafeArea()
                .onTapGesture {
                    Haptics.light()
                    onDismiss()
                }

            VStack(spacing: 14) {
                // Drag Handle
                Capsule()
                    .fill(Color.white.opacity(0.28))
                    .frame(width: 40, height: 4)
                    .padding(.top, 10)

                // Header (Artwork + Title + Subtitle)
                HStack(spacing: 12) {
                    if let song = config.artworkSong {
                        CoverArtView(song: song, size: 48, cornerRadius: 12)
                    } else if let icon = config.artworkIcon {
                        Image(systemName: icon)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(theme.accent)
                            .frame(width: 48, height: 48)
                            .background(theme.accent.opacity(0.16), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    VStack(alignment: .leading, spacing: 2) {
                        Text(config.title)
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .lineLimit(1)
                        if let sub = config.subtitle, !sub.isEmpty {
                            Text(sub)
                                .font(.system(size: 13))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .lineLimit(1)
                        }
                    }
                    Spacer()
                }
                .padding(.horizontal, 18)

                if let pending = confirmingItem {
                    // In-sheet Destructive Confirmation
                    VStack(spacing: 14) {
                        Text("Confirm \"\(pending.title)\"?")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Text("This action cannot be undone.")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.onSurfaceMuted)

                        HStack(spacing: 10) {
                            Button("Cancel") {
                                Haptics.light()
                                withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                                    confirmingItem = nil
                                }
                            }
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .plainCard(cornerRadius: 16)

                            Button(pending.title) {
                                Haptics.medium()
                                let act = pending.action
                                onDismiss()
                                act()
                            }
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(Color.red, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                    }
                    .padding(16)
                    .transition(.opacity.combined(with: .scale(scale: 0.96)))
                } else {
                    // Grouped Sections
                    ScrollView(showsIndicators: false) {
                        VStack(spacing: 12) {
                            ForEach(config.sections) { section in
                                VStack(spacing: 2) {
                                    ForEach(section.items) { item in
                                        Button {
                                            if item.destructive && item.requiresConfirmation {
                                                Haptics.medium()
                                                withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                                                    confirmingItem = item
                                                }
                                            } else {
                                                Haptics.light()
                                                let act = item.action
                                                onDismiss()
                                                act()
                                            }
                                        } label: {
                                            HStack(spacing: 14) {
                                                Image(systemName: item.icon)
                                                    .font(.system(size: 16, weight: .semibold))
                                                    .foregroundStyle(item.destructive ? .red : theme.accent)
                                                    .frame(width: 34, height: 34)
                                                    .background(
                                                        (item.destructive ? Color.red : theme.accent).opacity(0.16),
                                                        in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                                                    )

                                                Text(item.title)
                                                    .font(.system(size: 15, weight: .semibold))
                                                    .foregroundStyle(item.destructive ? .red : theme.onSurface)

                                                Spacer()
                                            }
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 10)
                                            .contentShape(Rectangle())
                                        }
                                        .buttonStyle(ScalePressStyle())
                                    }
                                }
                                .padding(.vertical, 4)
                                .plainCard(cornerRadius: 18)
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                    .frame(maxHeight: 420)
                }
            }
            .padding(.bottom, 22)
            .soundlyGlass(in: RoundedRectangle(cornerRadius: 28, style: .continuous), interactive: false)
            .padding(.horizontal, 12)
            .padding(.bottom, 8)
            .offset(y: max(0, dragOffset))
            .gesture(
                DragGesture(minimumDistance: 16)
                    .onChanged { value in
                        if value.translation.height > 0 {
                            dragOffset = value.translation.height
                        }
                    }
                    .onEnded { value in
                        if value.translation.height > 90 {
                            Haptics.light()
                            onDismiss()
                        } else {
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) {
                                dragOffset = 0
                            }
                        }
                    }
            )
            .transition(.move(edge: .bottom).combined(with: .opacity))
        }
        .onAppear { Haptics.light() }
    }
}

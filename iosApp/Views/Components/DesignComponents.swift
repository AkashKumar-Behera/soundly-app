import SwiftUI
import UIKit

// MARK: - Haptics

enum Haptics {
    static func light() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }
    static func medium() {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
    }
    static func selection() {
        UISelectionFeedbackGenerator().selectionChanged()
    }
}

// MARK: - Liquid Glass Surface (iOS 16+ safe, no iOS 26 APIs)

struct LiquidGlassModifier: ViewModifier {
    @ObservedObject var theme = ThemeManager.shared
    var cornerRadius: CGFloat = 20
    var opacity: Double = 0.72

    func body(content: Content) -> some View {
        content
            .background(
                ZStack {
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .fill(.ultraThinMaterial)
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .fill(theme.surfaceContainer.opacity(opacity))
                }
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(Color.white.opacity(0.09), lineWidth: 1)
            )
    }
}

extension View {
    func liquidGlass(cornerRadius: CGFloat = 20, opacity: Double = 0.72) -> some View {
        modifier(LiquidGlassModifier(cornerRadius: cornerRadius, opacity: opacity))
    }
}

// MARK: - Press Scale Button Style

struct ScalePressStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.97 : 1.0)
            .animation(.spring(response: 0.22, dampingFraction: 0.75), value: configuration.isPressed)
    }
}

// MARK: - Authenticated Remote Image Loader

final class ImageCache {
    static let shared = NSCache<NSString, UIImage>()
}

struct AuthenticatedImage: View {
    let url: URL?
    @State private var image: UIImage? = nil

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
            } else {
                Color.clear
            }
        }
        .task(id: url) {
            await load()
        }
    }

    private func load() async {
        guard let url else { return }
        let key = url.absoluteString as NSString
        if let cached = ImageCache.shared.object(forKey: key) {
            image = cached
            return
        }
        var req = URLRequest(url: url)
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty,
           url.host == URL(string: APIClient.shared.baseURL)?.host {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let uiImg = UIImage(data: data) else { return }
        ImageCache.shared.setObject(uiImg, forKey: key)
        image = uiImg
    }
}

// MARK: - Cover Art & Mosaic

struct CoverArtView: View {
    let song: Song?
    var size: CGFloat = 56
    var cornerRadius: CGFloat = 12

    private var hue: Double { Double(song?.hue ?? 14) / 360.0 }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [
                    Color(hue: hue, saturation: 0.55, brightness: 0.42),
                    Color(hue: (hue + 0.08).truncatingRemainder(dividingBy: 1.0), saturation: 0.65, brightness: 0.22)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            Image(systemName: "music.note")
                .font(.system(size: max(14, size * 0.34), weight: .semibold))
                .foregroundStyle(.white.opacity(0.45))

            if let song, let url = APIClient.shared.thumbURL(for: song) {
                AuthenticatedImage(url: url)
                    .frame(width: size, height: size)
                    .clipped()
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                .stroke(Color.white.opacity(0.08), lineWidth: 0.75)
        )
    }
}

struct PlaylistMosaicCover: View {
    let covers: [String]
    let hue: Int
    var size: CGFloat = 140
    var cornerRadius: CGFloat = 18

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [
                    Color(hue: Double(hue) / 360.0, saturation: 0.55, brightness: 0.38),
                    Color(hue: Double((hue + 40) % 360) / 360.0, saturation: 0.65, brightness: 0.20)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            if covers.count >= 4 {
                VStack(spacing: 1) {
                    HStack(spacing: 1) {
                        AuthenticatedImage(url: APIClient.shared.thumbURL(songId: covers[0]))
                            .frame(width: size / 2, height: size / 2).clipped()
                        AuthenticatedImage(url: APIClient.shared.thumbURL(songId: covers[1]))
                            .frame(width: size / 2, height: size / 2).clipped()
                    }
                    HStack(spacing: 1) {
                        AuthenticatedImage(url: APIClient.shared.thumbURL(songId: covers[2]))
                            .frame(width: size / 2, height: size / 2).clipped()
                        AuthenticatedImage(url: APIClient.shared.thumbURL(songId: covers[3]))
                            .frame(width: size / 2, height: size / 2).clipped()
                    }
                }
            } else if let first = covers.first {
                AuthenticatedImage(url: APIClient.shared.thumbURL(songId: first))
                    .frame(width: size, height: size).clipped()
            } else {
                Image(systemName: "music.note.list")
                    .font(.system(size: size * 0.3, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.55))
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                .stroke(Color.white.opacity(0.08), lineWidth: 0.75)
        )
    }
}

// MARK: - Avatar & Pro Badge

struct AvatarView: View {
    let name: String
    let urlString: String?
    var size: CGFloat = 44

    var body: some View {
        ZStack {
            Circle()
                .fill(ThemeManager.shared.accent.opacity(0.25))
            Text(String(name.prefix(1)).uppercased())
                .font(.system(size: size * 0.42, weight: .bold))
                .foregroundStyle(ThemeManager.shared.onSurface)
            if let urlString, let url = URL(string: urlString) {
                AuthenticatedImage(url: url)
                    .frame(width: size, height: size)
                    .clipShape(Circle())
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(Color.white.opacity(0.12), lineWidth: 1))
    }
}

struct ProBadge: View {
    @ObservedObject var theme = ThemeManager.shared
    var body: some View {
        Text("PRO")
            .font(.system(size: 10, weight: .heavy, design: .monospaced))
            .foregroundStyle(theme.onAccent)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(theme.accent, in: Capsule())
    }
}

// MARK: - Song Row

struct SongRowView: View {
    @ObservedObject var theme = ThemeManager.shared
    @ObservedObject var player = AudioPlayerService.shared
    let song: Song
    var subtitle: String? = nil
    var trackNumber: String? = nil
    var onTap: () -> Void
    var onMore: () -> Void

    private var isActive: Bool { player.currentSong?.id == song.id }

    var body: some View {
        HStack(spacing: 12) {
            if let num = trackNumber {
                Text(num)
                    .font(.system(size: 13, weight: .medium, design: .monospaced))
                    .foregroundStyle(isActive ? theme.accent : theme.onSurfaceMuted)
                    .frame(width: 24, alignment: .trailing)
            } else {
                CoverArtView(song: song, size: 48, cornerRadius: 10)
            }

            VStack(alignment: .leading, spacing: 3) {
                Text(song.title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(isActive ? theme.accent : theme.onSurface)
                    .lineLimit(1)
                Text(subtitle ?? song.artist)
                    .font(.system(size: 13))
                    .foregroundStyle(theme.onSurfaceMuted)
                    .lineLimit(1)
            }

            Spacer(minLength: 8)

            if isActive && player.isPlaying {
                Image(systemName: "waveform")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.accent)
            }

            Button(action: onMore) {
                Image(systemName: "ellipsis")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(theme.onSurfaceMuted)
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)
        }
        .contentShape(Rectangle())
        .onTapGesture {
            Haptics.light()
            onTap()
        }
        .padding(.vertical, 4)
    }
}

// MARK: - Page Header, Empty State, Loading

struct PageHeaderView: View {
    @ObservedObject var theme = ThemeManager.shared
    let title: String
    var subtitle: String? = nil
    let onBack: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onBack) {
                Image(systemName: "chevron.left")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .frame(width: 40, height: 40)
                    .liquidGlass(cornerRadius: 20)
            }
            .buttonStyle(ScalePressStyle())

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 22, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                    .lineLimit(1)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 12))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .lineLimit(1)
                }
            }
            Spacer()
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .padding(.bottom, 12)
    }
}

struct EmptyStateView: View {
    @ObservedObject var theme = ThemeManager.shared
    let icon: String
    let title: String
    let message: String
    var buttonTitle: String? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 14) {
            Image(systemName: icon)
                .font(.system(size: 36, weight: .medium))
                .foregroundStyle(theme.accent.opacity(0.85))
            Text(title)
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(theme.onSurface)
            Text(message)
                .font(.system(size: 14))
                .foregroundStyle(theme.onSurfaceMuted)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)
            if let buttonTitle, let action {
                Button(action: action) {
                    Text(buttonTitle)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 22)
                        .padding(.vertical, 11)
                        .background(theme.accent, in: Capsule())
                }
                .buttonStyle(ScalePressStyle())
                .padding(.top, 4)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 44)
    }
}

// MARK: - Ambient Glow Backdrop

struct AmbientGlowBackdrop: View {
    @ObservedObject var theme = ThemeManager.shared
    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            RadialGradient(
                colors: [theme.ambientGlow.opacity(0.22), Color.clear],
                center: .top,
                startRadius: 20,
                endRadius: 340
            )
            .ignoresSafeArea()
            .animation(.easeInOut(duration: 0.7), value: theme.activeSongHue)
            .animation(.easeInOut(duration: 0.5), value: theme.preset)
        }
    }
}

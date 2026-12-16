import SwiftUI
import UIKit
import ImageIO
import CryptoKit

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

// MARK: - Surface Modifiers (Glass for Chrome, Plain Fill for Rows/Grids)

extension View {
    /// Liquid Glass surface for chrome (bars, buttons, chips, floating controls).
    func liquidGlass(cornerRadius: CGFloat = 20, opacity: Double = 0.72) -> some View {
        self.soundlyGlass(in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous), interactive: false)
    }

    /// Lightweight plain fill for scrolling list rows & grid cells (no blur/material/shadow overhead).
    func plainCard(cornerRadius: CGFloat = 16) -> some View {
        self
            .background(ThemeManager.shared.surfaceContainer, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(Color.white.opacity(0.06), lineWidth: 0.75)
                    .allowsHitTesting(false)
            )
    }
}

// MARK: - Press Scale Button Style

struct ScalePressStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.96 : 1.0)
            .opacity(configuration.isPressed ? 0.82 : 1.0)
            .animation(.spring(response: 0.22, dampingFraction: 0.75), value: configuration.isPressed)
    }
}

// MARK: - Shared In-Memory + Disk Image Cache with ImageIO Downsampling

final class ImageDiskCache {
    static let shared = ImageDiskCache()

    private let memory = NSCache<NSString, UIImage>()
    private let diskDir: URL

    private init() {
        memory.countLimit = 250
        memory.totalCostLimit = 64 * 1024 * 1024
        let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first!
        diskDir = caches.appendingPathComponent("soundly_images", isDirectory: true)
        try? FileManager.default.createDirectory(at: diskDir, withIntermediateDirectories: true)
    }

    func clearAll() {
        memory.removeAllObjects()
        try? FileManager.default.removeItem(at: diskDir)
        try? FileManager.default.createDirectory(at: diskDir, withIntermediateDirectories: true)
    }

    private func diskKey(for url: URL) -> String {
        let digest = SHA256.hash(data: Data(url.absoluteString.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    func cachedImage(url: URL, targetSize: CGSize) -> UIImage? {
        let maxPixel = Int(max(targetSize.width, targetSize.height) * UIScreen.main.scale)
        let memKey = "\(url.absoluteString)#\(maxPixel)" as NSString
        return memory.object(forKey: memKey)
    }

    func loadImage(url: URL, targetSize: CGSize) async -> UIImage? {
        let scale = await MainActor.run { UIScreen.main.scale }
        let maxPixel = max(64, Int(max(targetSize.width, targetSize.height) * scale))
        let memKey = "\(url.absoluteString)#\(maxPixel)" as NSString
        if let hit = memory.object(forKey: memKey) {
            return hit
        }

        let fileURL = diskDir.appendingPathComponent(diskKey(for: url))
        let diskDecoded: UIImage? = await Task.detached(priority: .userInitiated) { [weak self] in
            guard let self, let data = try? Data(contentsOf: fileURL) else { return nil }
            return self.downsample(data: data, maxPixelSize: maxPixel)
        }.value
        if let diskDecoded {
            memory.setObject(diskDecoded, forKey: memKey)
            return diskDecoded
        }

        var req = URLRequest(url: url)
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty,
           url.host == URL(string: APIClient.shared.baseURL)?.host {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }

        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode) else {
            return nil
        }

        let decoded: UIImage? = await Task.detached(priority: .userInitiated) { [weak self] in
            try? data.write(to: fileURL, options: .atomic)
            return self?.downsample(data: data, maxPixelSize: maxPixel)
        }.value
        if let decoded {
            memory.setObject(decoded, forKey: memKey)
        }
        return decoded
    }

    private func downsample(data: Data, maxPixelSize: Int) -> UIImage? {
        let sourceOpts = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, sourceOpts) else { return nil }
        let thumbOpts = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixelSize
        ] as CFDictionary
        guard let cg = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbOpts) else { return nil }
        return UIImage(cgImage: cg)
    }
}

struct CachedImage: View {
    let url: URL?
    let size: CGSize
    @State private var image: UIImage?

    init(url: URL?, size: CGSize) {
        self.url = url
        self.size = size
        if let url, let cached = ImageDiskCache.shared.cachedImage(url: url, targetSize: size) {
            _image = State(initialValue: cached)
        } else {
            _image = State(initialValue: nil)
        }
    }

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
            guard let url else { image = nil; return }
            if let cached = ImageDiskCache.shared.cachedImage(url: url, targetSize: size) {
                image = cached
                return
            }
            image = await ImageDiskCache.shared.loadImage(url: url, targetSize: size)
        }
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
                CachedImage(url: url, size: CGSize(width: size, height: size))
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
                let half = size / 2
                let halfSize = CGSize(width: half, height: half)
                VStack(spacing: 1) {
                    HStack(spacing: 1) {
                        CachedImage(url: APIClient.shared.thumbURL(songId: covers[0]), size: halfSize)
                            .frame(width: half, height: half).clipped()
                        CachedImage(url: APIClient.shared.thumbURL(songId: covers[1]), size: halfSize)
                            .frame(width: half, height: half).clipped()
                    }
                    HStack(spacing: 1) {
                        CachedImage(url: APIClient.shared.thumbURL(songId: covers[2]), size: halfSize)
                            .frame(width: half, height: half).clipped()
                        CachedImage(url: APIClient.shared.thumbURL(songId: covers[3]), size: halfSize)
                            .frame(width: half, height: half).clipped()
                    }
                }
            } else if let first = covers.first {
                CachedImage(url: APIClient.shared.thumbURL(songId: first), size: CGSize(width: size, height: size))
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
                CachedImage(url: url, size: CGSize(width: size, height: size))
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

// MARK: - Song Row (Plain, Lightweight, No Blur/Material)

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
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(ScalePressStyle())
        }
        .contentShape(Rectangle())
        .onTapGesture {
            Haptics.light()
            onTap()
        }
        .simultaneousGesture(
            LongPressGesture(minimumDuration: 0.45).onEnded { _ in
                Haptics.light()
                onMore()
            }
        )
        .padding(.vertical, 4)
    }
}

// MARK: - Page Header, Empty State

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
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
                    .soundlyGlass(in: Circle(), interactive: false)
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

// MARK: - Ambient Glow Backdrop (Rasterized with drawingGroup, animates only on song change)

struct AmbientGlowBackdrop: View {
    @ObservedObject var theme = ThemeManager.shared
    var body: some View {
        ZStack {
            if theme.preset == .dynamic {
                LinearGradient(
                    colors: [theme.dynamicTopGlow, theme.dynamicMidTone, theme.dynamicDeepTone],
                    startPoint: .top,
                    endPoint: .bottom
                )
                RadialGradient(
                    colors: [theme.ambientGlow.opacity(0.32), Color.clear],
                    center: .top,
                    startRadius: 10,
                    endRadius: 360
                )
            } else {
                theme.background
                RadialGradient(
                    colors: [theme.ambientGlow.opacity(0.24), Color.clear],
                    center: .top,
                    startRadius: 20,
                    endRadius: 340
                )
            }
        }
        .animation(.easeInOut(duration: 0.65), value: theme.activeSongHue)
        .animation(.easeInOut(duration: 0.45), value: theme.preset)
        .drawingGroup()
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

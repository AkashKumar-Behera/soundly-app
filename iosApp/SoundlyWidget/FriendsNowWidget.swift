import WidgetKit
import SwiftUI

struct WidgetFriendEntry: Codable, Identifiable {
    var id: String { userId }
    let userId: String
    let name: String
    let songId: String
    let songTitle: String
    let songArtist: String
    let playing: Bool
}

struct FriendsTimelineEntry: TimelineEntry {
    let date: Date
    let friends: [WidgetFriendEntry]
}

struct FriendsNowProvider: TimelineProvider {
    private let suiteName = "group.com.zemx.soundly"
    private let key = "soundly_friends_now_widget"

    func placeholder(in context: Context) -> FriendsTimelineEntry {
        FriendsTimelineEntry(date: Date(), friends: [
            WidgetFriendEntry(userId: "1", name: "Maya", songId: "1", songTitle: "Afterglow", songArtist: "Kiasmos", playing: true),
            WidgetFriendEntry(userId: "2", name: "Arjun", songId: "2", songTitle: "Midnight", songArtist: "Bonobo", playing: true)
        ])
    }

    func getSnapshot(in context: Context, completion: @escaping (FriendsTimelineEntry) -> Void) {
        completion(FriendsTimelineEntry(date: Date(), friends: loadEntries()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<FriendsTimelineEntry>) -> Void) {
        let entry = FriendsTimelineEntry(date: Date(), friends: loadEntries())
        let next = Calendar.current.date(byAdding: .minute, value: 15, to: Date()) ?? Date().addingTimeInterval(900)
        completion(Timeline(entries: [entry], policy: .after(next)))
    }

    private func loadEntries() -> [WidgetFriendEntry] {
        guard let defaults = UserDefaults(suiteName: suiteName),
              let data = defaults.data(forKey: key),
              let decoded = try? JSONDecoder().decode([WidgetFriendEntry].self, from: data) else {
            return []
        }
        return Array(decoded.prefix(4))
    }
}

struct FriendsNowWidgetView: View {
    let entry: FriendsTimelineEntry

    private var accentColor: Color {
        let hex = UserDefaults(suiteName: "group.com.zemx.soundly")?.string(forKey: "soundly_widget_accent_hex") ?? "#1DB954"
        let clean = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var val: UInt64 = 0
        Scanner(string: clean).scanHexInt64(&val)
        guard clean.count == 6 else { return Color(red: 0.11, green: 0.73, blue: 0.33) }
        return Color(
            red: Double((val >> 16) & 0xFF) / 255.0,
            green: Double((val >> 8) & 0xFF) / 255.0,
            blue: Double(val & 0xFF) / 255.0
        )
    }

    var body: some View {
        let content = VStack(alignment: .leading, spacing: 6) {
            Text("Friends listening")
                .font(.system(size: 13, weight: .bold))
                .foregroundStyle(accentColor)
            if entry.friends.isEmpty {
                Spacer()
                Text("No friends playing right now")
                    .font(.system(size: 12))
                    .foregroundStyle(.secondary)
                Spacer()
            } else {
                ForEach(entry.friends.prefix(4)) { f in
                    Link(destination: URL(string: "soundly://song/\(f.songId)")!) {
                        HStack(spacing: 8) {
                            VStack(alignment: .leading, spacing: 1) {
                                Text(f.name)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                Text("\(f.songTitle) · \(f.songArtist)")
                                    .font(.system(size: 11))
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Image(systemName: f.playing ? "play.fill" : "pause.fill")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(accentColor)
                        }
                    }
                }
            }
        }
        .padding(14)

        if #available(iOS 17.0, *) {
            content.containerBackground(for: .widget) {
                Color(red: 0.08, green: 0.08, blue: 0.10)
            }
        } else {
            content
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(red: 0.08, green: 0.08, blue: 0.10))
        }
    }
}

@main
struct SoundlyFriendsWidget: Widget {
    let kind: String = "SoundlyFriendsWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: FriendsNowProvider()) { entry in
            FriendsNowWidgetView(entry: entry)
        }
        .configurationDisplayName("Friends Listening")
        .description("See what up to 4 friends are playing right now.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

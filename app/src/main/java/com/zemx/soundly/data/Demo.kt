package com.zemx.soundly.data

/** Offline fallback so every screen renders without a login or a network. Names come from the Stitch screens. */
object Demo {
    val afterglow = Song("demo-1", "Afterglow in Tokyo", "Kiasmos", "Blurred Lights LP", 252, hue = 275, demo = true)
    val velvet = Song("demo-2", "Velvet Horizon", "Kelela", "Velvet Hours", 228, hue = 355, demo = true, liked = true)
    val nocturne = Song("demo-3", "Nocturne IV", "Nils Frahm", "Analog Warmth", 312, hue = 38, demo = true)
    val midnight = Song("demo-4", "Midnight Drift", "Rival Consoles", "Night Drive", 266, hue = 190, demo = true)
    val looped = Song("demo-5", "Looped", "Kiasmos", "Blurred Lights LP", 244, hue = 300, demo = true)
    val blurred = Song("demo-6", "Blurred", "Kiasmos", "Blurred Lights LP", 231, hue = 250, demo = true)
    val harbour = Song("demo-7", "Harbour Fog", "Kiasmos", "Blurred Lights LP", 238, hue = 210, demo = true)
    val staticDawn = Song("demo-8", "Static Dawn", "Kiasmos", "Blurred Lights LP", 259, hue = 20, demo = true)
    val solstice = Song("demo-9", "Solstice Drift", "Four Tet", "Solstice", 301, hue = 150, demo = true)
    val kexp = Song("demo-10", "Live at KEXP", "Khruangbin", "", 2058, hue = 45, demo = true)

    val songs = listOf(afterglow, velvet, nocturne, midnight, looped, blurred, harbour, staticDawn, solstice)

    val quickPicks = listOf(afterglow, midnight, velvet, Song("demo-11", "Late Studio", "Various", "", 200, hue = 220, demo = true))
    val recent = listOf(afterglow, nocturne, midnight)

    val playlists = listOf(
        Playlist("demo-pl-1", "Night Drive", 4, covers = listOf("demo-4", "demo-1", "demo-6", "demo-8"), hue = 230, demo = true, owner = "Akash"),
        Playlist("demo-pl-2", "Late Studio", 5, covers = listOf("demo-9", "demo-2", "demo-3", "demo-5"), hue = 215, demo = true, owner = "Akash"),
        Playlist("demo-pl-3", "Analog Warmth", 4, covers = listOf("demo-3", "demo-7", "demo-1", "demo-4"), hue = 35, demo = true, owner = "Akash"),
        Playlist("demo-pl-4", "Velvet Hours", 4, covers = listOf("demo-2", "demo-5", "demo-8", "demo-9"), hue = 355, demo = true, owner = "Akash"),
    )
    val homePlaylists = listOf(
        Playlist("demo-pl-2", "Late Studio", 5, covers = listOf("demo-9", "demo-2", "demo-3", "demo-5"), hue = 215, demo = true),
        Playlist("demo-pl-4", "Velvet Hours", 4, covers = listOf("demo-2", "demo-5", "demo-8", "demo-9"), hue = 355, demo = true),
        Playlist("demo-pl-5", "Solstice", 4, covers = listOf("demo-9", "demo-6", "demo-7", "demo-3"), hue = 150, demo = true),
    )
    val madeForYou = listOf(
        "Solstice Mix" to "Four Tet, Caribou",
        "Deep Focus 02" to "Ambient & Piano",
    )
    val genres = listOf("Electronic", "Ambient", "Indie R&B", "Lo-Fi Beats")
    val ytResults = listOf(YtResult("demo-yt-1", "Live at KEXP", "KEXP", 2058, "", null, null))

    val requests = listOf(
        RequestJob("r1", "Live at KEXP", "Khruangbin", "done", null, null, null, "demo-10", null, "24m ago"),
        RequestJob("r2", "Montreux Jazz Live", "Nils Frahm", "downloading", 68, 15, null, null, null, "now"),
        RequestJob("r3", "Tiny Desk Concert", "Fred again..", "queued", null, null, 1, null, null, "now"),
    )

    val lyrics = Lyrics(
        listOf(
            "Static humming through the late train window",
            "Neon rain on quiet glass, fading into morning light",
            "Hold the frequency until the city wakes",
            "Slowly drifting past the harbour lights",
            "Every echo settles in the velvet dark",
        ).mapIndexed { i, s -> LyricLine(i * 12f, s) },
        synced = true, found = true,
    )

    val history = listOf(HistoryItem(afterglow, "14m ago"), HistoryItem(velvet, "1h ago"))

    val downloads = listOf(
        Triple("Night Drive", "Playlist · 18 songs · 640 MB", 230),
        Triple("Chrome & Echo", "Album · Floating Points · 410 MB", 200),
        Triple("Velvet Horizon", "Kelela · 48 MB", 355),
        Triple("Solstice Drift", "Four Tet · 52 MB", 150),
    )

    val friends = listOf(
        Triple("Maya", "In this Jam", true),
        Triple("Rohan", "Listening to Four Tet", false),
        Triple("Elena", "Active 10m ago", false),
    )

    val user = UserInfo("demo", "Akash", "akash@soundly.fm", "member", null, false)
}

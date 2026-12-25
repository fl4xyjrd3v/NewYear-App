package com.flaxbytz.newyear

/** Isi 19 notifikasi perayaan dan perilaku tombolnya. Tanpa kelas Android supaya bisa diuji di JVM. */
object Notices {

    const val COUNT = 19
    const val MAX_REPLIES = 3

    /** UPDATE ditangani receiver, REPLY membawa teks ketikan, OPEN membuka aplikasi lain. */
    enum class Kind { UPDATE, REPLY, OPEN }

    data class Action(val key: String, val title: String, val kind: Kind = Kind.UPDATE)

    data class Notice(
        val platform: String,
        val sender: String,
        val body: String,
        val color: Long,
        val actions: List<Action> = emptyList(),
        val conversation: Boolean = false,
        val groupTitle: String? = null
    )

    data class State(
        val index: Int,
        val name: String,
        val year: Int,
        val postedAt: Long = 0L,
        /** Teks tambahan di bawah pesan hasil menekan tombol. */
        val lines: List<String> = emptyList(),
        val replies: List<String> = emptyList(),
        val hidden: Set<String> = emptySet(),
        val read: Boolean = false
    )

    private val reply = Action("reply", "Balas", Kind.REPLY)
    private val markRead = Action("mark_read", "Tandai dibaca")

    fun notice(index: Int, name: String, year: Int): Notice = when (index) {
        0 -> Notice(
            "NewYear", "NewYear",
            "SELAMAT TAHUN BARU $year 🎆🎆\nSemoga menjadi lebih baik… aamiin", 0xFFE0A82E
        )
        1 -> Notice("Google", "Google", "$name, Selamat Tahun Baru $year 🎊", 0xFF4285F4)
        2 -> Notice(
            "Microsoft", "Microsoft",
            "Kami mengucapkan Selamat Tahun Baru🎆, Apa yang anda mau?", 0xFF0078D4,
            listOf(Action("ms_no_bloatware", "No bloatware"), Action("ms_free_windows", "Free Windows"))
        )
        3 -> Notice(
            "WhatsApp", "FGH", "360 pesan tak terlupakan 🙂", 0xFF25D366,
            listOf(reply, markRead), conversation = true
        )
        4 -> Notice(
            "Telegram", "Pak RT", "jadi bakar-bakar di mana?", 0xFF229ED9,
            listOf(reply, markRead), conversation = true, groupTitle = "Rencana Tahun Baru"
        )
        5 -> Notice(
            "Discord", "WumpusID", "@everyone HNY!!!", 0xFF5865F2,
            listOf(reply.copy(title = "Reply")), conversation = true, groupTitle = "#umum"
        )
        6 -> Notice(
            "TikTok", "TikTok", "LIVE Baru! Tahun baru guys… 🥳", 0xFF161823,
            listOf(Action("tt_interested", "Tertarik", Kind.OPEN), Action("tt_not_interested", "Tidak tertarik"))
        )
        7 -> Notice(
            "Instagram", "Instagram",
            "${year - 2}, ${year - 1} memposting 720 reels\nLihat reels masa lalu!", 0xFFC13584,
            listOf(Action("ig_reels", "Lihat reels", Kind.OPEN))
        )
        8 -> Notice(
            "Facebook", "$year", "meminta pertemanan Anda untuk tahun ini", 0xFF1877F2,
            listOf(Action("fb_accept", "Terima"), Action("fb_reject", "Tolak"))
        )
        9 -> Notice(
            "X", "Elon Mas", "Tahun baru ngapain guys? $year jadi terbaik atau malah bobrok???",
            0xFF000000, listOf(reply), conversation = true
        )
        10 -> Notice(
            "Threads", "MakJukbeg", "Ga nyangka tahun baru aja. Moga Wowo tambah sukses 😊😊…",
            0xFF101010, listOf(reply), conversation = true
        )
        11 -> Notice(
            "YouTube", "YouTube", "Video baru: Kembang api $year (10 jam)", 0xFFFF0000,
            listOf(Action("yt_watch", "Nonton", Kind.OPEN), Action("yt_skip", "Skip iklan"))
        )
        12 -> Notice(
            "Spotify", "Wrapped", "1 lagu diputar 360 kali", 0xFF1DB954,
            listOf(Action("sp_replay", "Putar lagi", Kind.OPEN), Action("sp_deny", "Bukan aku"))
        )
        13 -> Notice(
            "Roblox", "Roblox", "Hadiah login tahun baru menunggu", 0xFF393B3D,
            listOf(Action("rb_claim", "Klaim", Kind.OPEN), Action("rb_later", "Nanti"))
        )
        14 -> Notice(
            "Shopee", "Shopee", "Gratis ongkir ke $year!", 0xFFEE4D2D,
            listOf(Action("sh_checkout", "Checkout", Kind.OPEN), Action("sh_payday", "Tunggu gajian"))
        )
        15 -> Notice(
            "Duolingo", "Duolingo", "Streak $year dimulai. Jangan kabur.", 0xFF58CC02,
            listOf(Action("du_learn", "Belajar"), Action("du_sorry", "Maaf"))
        )
        16 -> Notice(
            "GitHub", "Pull request #$year", "Resolusi tahun lalu sudah usang", 0xFF24292F,
            listOf(Action("gh_merge", "Merge"), Action("gh_close", "Close"))
        )
        17 -> Notice(
            "Android", "Sistem Android",
            "Kompatibilitas aplikasi: beberapa aplikasi mungkin perlu diperbarui.", 0xFF3DDC84,
            listOf(Action("android_close", "Tutup proses"), Action("android_update", "Update proses"))
        )
        else -> Notice(
            "NewYear", "NewYear",
            "Terima kasih sudah merayakan bersama kami. Selamat Tahun Baru! 🎉", 0xFFE0A82E
        )
    }

    fun visibleActions(state: State): List<Action> =
        notice(state.index, state.name, state.year).actions.filterNot { it.key in state.hidden }

    /** Hasil menekan tombol [key]. Null berarti notifikasinya dihapus. */
    fun press(state: State, key: String, text: String = ""): State? {
        val all = notice(state.index, state.name, state.year).actions.map { it.key }.toSet()
        fun hide(vararg lines: String, keys: Set<String> = setOf(key)) =
            state.copy(lines = state.lines + lines, hidden = state.hidden + keys)

        if (key !in all || key in state.hidden) return state
        return when (key) {
            "reply" -> {
                val message = text.trim()
                if (message.isEmpty()) return state
                val replies = state.replies + message
                state.copy(
                    replies = replies,
                    hidden = if (replies.size >= MAX_REPLIES) state.hidden + key else state.hidden
                )
            }
            "mark_read" -> hide().copy(read = true)
            "ms_no_bloatware" -> hide("Microsoft: Menginstal bloatware… 100%")
            "ms_free_windows" -> hide("Microsoft: nah")
            "tt_interested" -> hide(keys = all)
            "tt_not_interested" -> hide("Algoritma tidak peduli", keys = all)
            "fb_accept" -> hide("Anda sekarang berteman dengan ${state.year}", keys = all)
            "yt_watch" -> hide("Memutar iklan 1 dari 2…")
            "yt_skip" -> hide(
                if ("yt_watch" in state.hidden) "Tidak bisa dilewati" else "Belum nonton, skip apanya?"
            )
            "sp_replay" -> hide("Diputar ke-361 kali")
            "sp_deny" -> hide("Datanya bilang kamu")
            "rb_claim" -> hide("Membuka...", keys = all)
            "sh_checkout" -> hide("Saldo tidak cukup")
            "du_learn" -> hide("Streak: 1 hari", keys = all)
            "du_sorry" -> hide("Maaf tidak diterima. 😠")
            "gh_merge" -> hide("Merge conflict: resolusi ${state.year - 1} belum selesai")
            "gh_close" -> hide("Closed as not planned", keys = all)
            "android_close" -> hide("30dtk...", keys = all)
            "android_update" -> hide("10dtk...", keys = all)
            "fb_reject", "rb_later", "sh_payday" -> null
            else -> hide()
        }
    }
}

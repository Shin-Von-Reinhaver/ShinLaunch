package id.shinlaunch.domain

/** Pengelompokan aplikasi per huruf awal untuk daftar app drawer ber-abjad. */
object AppSections {
    fun letterOf(label: String): String {
        val c = label.trim().firstOrNull() ?: return "#"
        val base = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD).firstOrNull() ?: c
        return if (base.isLetter()) base.uppercaseChar().toString() else "#"
    }

    /** Urut abjad A-Z; kelompok "#" (angka/simbol) di paling akhir. Di dalam kelompok diurut tanpa peduli huruf besar/kecil. */
    fun <T> group(items: List<T>, label: (T) -> String): List<Pair<String, List<T>>> =
        items.groupBy { letterOf(label(it)) }
            .map { (k, v) -> k to v.sortedBy { label(it).lowercase() } }
            .sortedWith(compareBy({ it.first == "#" }, { it.first }))
}

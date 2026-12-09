package id.shinlaunch.domain

import kotlinx.serialization.Serializable
import java.util.UUID

/** Halaman khusus untuk dock. Dock selalu satu baris (row = 0), col = nomor slot. */
const val DOCK_PAGE = -1

enum class ItemType { APP, FOLDER }

/**
 * Satu item di layar Home atau dock.
 * APP    -> [component] berisi kunci "package/class".
 * FOLDER -> [label] nama folder, [children] kunci komponen aplikasi di dalamnya.
 */
@Serializable
data class HomeItem(
    val id: String,
    val type: ItemType,
    val page: Int,
    val row: Int,
    val col: Int,
    val component: String? = null,
    val label: String? = null,
    val children: List<String> = emptyList(),
)

@Serializable
data class HomeLayout(
    val pageCount: Int = 1,
    val items: List<HomeItem> = emptyList(),
)

data class GridSpec(val rows: Int, val cols: Int, val dockSlots: Int) {
    fun rowsFor(page: Int) = if (page == DOCK_PAGE) 1 else rows
    fun colsFor(page: Int) = if (page == DOCK_PAGE) dockSlots else cols
}

/** Operasi murni (tanpa Android) atas layout Home, agar mudah diuji. */
object LayoutOps {
    const val DEFAULT_FOLDER_NAME = "Folder"

    fun itemAt(l: HomeLayout, page: Int, row: Int, col: Int): HomeItem? =
        l.items.firstOrNull { it.page == page && it.row == row && it.col == col }

    fun containsComponent(l: HomeLayout, component: String): Boolean =
        l.items.any { it.component == component || component in it.children }

    fun freeCell(l: HomeLayout, page: Int, grid: GridSpec): Pair<Int, Int>? {
        for (r in 0 until grid.rowsFor(page)) {
            for (c in 0 until grid.colsFor(page)) {
                if (itemAt(l, page, r, c) == null) return r to c
            }
        }
        return null
    }

    private fun inBounds(i: HomeItem, l: HomeLayout, grid: GridSpec): Boolean {
        val pageOk = i.page == DOCK_PAGE || i.page in 0 until l.pageCount
        return pageOk && i.row in 0 until grid.rowsFor(i.page) && i.col in 0 until grid.colsFor(i.page)
    }

    /** Menaruh [item] di sel kosong pertama (halaman pilihan dulu, lalu halaman lain, lalu halaman baru). */
    private fun place(l: HomeLayout, item: HomeItem, grid: GridSpec, preferredPage: Int): HomeLayout {
        val order = buildList {
            if (preferredPage in 0 until l.pageCount) add(preferredPage)
            for (p in 0 until l.pageCount) if (p !in this) add(p)
        }
        for (p in order) {
            val cell = freeCell(l, p, grid) ?: continue
            return l.copy(items = l.items + item.copy(page = p, row = cell.first, col = cell.second))
        }
        val newPage = l.pageCount
        return l.copy(pageCount = newPage + 1, items = l.items + item.copy(page = newPage, row = 0, col = 0))
    }

    fun addApp(
        l: HomeLayout, component: String, grid: GridSpec,
        preferredPage: Int = 0, newId: () -> String = { UUID.randomUUID().toString() },
    ): HomeLayout {
        if (containsComponent(l, component)) return l
        val item = HomeItem(newId(), ItemType.APP, 0, 0, 0, component = component)
        return place(l, item, grid, preferredPage)
    }

    /** Memindahkan item. Menjatuhkan app ke app lain membuat folder; ke folder menambah isinya. */
    fun move(
        l: HomeLayout, id: String, page: Int, row: Int, col: Int, grid: GridSpec,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): HomeLayout {
        val item = l.items.firstOrNull { it.id == id } ?: return l
        if (item.page == page && item.row == row && item.col == col) return l
        val pageOk = page == DOCK_PAGE || page in 0 until l.pageCount
        if (!pageOk || row !in 0 until grid.rowsFor(page) || col !in 0 until grid.colsFor(page)) return l

        val target = itemAt(l, page, row, col)
        return when {
            target == null ->
                l.copy(items = l.items.map { if (it.id == id) it.copy(page = page, row = row, col = col) else it })
            target.id == id -> l
            target.type == ItemType.FOLDER && item.type == ItemType.APP -> {
                val comp = item.component ?: return l
                val updated = target.copy(children = (target.children + comp).distinct())
                l.copy(items = l.items.filter { it.id != id }.map { if (it.id == target.id) updated else it })
            }
            target.type == ItemType.APP && item.type == ItemType.APP -> {
                val a = target.component ?: return l
                val b = item.component ?: return l
                val folder = HomeItem(
                    newId(), ItemType.FOLDER, target.page, target.row, target.col,
                    label = DEFAULT_FOLDER_NAME, children = listOf(a, b),
                )
                l.copy(items = l.items.filter { it.id != id && it.id != target.id } + folder)
            }
            else -> l // folder di atas item lain: ditolak
        }
    }

    fun remove(l: HomeLayout, id: String): HomeLayout = l.copy(items = l.items.filter { it.id != id })

    fun renameFolder(l: HomeLayout, id: String, name: String): HomeLayout {
        val clean = name.trim().ifEmpty { DEFAULT_FOLDER_NAME }
        return l.copy(items = l.items.map { if (it.id == id && it.type == ItemType.FOLDER) it.copy(label = clean) else it })
    }

    /** Folder kosong dihapus, folder berisi satu app diubah kembali menjadi app. */
    private fun normalize(l: HomeLayout): HomeLayout = l.copy(
        items = l.items.mapNotNull { i ->
            if (i.type != ItemType.FOLDER) i
            else when (i.children.size) {
                0 -> null
                1 -> HomeItem(i.id, ItemType.APP, i.page, i.row, i.col, component = i.children[0])
                else -> i
            }
        }
    )

    fun removeFromFolder(
        l: HomeLayout, folderId: String, component: String, grid: GridSpec,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): HomeLayout {
        val folder = l.items.firstOrNull { it.id == folderId && it.type == ItemType.FOLDER } ?: return l
        val stripped = l.copy(items = l.items.map {
            if (it.id == folderId) it.copy(children = it.children - component) else it
        })
        val normalized = normalize(stripped)
        return addApp(normalized, component, grid, preferredPage = folder.page.coerceAtLeast(0), newId = newId)
    }

    /** Dipanggil saat aplikasi dihapus dari perangkat. */
    fun removeComponent(l: HomeLayout, component: String): HomeLayout = normalize(
        l.copy(items = l.items
            .filterNot { it.type == ItemType.APP && it.component == component }
            .map { if (component in it.children) it.copy(children = it.children - component) else it })
    )

    /** Dipanggil saat grid mengecil: item di luar batas dipindah ke sel kosong. */
    fun fit(l: HomeLayout, grid: GridSpec, newId: () -> String = { UUID.randomUUID().toString() }): HomeLayout {
        val (ok, out) = l.items.partition { inBounds(it, l, grid) }
        var cur = l.copy(items = ok)
        for (item in out) cur = place(cur, item, grid, item.page)
        return cur
    }

    /** Menghapus halaman kosong di bagian akhir (minimal 1 halaman). */
    fun trimPages(l: HomeLayout): HomeLayout {
        val maxUsed = l.items.filter { it.page >= 0 }.maxOfOrNull { it.page } ?: 0
        return l.copy(pageCount = maxOf(1, maxUsed + 1))
    }
}

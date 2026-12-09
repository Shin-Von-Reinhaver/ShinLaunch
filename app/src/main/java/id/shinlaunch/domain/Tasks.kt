package id.shinlaunch.domain

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class TaskItem(val id: String, val title: String, val done: Boolean = false, val createdAt: Long = 0L)

object TaskOps {
    fun add(list: List<TaskItem>, title: String, now: Long, newId: () -> String = { UUID.randomUUID().toString() }): List<TaskItem> {
        val t = title.trim()
        if (t.isEmpty()) return list
        return list + TaskItem(newId(), t, false, now)
    }

    fun edit(list: List<TaskItem>, id: String, title: String): List<TaskItem> {
        val t = title.trim()
        if (t.isEmpty()) return list
        return list.map { if (it.id == id) it.copy(title = t) else it }
    }

    fun toggle(list: List<TaskItem>, id: String): List<TaskItem> =
        list.map { if (it.id == id) it.copy(done = !it.done) else it }

    fun delete(list: List<TaskItem>, id: String): List<TaskItem> = list.filterNot { it.id == id }

    /** Belum selesai di atas, lalu urut waktu dibuat. */
    fun sorted(list: List<TaskItem>): List<TaskItem> = list.sortedWith(compareBy({ it.done }, { it.createdAt }))
}

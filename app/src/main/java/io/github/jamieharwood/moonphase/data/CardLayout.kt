package io.github.jamieharwood.moonphase.data

/** Dashboard card ids, in the same order as the web app. */
object CardLayout {
    val DEFAULT = listOf(
        "moon", "radiant", "tides", "tonight", "solar", "earth", "swx", "solar-activity",
        "near", "passes", "deep", "events", "sky", "launches", "asteroids", "comets", "history",
    )

    fun normalize(raw: String?): List<String> {
        val saved = raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val seen = LinkedHashSet<String>()
        saved.forEach { if (it in DEFAULT) seen += it }
        DEFAULT.forEach { seen += it }
        return seen.toList()
    }

    fun parseHidden(raw: String?): Set<String> =
        raw?.split(',')?.map { it.trim() }?.filter { it in DEFAULT }?.toSet().orEmpty()

    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val next = order.toMutableList()
        val from = next.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in next.indices) return order
        val item = next.removeAt(from)
        next.add(to, item)
        return next
    }

    fun dropBefore(order: List<String>, movingId: String, beforeId: String?): List<String> {
        val next = order.toMutableList()
        if (!next.remove(movingId)) return order
        val at = if (beforeId == null) next.size else next.indexOf(beforeId).let { if (it < 0) next.size else it }
        next.add(at, movingId)
        return next
    }
}

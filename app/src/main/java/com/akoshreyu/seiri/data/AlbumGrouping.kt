package com.akoshreyu.seiri.data

data class Album(
    val path: String,
    val name: String,
    val count: Int,
    val cover: MediaItem,
)

object AlbumGrouping {
    fun parentFolderPath(path: String): String? {
        val normalized = FolderRules.normalizeFolderPath(path)
        val slash = normalized.lastIndexOf('/')
        if (slash <= 0) return null
        return normalized.substring(0, slash)
    }

    /** Groups [items] by parent folder. Cover is the newest item. Albums are newest-first. */
    fun group(
        items: List<MediaItem>,
        volumes: List<VolumeRoot> = emptyList(),
        internalStorageLabel: String = "",
    ): List<Album> {
        val grouped = LinkedHashMap<String, MutableList<MediaItem>>()
        for (item in items) {
            val parent = parentFolderPath(item.path) ?: continue
            grouped.getOrPut(parent) { mutableListOf() }.add(item)
        }
        return grouped.map { (path, group) ->
            val cover = group.maxWith(BY_CAPTURE_TIME)
            Album(
                path = path,
                name = AlbumNames.displayName(path, volumes, internalStorageLabel),
                count = group.size,
                cover = cover,
            )
        }.sortedWith(
            compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path },
        )
    }
}

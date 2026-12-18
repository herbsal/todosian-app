package com.isotjs.todosian.utils

/**
 * One level of the lists of a vault, seen as folders: what sits directly in [folder]
 * ("" is the vault itself). Paths are relative to the vault, e.g. "Kinder/Arzt/Robin".
 */
object ListFolders {
    /** A subfolder of the level with the number of lists anywhere below it. */
    data class Folder(val name: String, val path: String, val listCount: Int)

    data class Level<T>(val folders: List<Folder>, val lists: List<T>)

    /** Up to this many lists below a folder are shown at once, subfolders and all, without opening folders. */
    const val SHOW_ALL_UP_TO = 10

    /**
     * With at most [showAllUpTo] lists anywhere below [folder], they are all shown directly
     * (named with [nameIn], e.g. "Arzt/Robin"); otherwise the subfolders and the lists right in it.
     */
    fun <T> levelOf(items: List<T>, folder: String, showAllUpTo: Int = SHOW_ALL_UP_TO, pathOf: (T) -> String): Level<T> {
        val prefix = if (folder.isEmpty()) "" else "$folder/"
        val below = items.filter { prefix.isEmpty() || pathOf(it).startsWith(prefix, ignoreCase = true) }
        if (below.size <= showAllUpTo) return Level(emptyList(), below.sortedBy { pathOf(it).lowercase() })
        val folders = below
            .mapNotNull { item -> pathOf(item).substring(prefix.length).takeIf { '/' in it }?.substringBefore('/') }
            .groupingBy { it.lowercase() }
            .eachCount()
            .map { (key, count) ->
                val name = below.first { pathOf(it).substring(prefix.length).substringBefore('/').lowercase() == key }
                    .let { pathOf(it).substring(prefix.length).substringBefore('/') }
                Folder(name = name, path = prefix + name, listCount = count)
            }
            .sortedBy { it.name.lowercase() }
        val lists = below
            .filter { '/' !in pathOf(it).substring(prefix.length) }
            .sortedBy { pathOf(it).lowercase() }
        return Level(folders, lists)
    }

    /** The name of the list [path] as seen from [folder]: "Arzt/Robin" for "Kinder/Arzt/Robin" in "Kinder". */
    fun nameIn(path: String, folder: String): String =
        if (folder.isNotEmpty() && path.startsWith("$folder/", ignoreCase = true)) path.substring(folder.length + 1) else path

    /** The folder [path] sits in: "Kinder/Arzt" for "Kinder/Arzt/Robin", "" for "Inbox". */
    fun parentOf(path: String): String = path.substringBeforeLast('/', missingDelimiterValue = "")

    /** The folders from the vault down to [folder]: "A/B" → ["A", "A/B"]. */
    fun trail(folder: String): List<String> =
        if (folder.isEmpty()) emptyList() else folder.split('/').runningReduce { acc, part -> "$acc/$part" }
}

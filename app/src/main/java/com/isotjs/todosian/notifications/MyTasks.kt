package com.isotjs.todosian.notifications

import android.content.Context
import android.net.Uri
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.PersonScope
import com.isotjs.todosian.utils.TagDefinitions

/** The tasks of the people this device reminds about, see [PersonScope]. */
class MyTasks private constructor(
    private val definitions: Map<Uri, TagDefinitions>,
    private val scopes: Map<Uri, PersonScope?>,
) {
    fun definitionsOf(category: Category): TagDefinitions = category.vault?.let(definitions::get) ?: TagDefinitions.EMPTY

    fun has(category: Category, todo: Todo): Boolean =
        category.vault?.let(scopes::get)?.allows(todo.text, definitionsOf(category)) ?: true

    companion object {
        /** Reads the tags notes of the vaults of [categories]; not for the main thread. */
        fun load(context: Context, preferences: PreferencesManager, categories: List<Category>): MyTasks {
            val vaults = categories.mapNotNull { it.vault }.distinct()
            return MyTasks(
                definitions = vaults.associateWith { TaskReminderScheduler.loadTagDefinitions(context, it) },
                scopes = vaults.associateWith(preferences::getPersonScope),
            )
        }
    }
}

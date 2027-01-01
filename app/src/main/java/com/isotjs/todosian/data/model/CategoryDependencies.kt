package com.isotjs.todosian.data.model

import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask

/** [todo] of this list as [Dependencies] know it. */
fun Category.linked(todo: Todo): LinkedTask = LinkedTask(vault?.toString().orEmpty(), uri.toString(), todo, displayName)

/** Which of the tasks wait for others; none while dates and the like are switched off. */
fun List<Category>.dependencies(tasksPlugin: Boolean): Dependencies =
    if (!tasksPlugin) Dependencies.NONE else Dependencies(flatMap { category -> category.todos.map { category.linked(it) } })

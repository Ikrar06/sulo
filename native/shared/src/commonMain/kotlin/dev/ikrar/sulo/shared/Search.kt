package dev.ikrar.sulo.shared

/** Letters with a mark, and the plain letter people type instead. */
private const val MARKED = "àáâãäåèéêëìíîïòóôõöùúûüçñýÿ"
private const val PLAIN = "aaaaaaeeeeiiiiooooouuuucnyy"

private fun fold(text: String): String = buildString {
    text.lowercase().forEach { c ->
        val at = MARKED.indexOf(c)
        append(if (at < 0) c else PLAIN[at])
    }
}

/** The words typed, anywhere in the task's name, its course or the student's own note; capitals and marks make no difference. */
internal fun found(task: SuloTask, query: String): Boolean =
    fold("${task.name} ${task.course} ${task.note}").contains(fold(query.trim()))

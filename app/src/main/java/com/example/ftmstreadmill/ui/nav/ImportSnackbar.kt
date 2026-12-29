package com.example.ftmstreadmill.ui.nav

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.RestoreResult

/** Says what opening a file did. A backup isn't restored until the user asks, through [onRestore] with its text. */
suspend fun SnackbarHostState.showImport(result: ImportResult, res: Resources, onRestore: (String) -> Unit) {
    when (result) {
        is ImportResult.Imported -> showSnackbar(res.getQuantityString(R.plurals.imported_workouts, result.count, result.count))
        is ImportResult.ImportedProgram -> showSnackbar(res.getString(R.string.program_imported, result.name))
        is ImportResult.Failed -> showSnackbar(result.reason ?: res.getString(R.string.import_failed), withDismissAction = true)
        is ImportResult.Backup -> {
            val answer = showSnackbar(res.getString(R.string.backup_opened), res.getString(R.string.restore), withDismissAction = true)
            if (answer == SnackbarResult.ActionPerformed) onRestore(result.text)
        }
        is ImportResult.Restored -> showSnackbar(result.added.message(res))
    }
}

/** "Restored 1 workout and 3 history entries": names only what was added. */
fun RestoreResult.message(res: Resources): String {
    val parts = addedCounts().map { (text, count) -> res.getQuantityString(text, count, count) }
    return when (parts.size) {
        0 -> res.getString(R.string.restored_nothing)
        1 -> res.getString(R.string.restored_one, parts[0])
        2 -> res.getString(R.string.restored_two, parts[0], parts[1])
        else -> res.getString(R.string.restored_three, parts[0], parts[1], parts[2])
    }
}

/** The plural text and count of each kind that was added, in the order they're named. */
internal fun RestoreResult.addedCounts(): List<Pair<Int, Int>> = listOf(
    R.plurals.restored_workouts to workouts,
    R.plurals.restored_sessions to sessions,
    R.plurals.restored_programs to programs,
).filter { (_, count) -> count > 0 }

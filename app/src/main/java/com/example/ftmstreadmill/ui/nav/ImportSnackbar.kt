package com.example.ftmstreadmill.ui.nav

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.example.ftmstreadmill.R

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
        is ImportResult.Restored -> showSnackbar(res.getString(R.string.restored, result.workouts, result.sessions))
    }
}

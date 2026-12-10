package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.seren.foodmanager.ui.viewmodel.UpdateState
import com.seren.foodmanager.ui.viewmodel.UpdateViewModel

/** Finestra di aggiornamento: compare quando c'è una nuova versione o durante il download. */
@Composable
fun UpdateDialog(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsState()
    when (val s = state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = { viewModel.dismiss() },
            title = { Text("Nuova versione ${s.update.versionName}") },
            text = { Text("È disponibile un aggiornamento di Food Manager. Lo scarico e ti chiedo solo di confermare l'installazione.") },
            confirmButton = { TextButton(onClick = { viewModel.downloadAndInstall(s.update) }) { Text("Aggiorna") } },
            dismissButton = { TextButton(onClick = { viewModel.dismiss() }) { Text("Più tardi") } }
        )
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Scarico la versione ${s.update.versionName}") },
            text = {
                Column {
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("${(s.progress * 100).toInt()}%")
                }
            },
            confirmButton = {}
        )
        is UpdateState.Ready -> AlertDialog(
            onDismissRequest = { viewModel.dismiss() },
            title = { Text("Pronto da installare") },
            text = { Text("Se Android ti ha chiesto di consentire l'installazione da Food Manager, abilitala e poi premi Installa.") },
            confirmButton = { TextButton(onClick = { viewModel.install(s.file) }) { Text("Installa") } },
            dismissButton = { TextButton(onClick = { viewModel.dismiss() }) { Text("Chiudi") } }
        )
        is UpdateState.UpToDate -> AlertDialog(
            onDismissRequest = { viewModel.dismiss() },
            title = { Text("Nessun aggiornamento") },
            text = { Text("Hai già l'ultima versione.") },
            confirmButton = { TextButton(onClick = { viewModel.dismiss() }) { Text("OK") } }
        )
        is UpdateState.Error -> AlertDialog(
            onDismissRequest = { viewModel.dismiss() },
            title = { Text("Aggiornamento non riuscito") },
            text = { Text(s.message) },
            confirmButton = { TextButton(onClick = { viewModel.dismiss() }) { Text("OK") } }
        )
        UpdateState.Checking, UpdateState.Idle -> Unit
    }
}

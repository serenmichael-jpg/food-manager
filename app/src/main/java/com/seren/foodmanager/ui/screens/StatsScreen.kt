package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.ui.viewmodel.StatsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    familyId: String,
    onNavigateBack: () -> Unit,
    viewModel: StatsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(familyId) { viewModel.load(familyId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statistiche d'uso") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                    }
                }
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "7 giorni", 30 to "30 giorni", 0 to "Sempre").forEach { (d, label) ->
                        FilterChip(selected = state.days == d, onClick = { viewModel.setDays(d) }, label = { Text(label) })
                    }
                }
            }
            state.note?.let { note ->
                item { Text("Nota: $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
            item {
                StatsCard("Panoramica") {
                    StatRow("Operazioni registrate", state.total.toString())
                    state.byPerson.forEach { (who, n) -> StatRow(who, n.toString()) }
                    StatRow("Ricette create", state.recipesCreated.toString())
                    StatRow("Ricette eliminate", state.recipesDeleted.toString())
                }
            }
            item {
                StatsCard("Import con AI") {
                    StatRow("Riusciti", state.importsOk.toString())
                    StatRow("Falliti", state.importsFailed.toString())
                    if (state.importsOk + state.importsFailed > 0) {
                        StatRow("Tempo medio", String.format("%.1f s", state.importAvgSeconds))
                    }
                    state.importBySource.forEach { (src, v) -> StatRow(src, v) }
                    if (state.lastErrors.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Ultimi errori", style = MaterialTheme.typography.labelLarge)
                        state.lastErrors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            if (state.screens.isNotEmpty()) item { RankCard("Schermate più aperte", state.screens) }
            if (state.menuRecipes.isNotEmpty()) item { RankCard("Ricette più messe nel menù", state.menuRecipes) }
            if (state.shoppingItems.isNotEmpty()) item { RankCard("Articoli aggiunti più spesso", state.shoppingItems) }
            if (state.busiestDays.isNotEmpty()) item { RankCard("Giorni con più attività", state.busiestDays) }
        }
    }
}

@Composable
private fun StatsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun RankCard(title: String, rows: List<Pair<String, Int>>) {
    StatsCard(title) { rows.forEach { (label, n) -> StatRow(label, n.toString()) } }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

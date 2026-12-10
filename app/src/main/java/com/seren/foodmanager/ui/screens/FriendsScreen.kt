package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.ui.viewmodel.FriendsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    familyId: String,
    viewModel: FriendsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onFriendClick: (String, String) -> Unit // friendFamilyId, friendName
) {
    val friends by viewModel.friends.collectAsState()

    LaunchedEffect(familyId) {
        viewModel.loadFriends(familyId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ricettari Amici") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Indietro")
                    }
                }
            )
        }
    ) { padding ->
        if (friends.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("Nessun amico aggiunto.\nAggiungili dal pulsante nella lista ricette.", textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                item {
                    Text("Scegli un ricettario da esplorare", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                }
                items(friends, key = { it.id }) { friend ->
                    ListItem(
                        headlineContent = { Text(friend.name, style = MaterialTheme.typography.titleMedium) },
                        leadingContent = { Icon(Icons.Default.Group, null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { onFriendClick(friend.id, friend.name) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

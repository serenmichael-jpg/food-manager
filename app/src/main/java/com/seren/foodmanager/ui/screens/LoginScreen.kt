package com.seren.foodmanager.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.painterResource
import com.seren.foodmanager.R
import com.seren.foodmanager.ui.viewmodel.AuthState
import com.seren.foodmanager.ui.viewmodel.AuthViewModel

private const val WEB_CLIENT_ID = "3217662602-fodi8kgt8ocl9fh91gd0tm1mt70dfguv.apps.googleusercontent.com"

@Composable
fun LoginScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    onAuthenticated: (familyId: String) -> Unit,
    onNeedsFamily: (userId: String) -> Unit
) {
    val authState by viewModel.authState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(authState) {
        when (val s = authState) {
            is AuthState.Authenticated -> onAuthenticated(s.familyId)
            is AuthState.NeedsFamily   -> onNeedsFamily(s.userId)
            else -> {}
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.Image(
            painter = painterResource(id = R.drawable.login_bg),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Overlay semitrasparente se necessario per leggibilità
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentAlignment = Alignment.Center
        ) {
        when (authState) {
            is AuthState.Loading -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text("Accesso in corso…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is AuthState.Error -> {
                val msg = (authState as AuthState.Error).message
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
                    Text(msg, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    Button(onClick = { viewModel.signInWithGoogle(context, WEB_CLIENT_ID) }, shape = androidx.compose.foundation.shape.CircleShape) { Text("Riprova") }
                }
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 40.dp)
                ) {
                    Spacer(Modifier.height(32.dp))

                    // App icon area
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .shadow(12.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = "Logo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    }

                    Spacer(Modifier.height(28.dp))

                    Text(
                        "Food Manager",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Pianifica i pasti in famiglia,\nin modo semplice e condiviso.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )

                    Spacer(Modifier.height(48.dp))

                    // Feature pills
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FeaturePill("📅", "Menù")
                        FeaturePill("📖", "Ricette")
                        FeaturePill("🛒", "Spesa")
                    }

                    Spacer(Modifier.height(48.dp))

                    // Google sign-in button
                    Button(
                        onClick = { viewModel.signInWithGoogle(context, WEB_CLIENT_ID) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text(
                            "Continua con Google",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(48.dp))
                }
            }
        }
        }
    }
}

@Composable
private fun FeaturePill(emoji: String, label: String) {
    Surface(
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 0.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(emoji, fontSize = 22.sp)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FamilySetupScreen(
    userId: String,
    viewModel: AuthViewModel = hiltViewModel()
) {
    var mode by remember { mutableStateOf<String?>(null) }
    var familyName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    val authState by viewModel.authState.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.Image(
            painter = painterResource(id = R.drawable.login_bg),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("👨‍👩‍👧", fontSize = 52.sp)
            Spacer(Modifier.height(20.dp))
            Text(
                "Configura la famiglia",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Crea un gruppo o unisciti con un codice invito.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(32.dp))

            when (val s = authState) {
                is AuthState.Error   -> Text(s.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                is AuthState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                else -> {}
            }

            Spacer(Modifier.height(8.dp))

            if (mode == null) {
                Button(
                    onClick = { mode = "create" },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = androidx.compose.foundation.shape.CircleShape
                ) { Text("Crea nuova famiglia") }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { mode = "join" },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = androidx.compose.foundation.shape.CircleShape
                ) { Text("Unisciti con codice") }
            }

            if (mode == "create") {
                OutlinedTextField(
                    value = familyName,
                    onValueChange = { familyName = it },
                    label = { Text("Nome famiglia") },
                    placeholder = { Text("es. Famiglia Rossi") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.createFamily(familyName) },
                    enabled = familyName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = androidx.compose.foundation.shape.CircleShape
                ) { Text("Crea") }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { mode = null }) { Text("← Indietro") }
            }

            if (mode == "join") {
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it.uppercase().take(6) },
                    label = { Text("Codice invito") },
                    placeholder = { Text("6 caratteri") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.joinFamily(inviteCode) },
                    enabled = inviteCode.length == 6,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = androidx.compose.foundation.shape.CircleShape
                ) { Text("Unisciti") }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { mode = null }) { Text("← Indietro") }
            }
        }
    }
}
}

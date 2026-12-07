package com.warden.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LauncherApp() }
    }
}

private val LauncherColors = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF05260F),
    background = Color(0xFF0F1115),
    surface = Color(0xFF181B21),
    onBackground = Color(0xFFECECEC),
    onSurface = Color(0xFFECECEC)
)

@Composable
fun LauncherApp() {
    MaterialTheme(colorScheme = LauncherColors) {
        var tab by remember { mutableIntStateOf(0) }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, null) },
                        label = { Text("Inicio") }
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.List, null) },
                        label = { Text("Versiones") }
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Settings, null) },
                        label = { Text("Ajustes") }
                    )
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                when (tab) {
                    0 -> HomeScreen()
                    1 -> VersionsScreen()
                    else -> SettingsScreen()
                }
            }
        }
    }
}

@Composable
fun HomeScreen() {
    Text("Mi Launcher", style = MaterialTheme.typography.headlineLarge)
    Spacer(Modifier.height(4.dp))
    Text("Minecraft optimizado para celulares", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(24.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Instancia", style = MaterialTheme.typography.labelMedium)
            Text("Minecraft 1.12.2", style = MaterialTheme.typography.titleLarge)
            Text("Perfil: Rendimiento bajo", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { /* Fase 3: lanzar el juego */ }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PlayArrow, null)
                Text("  Jugar")
            }
        }
    }
}

@Composable
fun VersionsScreen() {
    val versions = listOf("1.21.11", "1.21", "1.20.1", "1.16.5", "1.12.2", "1.8.9")
    Text("Versiones", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(versions) { v ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Minecraft $v", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { /* Fase 2: descargar */ }) { Text("Descargar") }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    var lowRes by remember { mutableStateOf(true) }
    var lowRender by remember { mutableStateOf(true) }
    Text("Ajustes", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    SettingRow("Resolución reducida", lowRes) { lowRes = it }
    SettingRow("Distancia de render baja", lowRender) { lowRender = it }
}

@Composable
fun SettingRow(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

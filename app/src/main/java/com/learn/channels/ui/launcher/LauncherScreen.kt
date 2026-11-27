package com.learn.channels.ui.launcher

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Launcher: choose the SIMPLE module or the MODERATE module. */
@Composable
fun LauncherScreen(title: String, simpleText: String, moderateText: String, onSimple: () -> Unit, onModerate: () -> Unit) {
    Scaffold { pad ->
        Column(
            Modifier.padding(pad).padding(20.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text("Pick a learning module", style = MaterialTheme.typography.bodyLarge)
            ModuleCard("Simple module", simpleText, "Open simple", onSimple)
            ModuleCard("Moderate module", moderateText, "Open moderate", onModerate)
        }
    }
}

@Composable
private fun ModuleCard(heading: String, body: String, button: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(heading, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onClick) { Text(button) }
        }
    }
}

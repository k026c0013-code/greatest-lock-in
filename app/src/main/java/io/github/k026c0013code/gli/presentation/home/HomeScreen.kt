package io.github.k026c0013code.gli.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenAbout: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Greatest Lock-in") },
                actions = { TextButton(onClick = onOpenAbout) { Text("このアプリについて") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.padding(vertical = 4.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("状態：準備中", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "スケジュールはまだ設定されていません。制限は行っていません。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

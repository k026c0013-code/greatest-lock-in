package io.github.k026c0013code.gli.presentation.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("このアプリについて") },
                navigationIcon = { TextButton(onClick = onBack) { Text("戻る") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Greatest Lock-in", style = MaterialTheme.typography.headlineSmall)
            val context = LocalContext.current
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            Text("バージョン $version")
            Text(
                "自分で決めた時間帯に、通常のアプリ利用を自動で制限するための個人用アプリです。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "このアプリはインターネットに接続しません。画面の内容や入力した文字を取得しません。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

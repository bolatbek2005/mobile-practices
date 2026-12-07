package edu.practice.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(
                primary = Color(0xFFBAC5FF), secondary = Color(0xFFB5CDD3), tertiary = Color(0xFFFFBB81)
            ) else lightColorScheme(
                primary = Color(0xFF344B99), secondary = Color(0xFF3A656D),
                tertiary = Color(0xFF904C17), background = Color(0xFFFAF9FF)
            )
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize(), color = colors.background) {
                    when (BuildConfig.PRACTICE) {
                        1 -> ProfileScreen()
                        2 -> CollectionScreen()
                        3 -> FactsScreen()
                        4 -> TokyoScreen()
                        5 -> RickScreen()
                        else -> LibraryScreen()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PracticePage(title: String, back: (() -> Unit)? = null,
                          action: @Composable RowScope.() -> Unit = {}, body: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(title) }, navigationIcon = {
                if (back != null) TextButton(onClick = back) { Text("‹ Назад") }
            }, actions = action)
        },
        content = body
    )
}

@Composable
internal fun EmptyMessage(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

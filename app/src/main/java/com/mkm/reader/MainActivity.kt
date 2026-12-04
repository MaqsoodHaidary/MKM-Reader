@file:OptIn(ExperimentalMaterial3Api::class)

package com.mkm.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MkmTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainApp()
                }
            }
        }
    }
}

@Composable
fun MainApp() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableLongStateOf(-1L) }

    if (open >= 0) {
        BackHandler { open = -1 }
        ReaderScreen(open) { open = -1 }
    } else {
        val items = listOf(
            "Read" to Icons.Rounded.MenuBook,
            "Review" to Icons.Rounded.School,
            "Settings" to Icons.Rounded.Tune
        )
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar {
                    items.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { pad ->
            Surface(Modifier.padding(pad).fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (tab) {
                    0 -> LibraryScreen { open = it }
                    1 -> ReviewScreen()
                    else -> SettingsScreen()
                }
            }
        }
    }
}

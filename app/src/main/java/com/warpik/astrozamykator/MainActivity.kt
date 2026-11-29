package com.warpik.astrozamykator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.warpik.astrozamykator.data.AppDatabase
import com.warpik.astrozamykator.ui.theme.AstrozamykatorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val database = AppDatabase.getDatabase(this)
        val viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CarViewModel(database.carEventDao()) as T
            }
        })[CarViewModel::class.java]

        enableEdgeToEdge()
        setContent {
            AstrozamykatorTheme {
                MainScreen(viewModel)
            }
        }
    }
}

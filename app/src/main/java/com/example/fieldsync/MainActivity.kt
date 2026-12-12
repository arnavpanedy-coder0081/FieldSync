package com.example.fieldsync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.fieldsync.ui.navigation.FieldSyncApp
import com.example.fieldsync.ui.theme.FieldSyncTheme
import com.example.fieldsync.viewmodel.FieldSyncViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: FieldSyncViewModel by viewModels {
        FieldSyncViewModel.factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            FieldSyncTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FieldSyncApp(viewModel = viewModel)
                }
            }
        }
    }
}

package com.studiocell.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.studiocell.app.ui.StudioCellApp
import com.studiocell.app.ui.StudioCellTheme
import com.studiocell.app.ui.StudioCellViewModel

class MainActivity : ComponentActivity() {
    private val vm: StudioCellViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StudioCellTheme {
                StudioCellApp(vm)
            }
        }
    }
}

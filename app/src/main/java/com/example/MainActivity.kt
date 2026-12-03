package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.ClinicServerPreferences
import com.example.ui.ClinicServerSetupScreen
import com.example.ui.DoctorVisitApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var serverSelected by remember {
                mutableStateOf(ClinicServerPreferences.hasExplicitSelection(this@MainActivity))
            }
            if (serverSelected) {
                DoctorVisitApp()
            } else {
                ClinicServerSetupScreen(onConnected = { serverSelected = true })
            }
        }
    }
}

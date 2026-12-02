package com.alertavecinal.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.alertavecinal.app.presentation.AlertaScreen
import com.alertavecinal.app.data.SupabaseApi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            if (!SupabaseApi.isConfigured) {
                MaterialTheme {
                    Text("Configura SUPABASE_URL y SUPABASE_KEY en local.properties.", Modifier.padding(24.dp))
                }
            } else AlertaScreen()
        }
    }
}

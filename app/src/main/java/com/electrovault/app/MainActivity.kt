package com.electrovault.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.electrovault.app.ui.ElectroVaultApp
import com.electrovault.app.ui.VM

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("ev", 0)
        // If the app ever crashes, keep the error so it can be shown (and sent to me) on the next launch.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            prefs.edit().putString("crash", Log.getStackTraceString(e).take(3500)).commit()
            previous?.uncaughtException(t, e)
        }
        setContent {
            val vm: VM = viewModel()
            var crash by remember { mutableStateOf(prefs.getString("crash", null)) }
            ElectroVaultApp(vm)
            crash?.let { text ->
                AlertDialog(
                    onDismissRequest = { prefs.edit().remove("crash").apply(); crash = null },
                    confirmButton = {
                        TextButton({
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, text), "Share crash report"))
                        }) { Text("Share") }
                    },
                    dismissButton = { TextButton({ prefs.edit().remove("crash").apply(); crash = null }) { Text("Close") } },
                    title = { Text("The app crashed last time") },
                    text = { Text(text.take(900), fontSize = 10.sp, modifier = Modifier.verticalScroll(rememberScrollState())) })
            }
        }
    }
}

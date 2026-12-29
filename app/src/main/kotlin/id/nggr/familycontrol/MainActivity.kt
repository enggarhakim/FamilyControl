package id.nggr.familycontrol

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import id.nggr.familycontrol.ui.FamilyGuardApp
import id.nggr.familycontrol.ui.FamilyGuardTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels { AppViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FamilyGuardTheme { FamilyGuardApp(viewModel) } }
    }
}

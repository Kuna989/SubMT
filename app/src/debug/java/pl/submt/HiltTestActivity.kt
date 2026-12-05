package pl.submt

import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/** Host for Compose UI tests that need Hilt ViewModels. Exists only in debug builds. */
@AndroidEntryPoint
class HiltTestActivity : ComponentActivity()

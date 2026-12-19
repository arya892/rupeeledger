package com.personal.rupeeledger

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.rupeeledger.ui.MainViewModel
import com.personal.rupeeledger.ui.navigation.RupeeLedgerRoot
import com.personal.rupeeledger.ui.theme.RupeeLedgerTheme
import com.personal.rupeeledger.util.BiometricHelper

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as RupeeLedgerApp
        val viewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(app.repository)
        )[MainViewModel::class.java]

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var isUnlocked by remember { mutableStateOf(false) }
            var lockError by remember { mutableStateOf<String?>(null) }

            val needsLock = !state.isLoading && state.prefs.appLockEnabled && BiometricHelper.canAuthenticate(this)

            LaunchedEffect(needsLock) {
                if (needsLock && !isUnlocked) {
                    BiometricHelper.authenticate(
                        activity = this@MainActivity,
                        onSuccess = { isUnlocked = true; lockError = null },
                        onError = { lockError = it }
                    )
                }
            }

            RupeeLedgerTheme(themeMode = state.prefs.themeMode) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (needsLock && !isUnlocked) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text("RupeeLedger is Locked", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                lockError ?: "Authenticate to view your personal finances.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(onClick = {
                                BiometricHelper.authenticate(
                                    activity = this@MainActivity,
                                    onSuccess = { isUnlocked = true; lockError = null },
                                    onError = { lockError = it }
                                )
                            }) { Text("Unlock") }
                        }
                    } else {
                        RupeeLedgerRoot(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

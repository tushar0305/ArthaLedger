package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FinanceRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.performSignOut
import com.example.ui.AppShell
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.ArthaLedgerTheme
import com.example.ui.viewmodel.FinanceViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            ArthaLedgerRoot()
        }
    }
}

@Composable
private fun ArthaLedgerRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val authStateFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authStateFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val uid = currentUser?.uid
    if (uid == null) {
        ArthaLedgerTheme(themeMode = "SYSTEM") {
            AuthScreen(onAuthSuccess = { /* authStateFlow reacts automatically */ })
        }
    } else {
        key(uid) {
            val dbId = remember(context) { context.getString(R.string.firestore_database_id) }
            val factory = remember(uid, dbId) {
                viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(dbId)
                        FinanceViewModel(
                            repository = FinanceRepository(db = db, auth = Firebase.auth),
                            currentUserId = uid
                        )
                    }
                }
            }
            val financeViewModel: FinanceViewModel = viewModel(key = uid, factory = factory)
            val uiState by financeViewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = uiState.userProfile?.themeMode ?: "SYSTEM"

            ArthaLedgerTheme(themeMode = themeMode) {
                AppShell(
                    viewModel = financeViewModel,
                    userEmail = currentUser?.email,
                    userName = currentUser?.displayName,
                    onSignOut = {
                        performSignOut(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    }
                )
            }
        }
    }
}

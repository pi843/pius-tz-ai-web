package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.app.configureAppCheck
import com.example.ui.PiusTzApp
import com.example.ui.screens.onGoogleSignInClicked
import com.example.ui.screens.signOutUser
import com.example.ui.theme.PiusTzTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)

        // STEP 2: Full-bleed dark tactical edge-to-edge presentation.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            PiusTzTheme(darkTheme = true) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val credentialManager = remember(context) { CredentialManager.create(context) }
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

                var isSigningIn by remember { mutableStateOf(false) }
                var authErrorMessage by remember { mutableStateOf<String?>(null) }

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose {
                        Firebase.auth.removeAuthStateListener(listener)
                    }
                }

                val activeUser = currentUser
                val vmKey = activeUser?.uid ?: "guest"
                key(vmKey) {
                    PiusTzApp(
                        currentUserId = activeUser?.uid,
                        userEmail = activeUser?.email.orEmpty(),
                        userDisplayName = activeUser?.displayName.orEmpty(),
                        emailVerified = activeUser?.isEmailVerified == true,
                        isSigningIn = isSigningIn,
                        authErrorMessage = authErrorMessage,
                        onDismissAuthError = { authErrorMessage = null },
                        onSignInClick = {
                            if (!isSigningIn) {
                                authErrorMessage = null
                                isSigningIn = true
                                com.example.ui.screens.onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        authErrorMessage = null
                                        currentUser = Firebase.auth.currentUser
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authErrorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    }
                                )
                            }
                        },
                        onSignOut = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = {
                                    currentUser = null
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

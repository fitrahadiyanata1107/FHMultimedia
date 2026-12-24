package com.fh.multimedia.data.sync

import android.content.Context
import android.content.Intent
import android.accounts.AccountManager
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Result of a Google identity sign-in attempt.
 */
sealed interface GoogleAuthResult {
    /** Signed in with resolved email and display name. */
    data class Success(val email: String, val displayName: String) : GoogleAuthResult

    /** Credential Manager unavailable or no server client ID configured; caller can launch system account chooser. */
    data object FallbackToAccountChooser : GoogleAuthResult

    /** User cancelled or sign-in failed with message. */
    data class Error(val message: String) : GoogleAuthResult
}

/**
 * Modern Google Sign-In helper using AndroidX Credential Manager + Google ID,
 * with fallback to Android AccountManager chooser when Web Client ID is not configured.
 */
object GoogleAuthHelper {

    /**
     * Attempts Credential Manager Google ID sign-in if [webClientId] is provided;
     * otherwise signals fallback to system Google account chooser.
     */
    suspend fun signInWithCredentialManager(
        activityContext: Context,
        webClientId: String = ""
    ): GoogleAuthResult {
        val cleanClientId = webClientId.trim()
        if (cleanClientId.isBlank()) {
            return GoogleAuthResult.FallbackToAccountChooser
        }
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(cleanClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            val cred = result.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val email = googleCred.id.trim()
                val name = googleCred.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")
                if (email.isNotBlank()) {
                    GoogleAuthResult.Success(email = email, displayName = name)
                } else {
                    GoogleAuthResult.FallbackToAccountChooser
                }
            } else {
                GoogleAuthResult.FallbackToAccountChooser
            }
        } catch (_: NoCredentialException) {
            GoogleAuthResult.FallbackToAccountChooser
        } catch (_: Exception) {
            GoogleAuthResult.FallbackToAccountChooser
        }
    }

    /** Creates the system Google account chooser intent as fallback. */
    fun createSystemGoogleAccountIntent(): Intent =
        AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
}

package com.example.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository {
    private val auth = Firebase.auth

    val currentUser: FirebaseUser? get() = auth.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithGoogle(context: Context, activity: Activity): Result<Unit> {
        return try {
            val webClientId = context.getString(com.example.R.string.default_web_client_id)
            val googleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()

            val credentialManager = CredentialManager.create(context)
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential

            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val googleCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)

            auth.signInWithCredential(googleCredential).await()
            Result.success(Unit)
        } catch (e: GetCredentialCancellationException) {
            Log.w("AuthRepository", "User cancelled Google Sign-In", e)
            Result.failure(IllegalStateException("Google-Anmeldung abgebrochen."))
        } catch (e: Exception) {
            Log.e("AuthRepository", "Google Sign-In failed", e)
            Result.failure(IllegalStateException("Google-Anmeldung fehlgeschlagen. Probiere es nochmal oder nutze E-Mail."))
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Bitte gib eine gültige E-Mail-Adresse ein."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Das Passwort muss mindestens 6 Zeichen lang sein."))
        }
        return try {
            auth.signInWithEmailAndPassword(cleanEmail, password).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AuthRepository", "Email sign-in failed", e)
            Result.failure(IllegalStateException(mapEmailAuthError(e)))
        }
    }

    suspend fun registerWithEmail(email: String, password: String, displayName: String): Result<String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Bitte gib eine gültige E-Mail-Adresse ein."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Das Passwort muss mindestens 6 Zeichen lang sein."))
        }
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { "Spieler" } }
        return try {
            val res = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = res.user
            if (user != null) {
                runCatching {
                    val profile = userProfileChangeRequest {
                        this.displayName = cleanName
                    }
                    user.updateProfile(profile).await()
                }
            }
            Result.success(cleanName)
        } catch (e: Exception) {
            Log.e("AuthRepository", "Email registration failed", e)
            Result.failure(IllegalStateException(mapEmailAuthError(e)))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Bitte gib zuerst deine E-Mail-Adresse ein."))
        }
        return try {
            auth.sendPasswordResetEmail(cleanEmail).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AuthRepository", "Password reset failed", e)
            Result.failure(IllegalStateException(mapEmailAuthError(e)))
        }
    }

    private fun mapEmailAuthError(e: Exception): String {
        return when (e) {
            is FirebaseAuthWeakPasswordException -> "Das Passwort ist zu schwach (mindestens 6 Zeichen)."
            is FirebaseAuthUserCollisionException -> "Diese E-Mail-Adresse ist bereits registriert. Melde dich einfach an."
            is FirebaseAuthInvalidUserException -> "Kein Account mit dieser E-Mail gefunden. Registriere dich zuerst."
            is FirebaseAuthInvalidCredentialsException -> "E-Mail oder Passwort stimmt nicht."
            is FirebaseAuthException -> when (e.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" -> "E-Mail-Login ist in der Firebase Console noch nicht aktiviert."
                "ERROR_INVALID_EMAIL" -> "Bitte gib eine gültige E-Mail-Adresse ein."
                "ERROR_TOO_MANY_REQUESTS" -> "Zu viele Versuche. Bitte warte kurz und versuche es erneut."
                else -> e.localizedMessage ?: "Anmeldung fehlgeschlagen."
            }
            else -> e.localizedMessage ?: "Anmeldung fehlgeschlagen."
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            auth.signOut()
        }
    }

    suspend fun deleteCurrentAccount(): Result<Unit> {
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Kein Nutzer angemeldet."))
            user.delete().await()
            Result.success(Unit)
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Log.w("AuthRepository", "Recent login required for account deletion", e)
            Result.failure(IllegalStateException("Bitte melde dich kurz ab und wieder an, um deinen Account aus Sicherheitsgründen zu löschen."))
        } catch (e: Exception) {
            Log.e("AuthRepository", "Account deletion failed", e)
            Result.failure(e)
        }
    }
}

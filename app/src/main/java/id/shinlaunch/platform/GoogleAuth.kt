package id.shinlaunch.platform

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import id.shinlaunch.BuildConfig
import id.shinlaunch.domain.AccountState
import id.shinlaunch.domain.SignInResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface TokenResult {
    data class Ok(val token: String) : TokenResult
    data object Cancelled : TokenResult
    data class Failed(val message: String) : TokenResult
}

/** Jembatan antara ViewModel dan API Google yang membutuhkan Activity. Diisi oleh MainActivity. */
interface GoogleBridge {
    suspend fun signIn(): SignInResult
    suspend fun signOut()
    /** Token akses Drive (hanya folder data aplikasi); diminta saat dibutuhkan dan tidak pernah disimpan. */
    suspend fun driveToken(): TokenResult
}

object GoogleConfig {
    /** Client ID tipe Web dari Google Cloud (bukan rahasia). Kosong = login Google belum dikonfigurasi. */
    val webClientId: String get() = BuildConfig.GOOGLE_WEB_CLIENT_ID
    val isConfigured: Boolean get() = webClientId.isNotBlank()
    const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}

class GoogleAuth(
    private val activity: Activity,
    private val launchConsent: (IntentSender) -> Unit,
) : GoogleBridge {
    private var pendingToken: CompletableDeferred<TokenResult>? = null

    override suspend fun signIn(): SignInResult {
        if (!GoogleConfig.isConfigured) return SignInResult.Failure("Login Google belum dikonfigurasi (lihat docs/GOOGLE_SETUP.md)")
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(GoogleConfig.webClientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val cred = CredentialManager.create(activity).getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val g = GoogleIdTokenCredential.createFrom(cred.data)
                SignInResult.Success(
                    AccountState.SignedIn(
                        displayName = g.displayName ?: g.givenName ?: g.id,
                        email = g.id,
                        photoUrl = g.profilePictureUri?.toString(),
                    )
                )
            } else SignInResult.Failure("Jenis kredensial tidak dikenali")
        } catch (e: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            SignInResult.Failure("Tidak ada akun Google di perangkat, atau client ID/SHA-1 di Google Cloud belum cocok dengan aplikasi ini")
        } catch (e: GetCredentialException) {
            SignInResult.Failure("Login gagal: ${e.message ?: e.type}")
        } catch (e: GoogleIdTokenParsingException) {
            SignInResult.Failure("Respons Google tidak valid")
        }
    }

    override suspend fun signOut() {
        runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
    }

    override suspend fun driveToken(): TokenResult {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GoogleConfig.DRIVE_APPDATA_SCOPE)))
            .build()
        val result = try {
            Identity.getAuthorizationClient(activity).authorize(request).awaitResult()
        } catch (e: Exception) {
            return TokenResult.Failed("Otorisasi Drive gagal: ${e.message}")
        }
        if (result.hasResolution()) {
            val sender = result.pendingIntent?.intentSender ?: return TokenResult.Failed("Persetujuan Drive tidak dapat ditampilkan")
            val d = CompletableDeferred<TokenResult>()
            pendingToken = d
            launchConsent(sender)
            return d.await()
        }
        return result.accessToken?.let { TokenResult.Ok(it) } ?: TokenResult.Failed("Token Drive kosong")
    }

    /** Dipanggil MainActivity setelah layar persetujuan Google selesai. */
    fun onConsentResult(ok: Boolean, data: Intent?) {
        val d = pendingToken ?: return
        pendingToken = null
        if (!ok) { d.complete(TokenResult.Cancelled); return }
        try {
            val r = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            d.complete(r.accessToken?.let { TokenResult.Ok(it) } ?: TokenResult.Failed("Token Drive kosong"))
        } catch (e: Exception) {
            d.complete(TokenResult.Failed("Persetujuan Drive gagal: ${e.message}"))
        }
    }
}

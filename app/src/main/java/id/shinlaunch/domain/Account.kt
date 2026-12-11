package id.shinlaunch.domain

/** Status akun. Launcher berfungsi penuh dalam keadaan [LocalOnly]. Token tidak pernah disimpan di sini. */
sealed interface AccountState {
    data object LocalOnly : AccountState
    data class SignedIn(val displayName: String, val email: String, val photoUrl: String?) : AccountState
}

sealed interface SyncStatus {
    /** Login Google belum dikonfigurasi atau belum login. */
    data object NotAvailable : SyncStatus
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Synced(val atMillis: Long) : SyncStatus
    data class Failed(val reason: String) : SyncStatus
}

/** Hasil login; pesan sudah siap ditampilkan ke pengguna. */
sealed interface SignInResult {
    data class Success(val state: AccountState.SignedIn) : SignInResult
    data object Cancelled : SignInResult
    data class Failure(val message: String) : SignInResult
}

/** Profil lokal yang bisa dikustom tanpa login. */
data class ProfileView(
    val name: String,
    val status: String,
    val email: String?,
    val signedIn: Boolean,
)

object ProfileLogic {
    const val MAX_NAME = 40
    const val MAX_STATUS = 60

    /** Nama yang tampil: nama kustom > nama akun Google > nama bawaan. */
    fun displayName(custom: String, account: AccountState): String {
        val c = custom.trim()
        if (c.isNotEmpty()) return c
        if (account is AccountState.SignedIn && account.displayName.isNotBlank()) return account.displayName.trim()
        return Greeting.DEFAULT_NAME
    }

    fun initial(name: String): String = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

    fun clampName(s: String): String = s.take(MAX_NAME)
    fun clampStatus(s: String): String = s.take(MAX_STATUS)
}

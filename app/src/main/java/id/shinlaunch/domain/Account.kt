package id.shinlaunch.domain

/**
 * Lapisan akun & sinkronisasi. Saat ini hanya ada implementasi lokal.
 * Login Google (Credential Manager / Firebase Auth) dan backend sinkronisasi dapat dipasang
 * dengan mengimplementasikan dua antarmuka ini tanpa mengubah UI.
 */
sealed interface AccountState {
    /** Tidak ada login. Launcher berfungsi penuh. */
    data object LocalOnly : AccountState
    data class SignedIn(val displayName: String, val email: String, val photoUrl: String?) : AccountState
}

interface AuthRepository {
    /** True hanya jika provider login benar-benar terkonfigurasi di build ini. */
    val isAvailable: Boolean
    val state: AccountState
}

sealed interface SyncStatus {
    data object NotAvailable : SyncStatus
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Failed(val reason: String) : SyncStatus
}

interface SyncRepository {
    val isAvailable: Boolean
    val status: SyncStatus
}

class LocalOnlyAuth : AuthRepository {
    override val isAvailable = false
    override val state: AccountState = AccountState.LocalOnly
}

class NoSync : SyncRepository {
    override val isAvailable = false
    override val status: SyncStatus = SyncStatus.NotAvailable
}

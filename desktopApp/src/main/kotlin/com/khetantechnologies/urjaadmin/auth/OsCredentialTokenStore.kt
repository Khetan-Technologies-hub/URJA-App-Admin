package com.khetantechnologies.urjaadmin.auth

import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException

/**
 * Stores the session in the OS credential store: Windows Credential Manager, the macOS Keychain
 * or the Linux Secret Service. Never a plain file (specification §4.4).
 */
class OsCredentialTokenStore(
    private val service: String = SERVICE,
    private val account: String = ACCOUNT,
) : SecureTokenStore {
    private val keyring: Keyring by lazy { Keyring.create() }

    override fun read(): String? = try {
        keyring.getPassword(service, account)
    } catch (exception: PasswordAccessException) {
        null
    }

    override fun write(value: String) {
        keyring.setPassword(service, account, value)
    }

    override fun clear() {
        try {
            keyring.deletePassword(service, account)
        } catch (exception: PasswordAccessException) {
            // Nothing stored.
        }
    }

    private companion object {
        const val SERVICE = "URJA Admin"
        const val ACCOUNT = "firebase-session"
    }
}

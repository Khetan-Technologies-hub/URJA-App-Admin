package com.khetantechnologies.urjaadmin.auth

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

/** Builds an unsigned JWT with the given claims, enough for the client-side decoder. */
fun fakeIdToken(uid: String = "uid-1", claims: JsonObjectBuilder.() -> Unit = {}): String {
    val payload = buildJsonObject {
        put("sub", uid)
        put("user_id", uid)
        claims()
    }.toString()
    val encoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    return "${encoder.encode("""{"alg":"none"}""".encodeToByteArray())}." +
        "${encoder.encode(payload.encodeToByteArray())}.sig"
}

class FakeTokenStore(var value: String? = null) : SecureTokenStore {
    var clears = 0
    override fun read(): String? = value
    override fun write(value: String) {
        this.value = value
    }
    override fun clear() {
        clears++
        value = null
    }
}

class FakeGoogle(var result: () -> GoogleCredential = { GoogleCredential("google-id-token") }) : GoogleIdTokenSource {
    var signOuts = 0
    @Throws(AuthFailure::class, kotlin.coroutines.cancellation.CancellationException::class)
    override suspend fun signIn(): GoogleCredential = result()
    @Throws(kotlin.coroutines.cancellation.CancellationException::class)
    override suspend fun signOut() {
        signOuts++
    }
}

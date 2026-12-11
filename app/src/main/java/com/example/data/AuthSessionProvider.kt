package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

data class AuthUserSession(
    val uid: String,
    val email: String,
    val isEmailVerified: Boolean,
    val displayName: String? = null
)

interface AuthSessionProvider {
    fun currentVerifiedUser(): AuthUserSession?
    fun addAuthStateListener(listener: (AuthUserSession?) -> Unit)
    fun removeAuthStateListener(listener: (AuthUserSession?) -> Unit)
    fun signOut()
    fun signInWithGoogleToken(idToken: String, onSuccess: (AuthUserSession) -> Unit, onFailure: (Exception) -> Unit)
    fun signInWithEmail(email: String, pass: String, onSuccess: (AuthUserSession) -> Unit, onFailure: (Exception) -> Unit)
    fun registerWithEmail(email: String, pass: String, onSuccess: (AuthUserSession, Boolean, String?) -> Unit, onFailure: (Exception) -> Unit)
}

class FirebaseAuthSessionProvider : AuthSessionProvider {
    private val firebaseAuth: FirebaseAuth?
        get() = try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }

    private val listenerMap = mutableMapOf<(AuthUserSession?) -> Unit, FirebaseAuth.AuthStateListener>()

    private fun toVerifiedSession(user: com.google.firebase.auth.FirebaseUser?): AuthUserSession? {
        val rawEmail = user?.email?.trim()?.lowercase()
        if (user == null || rawEmail.isNullOrBlank()) return null
        return if (user.isEmailVerified) {
            AuthUserSession(
                uid = user.uid,
                email = rawEmail,
                isEmailVerified = true,
                displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            )
        } else {
            null
        }
    }

    override fun currentVerifiedUser(): AuthUserSession? = toVerifiedSession(firebaseAuth?.currentUser)

    override fun addAuthStateListener(listener: (AuthUserSession?) -> Unit) {
        val fbListener = FirebaseAuth.AuthStateListener { auth ->
            listener(toVerifiedSession(auth.currentUser))
        }
        listenerMap[listener] = fbListener
        firebaseAuth?.addAuthStateListener(fbListener)
    }

    override fun removeAuthStateListener(listener: (AuthUserSession?) -> Unit) {
        val fbListener = listenerMap.remove(listener) ?: return
        firebaseAuth?.removeAuthStateListener(fbListener)
    }

    override fun signOut() {
        firebaseAuth?.signOut()
    }

    override fun signInWithGoogleToken(
        idToken: String,
        onSuccess: (AuthUserSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val auth = firebaseAuth ?: run {
            onFailure(IllegalStateException("Auth unavailable"))
            return
        }
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnSuccessListener { result ->
                val user = result.user
                val email = user?.email?.trim()?.lowercase()
                if (user != null && !email.isNullOrBlank()) {
                    onSuccess(
                        AuthUserSession(
                            uid = user.uid,
                            email = email,
                            isEmailVerified = user.isEmailVerified,
                            displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
                        )
                    )
                } else {
                    onFailure(IllegalStateException("Google user email unavailable"))
                }
            }
            .addOnFailureListener { onFailure(it) }
    }

    override fun signInWithEmail(
        email: String,
        pass: String,
        onSuccess: (AuthUserSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val auth = firebaseAuth ?: run {
            onFailure(IllegalStateException("Auth unavailable"))
            return
        }
        auth.signInWithEmailAndPassword(email.trim().lowercase(), pass)
            .addOnSuccessListener { result ->
                val user = result.user
                val cleanEmail = user?.email?.trim()?.lowercase()
                if (user != null && !cleanEmail.isNullOrBlank()) {
                    onSuccess(AuthUserSession(user.uid, cleanEmail, user.isEmailVerified))
                } else {
                    onFailure(IllegalStateException("User unavailable"))
                }
            }
            .addOnFailureListener { onFailure(it) }
    }

    override fun registerWithEmail(
        email: String,
        pass: String,
        onSuccess: (AuthUserSession, Boolean, String?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val auth = firebaseAuth ?: run {
            onFailure(IllegalStateException("Auth unavailable"))
            return
        }
        val cleanEmail = email.trim().lowercase()
        auth.createUserWithEmailAndPassword(cleanEmail, pass)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    onFailure(IllegalStateException("User unavailable"))
                    return@addOnSuccessListener
                }
                user.sendEmailVerification().addOnCompleteListener { task ->
                    onSuccess(
                        AuthUserSession(user.uid, user.email?.trim()?.lowercase() ?: cleanEmail, user.isEmailVerified),
                        task.isSuccessful,
                        task.exception?.localizedMessage
                    )
                }
            }
            .addOnFailureListener { onFailure(it) }
    }
}

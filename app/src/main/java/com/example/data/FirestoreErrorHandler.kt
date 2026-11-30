package com.example.data

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

/**
 * Logs structured JSON diagnostics for cloud sync failures (without exposing raw
 * backend jargon in customer-facing UI text) and returns a friendly message.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    val user = auth?.currentUser
    val providers = JSONArray()
    user?.providerData?.forEach { info ->
        providers.put(
            JSONObject().apply {
                put("providerId", info.providerId)
                put("email", info.email ?: JSONObject.NULL)
            }
        )
    }

    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.name.lowercase())
        put("path", path ?: JSONObject.NULL)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("email", user?.email ?: JSONObject.NULL)
                put("emailVerified", user?.isEmailVerified ?: false)
                put("isAnonymous", user?.isAnonymous ?: false)
                put("providerInfo", providers)
            }
        )
    }
    Log.e("FirestoreError", payload.toString(), exception)

    return when (exception) {
        is FirebaseFirestoreException -> when (exception.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Unable to sync right now. Please sign in again or check your account permissions."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "No internet connection. Your changes will sync when you're back online."
            else -> "Could not sync data right now. Please try again."
        }
        is FirebaseNetworkException -> "Please check your internet connection and try again."
        else -> "Could not save changes right now. Please try again."
    }
}

/**
 * Translates authentication failures into clean, plain-language messages for shopkeepers.
 */
fun mapAuthErrorToUserMessage(exception: Throwable): String {
    return when (exception) {
        is FirebaseAuthWeakPasswordException ->
            "Please choose a stronger password (at least 6 characters)."
        is FirebaseAuthUserCollisionException ->
            "An account with this email already exists. Please switch to Login."
        is FirebaseAuthInvalidUserException ->
            "No account found with this email. Please sign up first."
        is FirebaseAuthInvalidCredentialsException ->
            "Incorrect email or password. Please check and try again."
        is FirebaseNetworkException ->
            "No internet connection. Please check your network and try again."
        is FirebaseAuthException -> when (exception.errorCode) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD" ->
                "Incorrect email or password. Please check and try again."
            "ERROR_USER_NOT_FOUND" ->
                "No account found with this email. Please sign up first."
            "ERROR_EMAIL_ALREADY_IN_USE" ->
                "An account with this email already exists. Please switch to Login."
            "ERROR_INVALID_EMAIL" ->
                "Please enter a valid email address."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            else -> "Unable to complete sign-in. Please verify your details and try again."
        }
        else -> "Unable to sign in right now. Please try again."
    }
}

/**
 * Lightweight coroutine bridge for Play Services Task<T> so we do not require an
 * extra kotlinx-coroutines-play-services dependency.
 */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
        if (continuation.isActive) {
            continuation.resume(result)
        }
    }
    addOnFailureListener { exception ->
        if (continuation.isActive) {
            continuation.resumeWithException(exception)
        }
    }
    addOnCanceledListener {
        if (continuation.isActive) {
            continuation.cancel()
        }
    }
}

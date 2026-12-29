package com.homemate.app.feature.auth.ui

enum class AuthMode { CREATE, JOIN, RESET_PIN }

data class AuthForm(
    val familyName: String = "",
    val relation: Relation? = null,
    val name: String = "",
    val pin: String = "",
    val recoveryCode: String = "",
    val submitting: Boolean = false,
    val error: AuthError? = null,
)

sealed interface AuthError {
    data object ShortFamilyName : AuthError
    data object MissingRelation : AuthError
    data object BadPin : AuthError
    data object MissingRecoveryCode : AuthError
    data object NoConnection : AuthError
    data class FromServer(val message: String) : AuthError
}

/** Quick checks on the phone; the server checks everything again. */
fun AuthForm.validate(mode: AuthMode): AuthError? = when {
    familyName.trim().length < 3 -> AuthError.ShortFamilyName
    relation == null -> AuthError.MissingRelation
    mode == AuthMode.RESET_PIN && recoveryCode.isBlank() -> AuthError.MissingRecoveryCode
    pin.length != 6 -> AuthError.BadPin
    else -> null
}

package com.example.cineone.core.common
sealed class Resource<out T> {
    data class Success<out T>(val data: T) : Resource<T>()
    data class Error(
        val message: String,
        val cause: Throwable? = null,
        val status: Int? = null,
        val errorCode: String? = null
    ) : Resource<Nothing>() {
        val requiresPhoneVerification: Boolean
            get() = status == 403 && errorCode == "PHONE_VERIFICATION_REQUIRED"
    }
    data object Loading : Resource<Nothing>()
}

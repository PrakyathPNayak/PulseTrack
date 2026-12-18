package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable

@Immutable
sealed interface UiState<out T> {
    @Immutable
    data object Loading : UiState<Nothing>

    @Immutable
    data class Success<out T>(val data: T) : UiState<T>

    @Immutable
    data class Error(
        val message: String,
        val retryable: Boolean = true,
    ) : UiState<Nothing>
}

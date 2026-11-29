package com.cornellappdev.android.eatery.ui.viewmodels.state

/** What the dining barcode sheet shows. */
sealed interface BarcodeUiState {
    /** The cached credentials haven't been read yet. */
    data object Loading : BarcodeUiState

    /**
     * No barcode can be shown: the credentials haven't been fetched for this account yet, or
     * they couldn't be turned into a barcode.
     */
    data object Unavailable : BarcodeUiState

    /** The current barcode value. A payment credential: never log it. */
    data class Ready(val digits: String) : BarcodeUiState {
        override fun toString() = "Ready(digits=<redacted>)"
    }
}

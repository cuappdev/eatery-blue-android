package com.cornellappdev.android.eatery.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cornellappdev.android.eatery.data.models.AccountBalances
import com.cornellappdev.android.eatery.data.models.BarcodeCredentials
import com.cornellappdev.android.eatery.data.models.NetworkError
import com.cornellappdev.android.eatery.data.models.Result
import com.cornellappdev.android.eatery.data.models.Transaction
import com.cornellappdev.android.eatery.data.models.TransactionAccountType
import com.cornellappdev.android.eatery.data.models.User
import com.cornellappdev.android.eatery.data.models.UserProfile
import com.cornellappdev.android.eatery.data.repositories.GETAccountRepository
import com.cornellappdev.android.eatery.data.repositories.UserRepository
import com.cornellappdev.android.eatery.ui.viewmodels.state.BarcodeUiState
import com.cornellappdev.android.eatery.ui.viewmodels.state.DisplayTransaction
import com.cornellappdev.android.eatery.ui.viewmodels.state.NetworkAction
import com.cornellappdev.android.eatery.ui.viewmodels.state.NetworkUiError
import com.cornellappdev.android.eatery.util.BarcodeGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val getAccountRepository: GETAccountRepository,
) : ViewModel() {

    data class ProfileUiState(
        val isLoginState: Boolean = true,
        val isLoading: Boolean = false,
        val accountTypeBalance: AccountBalances = AccountBalances(),
        val accountFilter: TransactionAccountType = TransactionAccountType.BRBS,
        val filterText: String = "",
        val filteredTransactions: List<DisplayTransaction> = emptyList(),
        val userProfile: UserProfile = UserProfile(),
        val error: NetworkUiError? = null
    )

    private val _queryFlow = MutableStateFlow("")
    private val _accountTypeFilterFlow = MutableStateFlow(TransactionAccountType.BRBS)
    private val _isLoginLoadingFlow = MutableStateFlow(false)
    private val _error = MutableStateFlow<NetworkUiError?>(null)

    /**
     * Whether financials data of previously logged-in user is being fetched.
     * Should show Account page if true.
     */
    private val _isRestoringSessionFlow = MutableStateFlow(false)

    private val loginDataState: Flow<ProfileUiState> = combine(
        userRepository.loadedUser,
        _queryFlow,
        _accountTypeFilterFlow,
        _isRestoringSessionFlow,
        _isLoginLoadingFlow,
    ) { loadedUser, query, accountFilter, isRestoringSession, loginLoading ->
        val isLoginState = loadedUser == null && !isRestoringSession
        val lowercaseQuery = query.lowercase()
        val thirtyDaysAgo = LocalDateTime.now().minusDays(30)
        val filteredTransactions = loadedUser?.transactions?.filter {
            it.location.lowercase().contains(lowercaseQuery)
                    && it.accountType == accountFilter
                    && it.date >= thirtyDaysAgo
        }?.map { it.toDisplayTransaction() } ?: emptyList()

        ProfileUiState(
            isLoginState = isLoginState,
            isLoading = loginLoading || isRestoringSession,
            accountTypeBalance = loadedUser?.toAccountBalances() ?: AccountBalances(),
            accountFilter = if (isLoginState) TransactionAccountType.BRBS else accountFilter,
            filterText = if (isLoginState) "" else query,
            filteredTransactions = filteredTransactions,
        )
    }

    val uiState = combine(
        loginDataState,
        _error,
        userRepository.userProfileFlow
    ) { dataState, error, userProfile ->
        dataState.copy(error = error, userProfile = userProfile)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState()
    )

    init {
        viewModelScope.launch {
            if (getAccountRepository.isLoggedIn()) {
                _isRestoringSessionFlow.value = true
                try {
                    getFinancials()
                } finally {
                    _isRestoringSessionFlow.value = false
                }
            }
        }
    }

    companion object {
        /** How often the barcode regenerates, matching iOS. Its value encodes the time. */
        private val BARCODE_REFRESH_INTERVAL = 5.seconds

        private fun LocalDateTime.formatDate(): String {
            val outputFormatter = DateTimeFormatter.ofPattern("h:mm a · EEEE, MMMM d")
            return outputFormatter.format(this)
        }

        private fun Transaction.toDisplayTransaction(): DisplayTransaction = DisplayTransaction(
            id = listOf(
                this.date,
                this.location,
                this.amount.toString(),
                this.accountType.name
            ).joinToString("|"),
            amount = this.amount,
            accountType = this.accountType,
            location = this.location,
            formattedDate = this.date.formatDate()
        )

        private fun User.toAccountBalances(): AccountBalances {
            return AccountBalances(
                brbBalance = this.brbBalance,
                cityBucksBalance = this.cityBucksBalance,
                laundryBalance = this.laundryBalance,
                mealSwipes = this.mealSwipes,
                mealSwipePlan = this.mealSwipePlan
            )
        }
    }

    fun setQuery(query: String) {
        _queryFlow.value = query
    }

    fun updateAccountFilter(newAccountType: TransactionAccountType) {
        _accountTypeFilterFlow.value = newAccountType
    }

    fun clearError() {
        _error.value = null
    }

    fun onLoginPressed() {
        clearError()
        _isLoginLoadingFlow.value = true
    }

    fun onLoginExited() {
        _isLoginLoadingFlow.value = false
    }

    fun onLoginWebViewSuccess(sessionId: String) {
        viewModelScope.launch {
            if (linkGETAccount(sessionId)) {
                getFinancials()
            }
        }
    }

    private fun onNetworkSuccess() {
        _error.value = null
    }

    private fun onNetworkFailure(action: NetworkAction, error: NetworkError) {
        _error.value = NetworkUiError.Failed(action, error)
        _isLoginLoadingFlow.value = false
    }

    /**
     * Fetches user data given [sessionId] and updates the state and user preferences.
     * Returns true if the account was linked successfully, false otherwise.
     */
    private suspend fun linkGETAccount(sessionId: String): Boolean {
        return when (val result = getAccountRepository.linkGETAccount(sessionId)) {
            is Result.Success -> {
                onNetworkSuccess()
                true
            }

            is Result.Error -> {
                onNetworkFailure(NetworkAction.LinkGetAccount, result.error)
                false
            }
        }
    }

    private suspend fun getFinancials() {
        when (val result = userRepository.getFinancials()) {
            is Result.Success -> {
                onNetworkSuccess()
                refreshProfileAndBarcodeData()
            }
            is Result.Error -> onNetworkFailure(NetworkAction.GetFinancials, result.error)
        }
    }

    /**
     * Loads the user's name, email, and photo if they aren't loaded yet, then refreshes the cached
     * barcode data so the barcode can be generated offline later. Runs after financials so it
     * doesn't hold up the balances.
     *
     * The profile stays in [UserRepository] until logout, so it's fetched once per login rather
     * than on every visit to this screen. Logging out clears it, so the next account fetches its
     * own.
     *
     * Each request renews the GET session if it has expired, so they run one after the other:
     * run at once, both could renew the session and invalidate each other's new session ID.
     * Failures show no error, since the balances already loaded: the profile card stays empty and
     * the existing barcode cache is kept.
     */
    private fun refreshProfileAndBarcodeData() {
        viewModelScope.launch {
            if (userRepository.userProfileFlow.value == UserProfile()) {
                userRepository.getProfile()
            }
            getAccountRepository.refreshBarcodeData()
        }
    }

    /**
     * The dining barcode, regenerated every [BARCODE_REFRESH_INTERVAL] while collected. Cold:
     * collect it only while the barcode is on screen. Uses the cached credentials, so it works
     * offline, and updates when a refresh caches new ones.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val barcodeUiState: Flow<BarcodeUiState> = getAccountRepository.barcodeCredentialsFlow
        .distinctUntilChanged()
        .flatMapLatest { credentials ->
            if (credentials == null) {
                flowOf<BarcodeUiState>(BarcodeUiState.Unavailable)
            } else {
                flow {
                    while (true) {
                        emit(generateBarcode(credentials))
                        delay(BARCODE_REFRESH_INTERVAL)
                    }
                }
            }
        }
        .onStart { emit(BarcodeUiState.Loading) }

    private fun generateBarcode(credentials: BarcodeCredentials): BarcodeUiState = try {
        BarcodeUiState.Ready(
            BarcodeGenerator.generateBarcode(
                seedHex = credentials.barcodeSeed,
                cashlessKey = credentials.patronId,
                timestamp = Instant.now().epochSecond
            )
        )
    } catch (_: IllegalArgumentException) {
        BarcodeUiState.Unavailable
    }
}

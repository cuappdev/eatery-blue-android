package com.cornellappdev.android.eatery.data.repositories

import com.cornellappdev.android.eatery.BuildConfig
import com.cornellappdev.android.eatery.data.NetworkApi
import com.cornellappdev.android.eatery.data.models.FavoriteEatery
import com.cornellappdev.android.eatery.data.models.FavoriteItem
import com.cornellappdev.android.eatery.data.models.Financials
import com.cornellappdev.android.eatery.data.models.ReportSendBody
import com.cornellappdev.android.eatery.data.models.Result
import com.cornellappdev.android.eatery.data.models.SessionID
import com.cornellappdev.android.eatery.data.models.Transaction
import com.cornellappdev.android.eatery.data.models.User
import com.cornellappdev.android.eatery.data.models.UserProfile
import com.cornellappdev.android.eatery.data.models.toTransactionAccountType
import com.cornellappdev.android.eatery.data.models.toUserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository @Inject constructor(
    private val networkApi: NetworkApi,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val getAccountRepository: GETAccountRepository,
    private val favoriteItemSyncRepository: FavoriteItemSyncRepository,
    private val authTokenRepository: AuthTokenRepository,
) {
    private val _loadedUser: MutableStateFlow<User?> = MutableStateFlow(null)

    /**
     * The currently loaded user. Null if no user is logged in.
     */
    val loadedUser: StateFlow<User?> = _loadedUser.asStateFlow()

    private val _favoriteEateriesFlow: MutableStateFlow<List<String>> =
        MutableStateFlow(emptyList())

    /**
     * A [StateFlow] emitting a list of the names of the user's favorite eateries.
     */
    val favoriteEateriesFlow: StateFlow<List<String>> = _favoriteEateriesFlow.asStateFlow()
    private val _favoriteItemsFlow: MutableStateFlow<List<String>> =
        MutableStateFlow(emptyList())

    /**
     * A [StateFlow] emitting a list of the names of the user's favorite menu items.     */
    val favoriteItemsFlow: StateFlow<List<String>> = _favoriteItemsFlow.asStateFlow()

    /** Expose whether a user is currently logged in. Delegates to UserPreferencesRepository. */
    val isLoggedInFlow: Flow<Boolean> = userPreferencesRepository.isLoggedInFlow

    private val _userProfile: MutableStateFlow<UserProfile> = MutableStateFlow(UserProfile())

    /**
     * The logged-in user's name, email, and profile picture. Kept in memory only, since the
     * backend asks that profile data not be cached.
     */
    val userProfileFlow: StateFlow<UserProfile> = _userProfile.asStateFlow()

    /** Makes [getProfile]'s session check and write atomic with [logout]. */
    private val profileMutex = Mutex()

    private val useLocalFavorites = BuildConfig.USE_LOCAL_FAVORITES

    suspend fun updateFavorites(): Result<Unit> {
        if (useLocalFavorites) {
            _favoriteEateriesFlow.value =
                userPreferencesRepository.favoriteEateryNamesFlow.firstOrNull() ?: emptyList()
            _favoriteItemsFlow.value =
                userPreferencesRepository.favoriteItemNamesFlow.firstOrNull() ?: emptyList()
            return Result.Success(Unit)
        }

        return authTokenRepository.authorizedNetworkCall {
            val matches = networkApi.getFavoriteMatches()
            _favoriteEateriesFlow.value = matches.mapNotNull { it.eateryName }
            _favoriteItemsFlow.value = run {
                val items: List<String> =
                    matches.flatMap { it.items.orEmpty() }.mapNotNull { it?.name }
                items.toList()
            }
        }
    }

    suspend fun sendReport(issue: String, report: String, eateryID: Int?): Result<Any> =
        resultOfNetworkCall {
            networkApi.sendReport(
                report = ReportSendBody(
                    eatery = eateryID,
                    content = "$issue: $report"
                )
            )
        }

    suspend fun addFavoriteItem(name: String): Result<Unit> {
        if (useLocalFavorites) {
            userPreferencesRepository.setFavoriteItemName(name, true)
            _favoriteItemsFlow.update { currentItems ->
                if (name !in currentItems) currentItems + name else currentItems
            }
            favoriteItemSyncRepository.setFavorite(name, isFavorite = true)
            return Result.Success(Unit)
        }

        return resultOfNetworkCall {
            networkApi.addFavoriteItem(
                item = FavoriteItem(item = name)
            )
            _favoriteItemsFlow.update { currentItems ->
                if (name !in currentItems) currentItems + name else currentItems
            }
        }
    }

    suspend fun removeFavoriteItem(name: String): Result<Unit> {
        if (useLocalFavorites) {
            userPreferencesRepository.setFavoriteItemName(name, false)
            _favoriteItemsFlow.update { currentItems ->
                currentItems.filter { it != name }
            }
            favoriteItemSyncRepository.setFavorite(name, isFavorite = false)
            return Result.Success(Unit)
        }

        return resultOfNetworkCall {
            networkApi.deleteFavoriteItem(
                item = FavoriteItem(name)
            )
            _favoriteItemsFlow.update { currentItems ->
                currentItems.filter { it != name }
            }
        }
    }

    suspend fun addFavoriteEatery(id: Int, eateryName: String): Result<Unit> {
        if (useLocalFavorites) {
            userPreferencesRepository.setFavoriteEateryName(eateryName, true)
            _favoriteEateriesFlow.update { currentEateries ->
                if (eateryName !in currentEateries) currentEateries + eateryName else currentEateries
            }
            return Result.Success(Unit)
        }

        return resultOfNetworkCall {
            networkApi.addFavoriteEatery(
                eatery = FavoriteEatery(id),
            )
            _favoriteEateriesFlow.update { currentEateries ->
                if (eateryName !in currentEateries) currentEateries + eateryName else currentEateries
            }
        }
    }

    suspend fun removeFavoriteEatery(id: Int, eateryName: String): Result<Unit> {
        if (useLocalFavorites) {
            userPreferencesRepository.setFavoriteEateryName(eateryName, false)
            _favoriteEateriesFlow.update { currentEateries ->
                currentEateries.filter { it != eateryName }
            }
            return Result.Success(Unit)
        }

        return resultOfNetworkCall {
            networkApi.deleteFavoriteEatery(
                eatery = FavoriteEatery(id)
            )
            _favoriteEateriesFlow.update { currentEateries ->
                currentEateries.filter { it != eateryName }
            }
        }
    }

    suspend fun getFinancials(): Result<Financials> = resultOfNetworkCall {
        var financials: Financials
        try {
            financials = networkApi.getFinancials(
                sessionId = SessionID(getAccountRepository.getSessionId())
            )
        } catch (_: Exception) {
            val pin = getAccountRepository.getPin() ?: throw IllegalStateException()
            val refreshResult = getAccountRepository.refreshLogin(pin = pin)
            if (refreshResult is Result.Error) throw IllegalStateException("refreshLogin failed")
            financials = networkApi.getFinancials(
                sessionId = SessionID(getAccountRepository.getSessionId())
            )
        }

        _loadedUser.value = User(
            brbBalance = financials.accounts?.brbBalance?.balance ?: 0.0,
            cityBucksBalance = financials.accounts?.cityBucksBalance?.balance ?: 0.0,
            laundryBalance = financials.accounts?.laundryBalance?.balance ?: 0.0,
            transactions = financials.transactions?.filterNotNull()
                ?.mapNotNull { transaction ->
                    val date = transaction.date?.toLocalDateTime()
                    if (transaction.amount == null ||
                        transaction.accountType == null ||
                        date == null ||
                        transaction.location == null
                    ) return@mapNotNull null
                    Transaction(
                        amount = transaction.amount,
                        accountType = transaction.accountType.toTransactionAccountType(),
                        date = date,
                        location = transaction.location
                    )
                } ?: emptyList(),
            mealSwipes = financials.accounts?.mealSwipes?.balance?.toInt(),
            mealSwipePlan = financials.accounts?.mealSwipes?.planType
        )
        financials
    }

    /**
     * Fetches the user's name, email, and photo. If the GET session has expired (401), gets a
     * new session with the saved PIN and tries once more, like [getFinancials].
     *
     * The profile is dropped if the user logged out or linked another account while the request
     * was in flight, so a late response can't show the old account's profile, like
     * [GETAccountRepository.refreshBarcodeData].
     */
    suspend fun getProfile(): Result<UserProfile> = resultOfNetworkCall {
        var sessionId = getAccountRepository.getSessionId()
        val response = try {
            networkApi.getProfile(sessionId = SessionID(sessionId))
        } catch (e: HttpException) {
            if (e.code() != 401) throw e
            val pin = getAccountRepository.getPin() ?: throw e
            val refreshResult = getAccountRepository.refreshLogin(pin = pin)
            if (refreshResult is Result.Error) throw IllegalStateException("refreshLogin failed")
            sessionId = getAccountRepository.getSessionId()
            networkApi.getProfile(sessionId = SessionID(sessionId))
        }
        val profile = withContext(Dispatchers.Default) { response.toUserProfile() }
        // Under the lock, logout either already cleared the session, so the check fails, or
        // hasn't started, so it resets the profile after this write.
        profileMutex.withLock {
            if (!sessionId.isNullOrEmpty() && getAccountRepository.getSessionId() == sessionId) {
                _userProfile.value = profile
            }
        }
        profile
    }

    private fun String.toLocalDateTime(): LocalDateTime? {
        val inputFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSX")
        return runCatching {
            ZonedDateTime
                .parse(this, inputFormatter)
                .withZoneSameInstant(java.time.ZoneId.systemDefault())
                .toLocalDateTime()
        }.getOrNull()
    }

    suspend fun logout() = profileMutex.withLock {
        _loadedUser.value = null
        getAccountRepository.clearSessionId()
        getAccountRepository.clearBarcodeData()
        getAccountRepository.setIsLoggedIn(false)
        _userProfile.value = UserProfile()
    }

    suspend fun hasOnboarded(): Boolean =
        userPreferencesRepository.hasOnboardedFlow.firstOrNull() ?: false
}
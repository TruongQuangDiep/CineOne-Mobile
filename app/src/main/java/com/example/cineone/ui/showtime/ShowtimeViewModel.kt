package com.example.cineone.ui.showtime

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cineone.CineOneApp
import com.example.cineone.core.common.Resource
import com.example.cineone.core.util.DateTimeUtils
import com.example.cineone.core.util.ExactTimeRangeFilter
import com.example.cineone.core.util.LocationFilterMode
import com.example.cineone.core.util.LocationUtils
import com.example.cineone.core.util.TimeSlotFilter
import com.example.cineone.data.repository.CinemaRepositoryImpl
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Showtime
import com.example.cineone.domain.repository.AuthRepository
import com.example.cineone.domain.usecase.GetCinemasUseCase
import com.example.cineone.domain.usecase.GetShowtimesUseCase
import com.example.cineone.ui.movie.MovieViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class DateItem(
    val dateString: String,
    val dayOfWeek: String,
    val dayOfMonth: String,
    val isSelected: Boolean = false
)

data class CinemaShowtimeGroupItem(
    val cinemaId: Long,
    val cinemaName: String,
    val brandName: String,
    val brandLogoUrl: String = "",
    val address: String,
    val city: String,
    val distanceKm: Double? = null,
    val showtimes: List<Showtime>
)

data class ShowtimeUiState(
    val isLoading: Boolean = false,
    val dates: List<DateItem> = emptyList(),
    val selectedDate: String = "",
    val selectedTimeSlot: TimeSlotFilter = TimeSlotFilter.ALL,
    val exactTimeRange: ExactTimeRangeFilter? = null,
    val availableBrands: List<String> = listOf("Đề xuất"),
    val brandLogos: Map<String, String> = emptyMap(),
    val selectedBrand: String = "Đề xuất",
    val availableCities: List<String> = emptyList(),
    val locationMode: LocationFilterMode = LocationFilterMode.NONE,
    val selectedCity: String = "",
    val currentLat: Double? = null,
    val currentLon: Double? = null,
    val homeLat: Double? = null,
    val homeLon: Double? = null,
    val homeAddress: String = "",
    val locationStatusMessage: String? = null,
    val isMissingHomeAddress: Boolean = false,
    val showMissingHomeAddressDialog: Boolean = false,
    val cinemaGroups: List<CinemaShowtimeGroupItem> = emptyList(),
    val showtimesByCinema: Map<String, List<Showtime>> = emptyMap(),
    val errorMessage: String? = null
)

class ShowtimeViewModel(
    private val getShowtimesUseCase: GetShowtimesUseCase,
    private val getCinemasUseCase: GetCinemasUseCase? = null,
    private val authRepository: AuthRepository? = null,
    private val nowProvider: () -> LocalDateTime = { DateTimeUtils.nowVietnam() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShowtimeUiState())
    val uiState: StateFlow<ShowtimeUiState> = _uiState.asStateFlow()

    private var rawShowtimes: List<Showtime> = emptyList()
    private var allCinemas: List<Cinema> = emptyList()
    private var initializedCriteria = false
    private var showtimesLoadJob: Job? = null

    init {
        generateUpcomingDates()
    }

    private fun generateUpcomingDates() {
        val today = LocalDate.now()
        val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val displayFormatter = DateTimeFormatter.ofPattern("dd/MM")

        val dateList = (0..6).map { offset ->
            val d = today.plusDays(offset.toLong())
            val dateStr = d.format(dateFormatter)
            val dayOfWeekStr = when (offset) {
                0 -> "Hôm nay"
                else -> when (d.dayOfWeek.value) {
                    1 -> "Thứ 2"
                    2 -> "Thứ 3"
                    3 -> "Thứ 4"
                    4 -> "Thứ 5"
                    5 -> "Thứ 6"
                    6 -> "Thứ 7"
                    else -> "CN"
                }
            }
            DateItem(
                dateString = dateStr,
                dayOfWeek = dayOfWeekStr,
                dayOfMonth = d.format(displayFormatter),
                isSelected = (offset == 0)
            )
        }

        val firstDate = dateList.firstOrNull()?.dateString ?: ""
        _uiState.value = _uiState.value.copy(
            dates = dateList,
            selectedDate = firstDate
        )
    }

    fun initWithPreservedCriteria(
        movieId: Long,
        initialDate: String = "",
        initialTimeSlot: String = "ALL",
        initialLocationMode: String = "NONE",
        initialCity: String = "",
        initialBrand: String = "",
        initialTimeFrom: String = "",
        initialTimeTo: String = "",
        initialStartDayOffset: String = "",
        initialEndDayOffset: String = "",
        initialStartInclusive: String = "",
        initialEndInclusive: String = "",
        context: Context? = null
    ) {
        val targetDate = applyPreservedCriteria(
            initialDate = initialDate,
            initialTimeSlot = initialTimeSlot,
            initialLocationMode = initialLocationMode,
            initialCity = initialCity,
            initialBrand = initialBrand,
            initialTimeFrom = initialTimeFrom,
            initialTimeTo = initialTimeTo,
            initialStartDayOffset = initialStartDayOffset,
            initialEndDayOffset = initialEndDayOffset,
            initialStartInclusive = initialStartInclusive,
            initialEndInclusive = initialEndInclusive,
            context = context
        )
        loadShowtimes(movieId = movieId, date = targetDate)
    }

    internal fun applyPreservedCriteria(
        initialDate: String = "",
        initialTimeSlot: String = "ALL",
        initialLocationMode: String = "NONE",
        initialCity: String = "",
        initialBrand: String = "",
        initialTimeFrom: String = "",
        initialTimeTo: String = "",
        initialStartDayOffset: String = "",
        initialEndDayOffset: String = "",
        initialStartInclusive: String = "",
        initialEndInclusive: String = "",
        context: Context? = null
    ): String {
        val currentDates = _uiState.value.dates
        val parsedInitialDate = initialDate.trim().takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val targetDate = when {
            parsedInitialDate != null -> parsedInitialDate.toString()
            else -> _uiState.value.selectedDate
        }
        val datesWithTarget = if (parsedInitialDate != null && currentDates.none { it.dateString == targetDate }) {
            val displayFormatter = DateTimeFormatter.ofPattern("dd/MM")
            val dayOfWeekStr = when (parsedInitialDate.dayOfWeek.value) {
                1 -> "Thứ 2"
                2 -> "Thứ 3"
                3 -> "Thứ 4"
                4 -> "Thứ 5"
                5 -> "Thứ 6"
                6 -> "Thứ 7"
                else -> "CN"
            }
            listOf(
                DateItem(
                    dateString = targetDate,
                    dayOfWeek = dayOfWeekStr,
                    dayOfMonth = parsedInitialDate.format(displayFormatter),
                    isSelected = true
                )
            ) + currentDates.map { it.copy(isSelected = false) }
        } else {
            currentDates.map { it.copy(isSelected = it.dateString == targetDate) }
        }
        val targetSlot = TimeSlotFilter.fromCode(initialTimeSlot)
        val targetExactTimeRange = ExactTimeRangeFilter.fromParams(
            timeFrom = initialTimeFrom,
            timeTo = initialTimeTo,
            startDayOffset = initialStartDayOffset,
            endDayOffset = initialEndDayOffset,
            startInclusive = initialStartInclusive,
            endInclusive = initialEndInclusive
        )
        val targetLoc = LocationFilterMode.fromCode(initialLocationMode)
        val cleanBrand = initialBrand.trim()

        if (!initializedCriteria) {
            initializedCriteria = true
            val initialBrandsList = if (cleanBrand.isNotBlank() && !cleanBrand.equals("Đề xuất", ignoreCase = true)) {
                listOf("Đề xuất", cleanBrand)
            } else {
                _uiState.value.availableBrands
            }
            _uiState.value = _uiState.value.copy(
                dates = datesWithTarget,
                selectedDate = targetDate,
                selectedTimeSlot = targetSlot,
                exactTimeRange = targetExactTimeRange,
                locationMode = targetLoc,
                selectedCity = initialCity,
                availableBrands = initialBrandsList,
                selectedBrand = cleanBrand.ifBlank { "Đề xuất" }
            )
            if (targetLoc == LocationFilterMode.CURRENT_LOCATION && context != null) {
                activateCurrentLocation(context)
            } else if (targetLoc == LocationFilterMode.HOME_LOCATION && context != null) {
                activateHomeLocation(context)
            }
        }
        return targetDate
    }

    fun onDateSelected(movieId: Long, selectedDateStr: String) {
        val updatedDates = _uiState.value.dates.map {
            it.copy(isSelected = (it.dateString == selectedDateStr))
        }
        _uiState.value = _uiState.value.copy(
            dates = updatedDates,
            selectedDate = selectedDateStr
        )
        loadShowtimes(movieId = movieId, date = selectedDateStr)
    }

    fun onTimeSlotSelected(slot: TimeSlotFilter) {
        _uiState.value = _uiState.value.copy(
            selectedTimeSlot = slot,
            exactTimeRange = null
        )
        recomputeFilteredGroups()
    }

    fun onBrandSelected(brand: String) {
        _uiState.value = _uiState.value.copy(selectedBrand = brand)
        recomputeFilteredGroups()
    }

    fun clearLocationFilter() {
        _uiState.value = _uiState.value.copy(
            locationMode = LocationFilterMode.NONE,
            selectedCity = "",
            locationStatusMessage = null,
            isMissingHomeAddress = false,
            showMissingHomeAddressDialog = false
        )
        recomputeFilteredGroups()
    }

    fun selectCityFilter(city: String) {
        val clean = city.trim()
        if (clean.isBlank()) {
            clearLocationFilter()
            return
        }
        _uiState.value = _uiState.value.copy(
            locationMode = LocationFilterMode.PROVINCE,
            selectedCity = clean,
            locationStatusMessage = "Tỉnh/TP: $clean",
            isMissingHomeAddress = false,
            showMissingHomeAddressDialog = false
        )
        recomputeFilteredGroups()
    }

    fun activateCurrentLocation(context: Context) {
        viewModelScope.launch {
            val coords = withContext(Dispatchers.IO) {
                LocationUtils.fetchDeviceLocation(context)
            }
            val fallback = allCinemas.firstOrNull { it.latitude != null && it.longitude != null }
            val lat = coords?.first ?: fallback?.latitude
            val lon = coords?.second ?: fallback?.longitude
            if (lat != null && lon != null) {
                _uiState.value = _uiState.value.copy(
                    locationMode = LocationFilterMode.CURRENT_LOCATION,
                    selectedCity = "",
                    currentLat = lat,
                    currentLon = lon,
                    locationStatusMessage = "Đang sắp xếp theo Vị trí gần tôi",
                    isMissingHomeAddress = false,
                    showMissingHomeAddressDialog = false
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    locationMode = LocationFilterMode.NONE,
                    locationStatusMessage = "Không thể xác định tọa độ GPS",
                    isMissingHomeAddress = false,
                    showMissingHomeAddressDialog = false
                )
            }
            recomputeFilteredGroups()
        }
    }

    fun onLocationPermissionDenied() {
        _uiState.value = _uiState.value.copy(
            locationMode = LocationFilterMode.NONE,
            locationStatusMessage = "Vui lòng cấp quyền GPS để lọc rạp gần bạn",
            isMissingHomeAddress = false,
            showMissingHomeAddressDialog = false
        )
    }

    fun dismissMissingHomeAddressDialog() {
        _uiState.value = _uiState.value.copy(
            showMissingHomeAddressDialog = false
        )
    }

    fun applyHomeAddress(context: Context, address: String) {
        val cleanAddr = address.trim()
        if (cleanAddr.isBlank()) return
        viewModelScope.launch {
            val coords = withContext(Dispatchers.IO) {
                LocationUtils.resolveAddressCoordinates(context, cleanAddr, allCinemas)
            }
            _uiState.value = _uiState.value.copy(
                locationMode = LocationFilterMode.HOME_LOCATION,
                selectedCity = "",
                homeAddress = cleanAddr,
                homeLat = coords?.first,
                homeLon = coords?.second,
                locationStatusMessage = "Vị trí nhà: $cleanAddr",
                isMissingHomeAddress = false,
                showMissingHomeAddressDialog = false
            )
            recomputeFilteredGroups()
        }
    }

    fun activateHomeLocation(context: Context) {
        val repo = authRepository
        val isLoggedIn = runCatching {
            CineOneApp.instance.networkModule.sessionManager.isLoggedIn()
        }.getOrDefault(false)

        if (repo == null || !isLoggedIn) {
            _uiState.value = _uiState.value.copy(
                locationMode = LocationFilterMode.NONE,
                locationStatusMessage = "Vui lòng đăng nhập để lọc theo Vị trí gần nhà",
                isMissingHomeAddress = false,
                showMissingHomeAddressDialog = false
            )
            return
        }

        viewModelScope.launch {
            repo.getProfile().collect { res ->
                if (res is Resource.Success) {
                    val addr = res.data?.address?.trim().orEmpty()
                    if (addr.isNotBlank()) {
                        val coords = withContext(Dispatchers.IO) {
                            LocationUtils.resolveAddressCoordinates(context, addr, allCinemas)
                        }
                        _uiState.value = _uiState.value.copy(
                            locationMode = LocationFilterMode.HOME_LOCATION,
                            selectedCity = "",
                            homeAddress = addr,
                            homeLat = coords?.first,
                            homeLon = coords?.second,
                            locationStatusMessage = "Vị trí nhà: $addr",
                            isMissingHomeAddress = false,
                            showMissingHomeAddressDialog = false
                        )
                        recomputeFilteredGroups()
                    } else {
                        _uiState.value = _uiState.value.copy(
                            locationMode = LocationFilterMode.NONE,
                            locationStatusMessage = "Chưa có địa chỉ nhà trong hồ sơ cá nhân",
                            isMissingHomeAddress = true,
                            showMissingHomeAddressDialog = true
                        )
                    }
                }
            }
        }
    }

    fun loadShowtimes(movieId: Long, date: String? = null) {
        val queryDate = date ?: _uiState.value.selectedDate
        showtimesLoadJob?.cancel()
        showtimesLoadJob = viewModelScope.launch {
            loadShowtimesInternal(movieId = movieId, queryDate = queryDate, loadCinemasAsync = true)
        }
    }

    internal suspend fun loadShowtimesInternal(
        movieId: Long,
        queryDate: String = _uiState.value.selectedDate,
        loadCinemasAsync: Boolean = false
    ) {
        rawShowtimes = emptyList()
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            cinemaGroups = emptyList(),
            showtimesByCinema = emptyMap()
        )

        // 1. Lấy danh sách rạp từ RAM/Disk cache trước (0ms), nếu chưa có thì tải ngầm song song
        if (allCinemas.isEmpty()) {
            allCinemas = CinemaRepositoryImpl.getCachedCinemasSnapshot()
        }
        if (allCinemas.isEmpty() && getCinemasUseCase != null) {
            val loadCinemasBlock: suspend () -> Unit = {
                val loadedCinemas = mutableListOf<Cinema>()
                var p = 0
                while (p < 15) {
                    var pageItems: List<Cinema> = emptyList()
                    getCinemasUseCase.invoke(q = null, city = null, status = "ACTIVE", page = p).collect { r ->
                        if (r is Resource.Success) {
                            pageItems = r.data.orEmpty()
                        }
                    }
                    if (pageItems.isEmpty()) break
                    loadedCinemas.addAll(pageItems)
                    allCinemas = loadedCinemas.distinctBy { it.cinemaId }
                    recomputeFilteredGroups()
                    if (pageItems.size < 10) break
                    p++
                }
            }
            if (loadCinemasAsync) {
                viewModelScope.launch { loadCinemasBlock() }
            } else {
                loadCinemasBlock()
            }
        }

        // 2. Tải suất chiếu của phim trong các ngày liên quan (hỗ trợ khoảng qua nửa đêm / offset âm)
        val combinedShowtimes = mutableListOf<Showtime>()
        var lastError: String? = null
        val targetDates = _uiState.value.exactTimeRange?.relevantDates(queryDate) ?: listOf(queryDate)

        for (targetDate in targetDates) {
            var page = 0
            while (page < 8) {
                var pageItems: List<Showtime> = emptyList()
                var hadError = false
                getShowtimesUseCase(movieId = movieId, date = targetDate, page = page).collect { resource ->
                    when (resource) {
                        is Resource.Loading -> Unit
                        is Resource.Success -> {
                            pageItems = resource.data.orEmpty()
                        }
                        is Resource.Error -> {
                            lastError = resource.message
                            hadError = true
                        }
                    }
                }
                if (hadError && page == 0) break
                if (pageItems.isEmpty()) break
                combinedShowtimes.addAll(pageItems)
                rawShowtimes = combinedShowtimes.distinctBy { it.showtimeId }

                val cinemaMap = allCinemas.associateBy { it.cinemaId }
                val now = nowProvider()
                val upcomingShowtimes = rawShowtimes.filter {
                    DateTimeUtils.isShowtimeUpcoming(it.startTime, it.status, now)
                }
                val brandsFromShowtimes = upcomingShowtimes.mapNotNull { st ->
                    val c = cinemaMap[st.cinemaId]
                    val b = c?.brandName?.trim().orEmpty()
                    if (b.isNotBlank()) b else st.cinemaName.trim().split(" ").firstOrNull()?.ifBlank { null }
                }.distinct()

                val cities = allCinemas.map { LocationUtils.formatStandardCityName(it.city) }.filter { it.isNotBlank() }.distinct().sorted()
                val currentCity = _uiState.value.selectedCity
                val resolvedCity = if (currentCity.isNotBlank()) {
                    val key = LocationUtils.normalizeCityKey(currentCity)
                    cities.firstOrNull { LocationUtils.normalizeCityKey(it) == key } ?: currentCity
                } else {
                    ""
                }

                val currentSelectedBrand = _uiState.value.selectedBrand
                val canonicalBrand = if (currentSelectedBrand != "Đề xuất" && currentSelectedBrand.isNotBlank()) {
                    brandsFromShowtimes.firstOrNull {
                        it.equals(currentSelectedBrand, ignoreCase = true) ||
                            LocationUtils.normalizeSearchText(it).contains(LocationUtils.normalizeSearchText(currentSelectedBrand))
                    } ?: currentSelectedBrand
                } else {
                    "Đề xuất"
                }

                val mergedBrands = (listOf("Đề xuất") + brandsFromShowtimes + listOfNotNull(
                    canonicalBrand.takeIf { it != "Đề xuất" }
                )).distinct()

                val brandLogosMap = allCinemas
                    .filter { it.brandName.isNotBlank() && it.brandLogoUrl.isNotBlank() }
                    .associate { it.brandName.trim() to it.brandLogoUrl.trim() }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    availableBrands = mergedBrands,
                    brandLogos = brandLogosMap,
                    selectedBrand = canonicalBrand,
                    availableCities = cities,
                    selectedCity = resolvedCity,
                    errorMessage = null
                )
                recomputeFilteredGroups()

                if (pageItems.size < 10) break
                page++
            }
        }

        rawShowtimes = combinedShowtimes.distinctBy { it.showtimeId }
        if (rawShowtimes.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                errorMessage = lastError
            )
            recomputeFilteredGroups()
        }
    }

    fun refreshUpcomingShowtimes() {
        recomputeFilteredGroups()
    }

    private fun recomputeFilteredGroups() {
        val state = _uiState.value
        val now = nowProvider()
        val cinemaMap = allCinemas.associateBy { it.cinemaId }
        val filteredByDistance = MovieViewModel.filterAndSortCinemas(
            cinemas = allCinemas,
            normalizedQuery = "",
            locationMode = state.locationMode,
            selectedCity = state.selectedCity,
            currentLat = state.currentLat,
            currentLon = state.currentLon,
            homeLat = state.homeLat,
            homeLon = state.homeLon,
            homeAddress = state.homeAddress
        ).associateBy { it.cinema.cinemaId }

        val slotFiltered = rawShowtimes.filter { st ->
            if (!DateTimeUtils.isShowtimeUpcoming(st.startTime, st.status, now)) {
                return@filter false
            }
            val exactRange = state.exactTimeRange
            if (exactRange != null && exactRange.hasBounds()) {
                exactRange.matches(st.startTime, state.selectedDate)
            } else {
                state.selectedTimeSlot.matches(st.startTime)
            }
        }

        val groups = slotFiltered
            .groupBy { it.cinemaId }
            .mapNotNull { (cinemaId, list) ->
                val cinemaObj = cinemaMap[cinemaId]
                val distItem = filteredByDistance[cinemaId]

                if (state.locationMode == LocationFilterMode.PROVINCE &&
                    state.selectedCity.isNotBlank() &&
                    allCinemas.isNotEmpty() &&
                    distItem == null
                ) {
                    return@mapNotNull null
                }

                val cName = cinemaObj?.name?.ifBlank { null }
                    ?: list.firstOrNull()?.cinemaName?.ifBlank { null }
                    ?: "Rạp CineOne"
                val bName = cinemaObj?.brandName?.ifBlank { null }
                    ?: cName.split(" ").firstOrNull().orEmpty()

                if (state.selectedBrand != "Đề xuất" && state.selectedBrand.isNotBlank()) {
                    val normBrand = LocationUtils.normalizeSearchText(state.selectedBrand)
                    val normTarget = LocationUtils.normalizeSearchText("$bName $cName")
                    if (!normTarget.contains(normBrand)) return@mapNotNull null
                }

                CinemaShowtimeGroupItem(
                    cinemaId = cinemaId,
                    cinemaName = cName,
                    brandName = bName,
                    brandLogoUrl = cinemaObj?.brandLogoUrl.orEmpty(),
                    address = cinemaObj?.address.orEmpty(),
                    city = cinemaObj?.city.orEmpty(),
                    distanceKm = distItem?.distanceKm,
                    showtimes = list.sortedBy { it.startTime }
                )
            }
            .sortedWith(
                compareBy<CinemaShowtimeGroupItem> { it.distanceKm ?: Double.MAX_VALUE }
                    .thenBy { it.cinemaName }
            )

        val groupedMap = groups.associate { it.cinemaName to it.showtimes }

        _uiState.value = state.copy(
            cinemaGroups = groups,
            showtimesByCinema = groupedMap
        )
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = CineOneApp.instance
                ShowtimeViewModel(
                    getShowtimesUseCase = app.useCaseModule.getShowtimesUseCase,
                    getCinemasUseCase = app.useCaseModule.getCinemasUseCase,
                    authRepository = app.repositoryModule.authRepository
                )
            }
        }
    }
}

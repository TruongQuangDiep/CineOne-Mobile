package com.example.cineone.ui.review

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Movie
import com.example.cineone.domain.model.MovieReviewsData
import com.example.cineone.domain.model.Review
import com.example.cineone.domain.model.ReviewEligibility
import com.example.cineone.domain.repository.MovieRepository
import com.example.cineone.domain.repository.ReviewRepository
import com.example.cineone.domain.usecase.CreateReviewUseCase
import com.example.cineone.domain.usecase.GetMoviesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeReviewRepo : ReviewRepository {
    var movieReviews: MovieReviewsData = MovieReviewsData(movieId = 1L, movieTitle = "Mai", averageRating = 4.8, reviewCount = 2)
    var myReviews: List<Review> = emptyList()
    var eligibility: ReviewEligibility = ReviewEligibility(eligible = true, alreadyReviewed = false)
    var createResult: Resource<Review> = Resource.Success(Review(reviewId = 10L, movieId = 1L, rating = 5, content = "Hay"))

    override fun getMovieReviews(movieId: Long): Flow<Resource<MovieReviewsData>> =
        flowOf(Resource.Success(movieReviews.copy(movieId = movieId)))

    override fun getMyReviews(): Flow<Resource<List<Review>>> =
        flowOf(Resource.Success(myReviews))

    override fun checkEligibility(movieId: Long): Flow<Resource<ReviewEligibility>> =
        flowOf(Resource.Success(eligibility))

    override fun createReview(movieId: Long, rating: Int, content: String): Flow<Resource<Review>> =
        flowOf(createResult)

    override fun getFeaturedReviews(limit: Int): Flow<Resource<List<Review>>> =
        flowOf(Resource.Success(emptyList()))
}

private class FakeReviewMovieRepo(private val movies: List<Movie>) : MovieRepository {
    override fun getMovies(q: String?, status: String?, genreId: Long?, page: Int, size: Int): Flow<Resource<List<Movie>>> =
        flowOf(Resource.Success(movies))

    override fun getMovieDetail(movieId: Long): Flow<Resource<Movie>> =
        flowOf(Resource.Success(movies.first { it.movieId == movieId }))
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleMovie() = Movie(
        movieId = 1L,
        title = "Mai",
        poster = "",
        trailer = "",
        duration = 131,
        releaseDate = "2026-12-01",
        genres = "Tâm lý",
        rating = 8.9,
        description = ""
    )

    @Test
    fun selectMovie_loadsReviewsAndPrefillsExistingReviewEligibility() = runTest(testDispatcher) {
        val reviewRepo = FakeReviewRepo().apply {
            eligibility = ReviewEligibility(
                eligible = true,
                alreadyReviewed = true,
                existingRating = 4,
                existingContent = "Phim rất cảm động"
            )
            myReviews = listOf(Review(reviewId = 2L, movieId = 1L, rating = 4, content = "Phim rất cảm động"))
        }
        val vm = ReviewViewModel(
            reviewRepository = reviewRepo,
            createReviewUseCase = CreateReviewUseCase(reviewRepo),
            getMoviesUseCase = GetMoviesUseCase(FakeReviewMovieRepo(listOf(sampleMovie())))
        )
        runCurrent()

        assertEquals(1, vm.uiState.value.movies.size)
        assertEquals(1, vm.uiState.value.myReviews.size)

        vm.selectMovie(sampleMovie())
        runCurrent()

        assertEquals(1L, vm.uiState.value.selectedMovie?.movieId)
        assertEquals(4, vm.uiState.value.formRating)
        assertEquals("Phim rất cảm động", vm.uiState.value.formContent)

        vm.setTab(ReviewTab.MY_REVIEWS)
        runCurrent()
        assertEquals(ReviewTab.MY_REVIEWS, vm.uiState.value.activeTab)
    }

    @Test
    fun formValidation_andSubmitReview_handlesSuccessAndError() = runTest(testDispatcher) {
        val reviewRepo = FakeReviewRepo()
        val vm = ReviewViewModel(
            reviewRepository = reviewRepo,
            createReviewUseCase = CreateReviewUseCase(reviewRepo),
            getMoviesUseCase = GetMoviesUseCase(FakeReviewMovieRepo(listOf(sampleMovie())))
        )
        runCurrent()

        vm.setFormRating(10)
        assertEquals(5, vm.uiState.value.formRating)
        vm.setFormRating(0)
        assertEquals(1, vm.uiState.value.formRating)

        vm.setFormContent("a".repeat(501))
        assertEquals("", vm.uiState.value.formContent)
        vm.setFormContent("  Rất đáng xem  ")
        assertEquals("  Rất đáng xem  ", vm.uiState.value.formContent)

        var successCalled = false
        vm.submitReview(movieId = 1L) { successCalled = true }
        runCurrent()

        assertTrue(successCalled)
        assertTrue(vm.uiState.value.submitSuccess)
        assertNull(vm.uiState.value.submitErrorMessage)

        vm.clearSubmitStatus()
        assertFalse(vm.uiState.value.submitSuccess)

        reviewRepo.createResult = Resource.Error("Bạn cần xem phim trước khi đánh giá")
        vm.submitReview(movieId = 1L) {}
        runCurrent()

        assertFalse(vm.uiState.value.submitSuccess)
        assertEquals("Bạn cần xem phim trước khi đánh giá", vm.uiState.value.submitErrorMessage)
    }
}

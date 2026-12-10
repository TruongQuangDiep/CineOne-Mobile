package com.example.cineone.ui.notification

import com.example.cineone.core.common.Resource
import com.example.cineone.core.notification.NotificationEventBus
import com.example.cineone.domain.model.Notification
import com.example.cineone.domain.repository.NotificationRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeNotificationRepository : NotificationRepository {
    var listResult: Resource<List<Notification>> = Resource.Success(emptyList())
    var detailResult: Resource<Notification> = Resource.Error("Not found")
    val markedReadIds = mutableListOf<Long>()
    var markAllCount = 0

    override fun getMyNotifications(filter: String?): Flow<Resource<List<Notification>>> =
        flowOf(listResult)

    override fun markAsRead(notificationId: Long): Flow<Resource<Notification>> {
        markedReadIds.add(notificationId)
        val current = (listResult as? Resource.Success)?.data
        if (current != null) {
            listResult = Resource.Success(
                current.map { if (it.notificationId == notificationId) it.copy(isRead = true) else it }
            )
        }
        return flowOf(
            Resource.Success(
                Notification(notificationId, null, "Title", "Msg", "SYSTEM", true, "")
            )
        )
    }

    override fun markAllAsRead(): Flow<Resource<Boolean>> {
        markAllCount++
        val current = (listResult as? Resource.Success)?.data
        if (current != null) {
            listResult = Resource.Success(current.map { it.copy(isRead = true) })
        }
        return flowOf(Resource.Success(true))
    }

    override fun getNotificationDetail(notificationId: Long): Flow<Resource<Notification>> =
        flowOf(detailResult)
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleNotifications() = listOf(
        Notification(1L, null, "Đặt vé thành công", "Vé #1", "BOOKING", isRead = false, createdAt = "2026-12-10"),
        Notification(2L, null, "Ưu đãi cuối tuần", "Giảm 20k", "PROMOTION", isRead = false, createdAt = "2026-12-09"),
        Notification(3L, null, "Bảo trì hệ thống", "Xong", "SYSTEM", isRead = true, createdAt = "2026-12-08")
    )

    @Test
    fun loggedOut_clearsNotificationsAndSetsUnreadToZero() = runTest(testDispatcher) {
        val repo = FakeNotificationRepository()
        val vm = NotificationViewModel(repo, isLoggedInProvider = { false })
        runCurrent()

        assertTrue(vm.uiState.value.notifications.isEmpty())
        assertEquals(0, NotificationEventBus.unreadCount.value)
    }

    @Test
    fun loggedIn_filtersTabs_marksSingleAndAllRead_andServesCachedDetail() = runTest(testDispatcher) {
        val repo = FakeNotificationRepository().apply {
            listResult = Resource.Success(sampleNotifications())
        }
        val vm = NotificationViewModel(repo, isLoggedInProvider = { true })
        runCurrent()

        assertEquals(3, vm.uiState.value.notifications.size)
        assertEquals(2, vm.uiState.value.unreadCount)
        assertEquals(2, NotificationEventBus.unreadCount.value)

        // Filter IMPORTANT excludes PROMOTION
        vm.selectTab(NotificationTab.IMPORTANT)
        assertEquals(listOf(1L, 3L), vm.uiState.value.filteredNotifications.map { it.notificationId })

        // Filter READ shows only read items
        vm.selectTab(NotificationTab.READ)
        assertEquals(listOf(3L), vm.uiState.value.filteredNotifications.map { it.notificationId })

        // Load detail from cache for unread item 1 -> marks as read
        vm.loadNotificationDetail(1L)
        runCurrent()
        assertTrue(vm.uiState.value.detailNotification?.isRead == true)
        assertEquals(1, vm.uiState.value.unreadCount)
        assertTrue(repo.markedReadIds.contains(1L))

        // Mark all as read
        vm.markAllAsRead()
        runCurrent()
        assertEquals(1, repo.markAllCount)
        assertEquals(0, vm.uiState.value.unreadCount)
        assertEquals(0, NotificationEventBus.unreadCount.value)
    }

    @Test
    fun loadNotificationDetail_fetchesFromRepoWhenNotCached() = runTest(testDispatcher) {
        val repo = FakeNotificationRepository().apply {
            listResult = Resource.Success(emptyList())
            detailResult = Resource.Success(
                Notification(99L, null, "Vé sắp chiếu", "Còn 30 phút", "REMINDER", isRead = false, createdAt = "")
            )
        }
        val vm = NotificationViewModel(repo, isLoggedInProvider = { true })
        runCurrent()

        vm.loadNotificationDetail(99L)
        runCurrent()

        assertEquals(99L, vm.uiState.value.detailNotification?.notificationId)
        assertTrue(vm.uiState.value.detailNotification?.isRead == true)
        assertTrue(repo.markedReadIds.contains(99L))
    }
}

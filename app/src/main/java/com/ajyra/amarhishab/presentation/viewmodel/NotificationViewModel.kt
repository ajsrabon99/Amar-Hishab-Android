package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class NotificationViewModel(
    private val notificationRepository: NotificationRepository
) : ViewModel() {

    val notifications: StateFlow<List<AppNotification>> = notificationRepository.notifications
    val unreadCount: StateFlow<Int> = notificationRepository.unreadCount

    private val _selectedCategory = MutableStateFlow<NotificationCategory?>(null)
    val selectedCategory: StateFlow<NotificationCategory?> = _selectedCategory.asStateFlow()

    val filteredNotifications: StateFlow<List<AppNotification>> = combine(
        notificationRepository.notifications,
        _selectedCategory
    ) { all, category ->
        if (category == null) all else all.filter { it.category == category }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), notificationRepository.notifications.value)

    fun selectCategory(category: NotificationCategory?) {
        _selectedCategory.value = category
    }

    fun markAsRead(id: String) {
        notificationRepository.markAsRead(id)
    }

    fun markAllAsRead() {
        notificationRepository.markAllAsRead()
    }

    fun clearAll() {
        notificationRepository.clearAll()
    }

    fun deleteNotification(id: String) {
        notificationRepository.deleteNotification(id)
    }
}

package com.example.accessibility

import com.example.domain.agent.AgentActionJson
import com.example.domain.agent.ScreenSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AccessibilityExecutionResult {
    data class Success(val detail: String) : AccessibilityExecutionResult
    data class Failure(val reason: String) : AccessibilityExecutionResult
}

interface AccessibilityDriver {
    suspend fun captureSnapshot(): ScreenSnapshot?
    suspend fun execute(action: AgentActionJson): AccessibilityExecutionResult
}

object AccessibilityBridge {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _currentPackage = MutableStateFlow<String?>(null)
    val currentPackage: StateFlow<String?> = _currentPackage.asStateFlow()

    private val _appOpenedEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val appOpenedEvents: SharedFlow<String> = _appOpenedEvents.asSharedFlow()

    @Volatile
    private var driver: AccessibilityDriver? = null

    fun attach(driver: AccessibilityDriver) {
        this.driver = driver
        _isConnected.value = true
    }

    fun detach() {
        this.driver = null
        _isConnected.value = false
    }

    fun onForegroundPackageChanged(packageName: String) {
        if (packageName.isNotBlank() && _currentPackage.value != packageName) {
            _currentPackage.value = packageName
            _appOpenedEvents.tryEmit(packageName)
        }
    }

    suspend fun captureSnapshot(): ScreenSnapshot? = driver?.captureSnapshot()

    suspend fun execute(action: AgentActionJson): AccessibilityExecutionResult {
        val current = driver
            ?: return AccessibilityExecutionResult.Failure("Accessibility control is not enabled.")
        return current.execute(action)
    }
}

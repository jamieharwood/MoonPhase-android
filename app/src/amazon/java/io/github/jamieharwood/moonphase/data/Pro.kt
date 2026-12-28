package io.github.jamieharwood.moonphase.data // pragma: allowlist secret

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Amazon Fire OS build: Orbitly Pro is included. There is no Play Billing client,
 * so every Pro feature is unlocked and purchase/restore events never fire.
 */
object Pro {
    const val PRODUCT_ID = "orbitly_pro"
    /** Amazon builds ship with Pro unlocked; hide purchase and restore UI. */
    const val offersPurchases = false

    data class State(
        val owned: Boolean = true,
        val price: String? = null,
        val available: Boolean = false,
        val pending: Boolean = false,
    )

    enum class Event { UNLOCKED, PENDING, NOT_FOUND, RESTORED, UNAVAILABLE, ERROR }

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()
    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun isPro(ctx: Context): Boolean = true

    fun ownedFlow(ctx: Context): Flow<Boolean> = flowOf(true)

    fun init(ctx: Context) {
        _state.value = State(owned = true)
    }

    fun buy(activity: Activity) = Unit

    fun restore() = Unit

    fun setDebugOverride(on: Boolean) = Unit
}

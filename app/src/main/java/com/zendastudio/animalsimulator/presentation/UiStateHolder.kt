package com.zendastudio.animalsimulator.presentation

/**
 * Pure-Kotlin reactive observable state container powering MVVM ViewModels without requiring
 * external coroutine/lifecycle dependencies. Calling [observe] immediately emits the current
 * state and returns an unsubscribe lambda for clean Dialog/View lifecycle disposal.
 */
class UiStateHolder<S>(initialState: S) {
    private var current: S = initialState
    private val listeners = LinkedHashSet<(S) -> Unit>()

    val value: S
        get() = current

    fun set(newState: S) {
        if (newState == current) return
        current = newState
        notifyAllListeners()
    }

    fun update(transform: (S) -> S) {
        val next = transform(current)
        if (next == current) return
        current = next
        notifyAllListeners()
    }

    /**
     * Forces emission even if a mutable backing model (e.g., FarmState) changed internally.
     */
    fun emit(newState: S) {
        current = newState
        notifyAllListeners()
    }

    fun observe(listener: (S) -> Unit): () -> Unit {
        listeners.add(listener)
        listener(current)
        return { listeners.remove(listener) }
    }

    fun clearObservers() {
        listeners.clear()
    }

    private fun notifyAllListeners() {
        val snapshot = listeners.toList()
        snapshot.forEach { it(current) }
    }
}

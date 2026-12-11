package com.nxc.zooz.container

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

object ContainerOperationLock {
    private val locks = ConcurrentHashMap<String, Mutex>()

    fun getLock(containerId: String): Mutex {
        return locks.computeIfAbsent(containerId) { Mutex() }
    }

    suspend fun <T> withLock(containerId: String, action: suspend () -> T): T {
        return getLock(containerId).withLock {
            action()
        }
    }
}

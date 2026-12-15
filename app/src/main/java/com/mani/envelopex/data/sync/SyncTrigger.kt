package com.mani.envelopex.data.sync

/**
 * Tiny abstraction over WorkManager so repositories stay JVM-testable and can request
 * durable Drive sync as soon as Room has persisted a change.
 */
interface SyncTrigger {
    /** Enqueue normal unique work (non-payment changes, app open, connectivity return). */
    fun requestSync()

    /** Enqueue expedited unique work after a payment is saved or resolved. */
    fun requestExpeditedSync()

    object None : SyncTrigger {
        override fun requestSync() = Unit
        override fun requestExpeditedSync() = Unit
    }
}

package com.recall.android.domain.scheduling

/**
 * Thread-safe registry of available schedulers.
 */
class SchedulerRegistry {
    private val lock = Any()
    private val storage = LinkedHashMap<SchedulerIdentifier, Scheduler>()

    fun register(scheduler: Scheduler) {
        synchronized(lock) {
            storage[scheduler.identifier] = scheduler
        }
    }

    fun scheduler(id: SchedulerIdentifier): Scheduler? =
        synchronized(lock) { storage[id] }

    /** Returns the scheduler for [id], or the first registered scheduler as fallback. */
    fun schedulerOrDefault(id: SchedulerIdentifier): Scheduler =
        synchronized(lock) {
            storage[id]
                ?: storage.values.firstOrNull()
                ?: error("SchedulerRegistry is empty — call registerBuiltins() first")
        }

    val all: List<Scheduler>
        get() = synchronized(lock) { storage.values.toList() }

    /** Registers all built-in schedulers (idempotent). */
    fun registerBuiltins() {
        register(SM2Scheduler())
        register(FastReviewScheduler())
        register(FSRSScheduler())
        register(FSRS6Scheduler())
        register(LanguageLearningScheduler())
        register(MedicalLearningScheduler())
        register(MathLearningScheduler())
    }

    companion object {
        val shared: SchedulerRegistry = SchedulerRegistry().apply { registerBuiltins() }
    }
}

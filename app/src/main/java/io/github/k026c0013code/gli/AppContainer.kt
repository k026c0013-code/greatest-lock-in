package io.github.k026c0013code.gli

import android.content.Context
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import io.github.k026c0013code.gli.enforcement.deviceowner.DeviceOwnerRestrictionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container (ADR-004). Created once in [GliApplication].
 * Later phases add repositories, the schedule coordinator and the standard restriction controller here.
 */
class AppContainer(context: Context) {

    @Suppress("unused") // used from Phase 2 onward
    private val appContext: Context = context.applicationContext

    /** Process-wide scope for short work started from receivers/services (goAsync). */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Placeholder until Phase 9; always reports itself unavailable. */
    val deviceOwnerController: RestrictionController = DeviceOwnerRestrictionController()
}

package id.nggr.familycontrol

import android.app.Application

/** Compiled only into demo builds. */
fun createEnvironment(@Suppress("UNUSED_PARAMETER") app: Application): AppEnvironment {
    val backend = DemoBackend()
    return AppEnvironment("demo", backend, demo = backend)
}

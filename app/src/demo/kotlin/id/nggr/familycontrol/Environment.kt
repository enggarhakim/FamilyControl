package id.nggr.familycontrol

/** Compiled only into demo builds. */
fun createEnvironment(): AppEnvironment {
    val backend = DemoBackend()
    return AppEnvironment("demo", backend, demo = backend)
}

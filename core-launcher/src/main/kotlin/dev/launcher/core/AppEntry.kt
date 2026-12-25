package dev.launcher.core

/** Launchable activity. Plain values only, so domain logic stays JVM-testable. */
data class AppEntry(
    val packageName: String,
    val className: String,
    val userSerial: Long,
    val label: String,
    val isMainProfile: Boolean,
) {
    /** Stable across reloads; used as LazyColumn key and for hide/icon caches. */
    val key: String = "$packageName/$className#$userSerial"
}

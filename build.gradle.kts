plugins {
    id("com.android.application") version "8.5.2" apply false
    id("com.android.library") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    // AA Bridge+ (WS0): every plugin the Hub workstreams need, added once so nobody else touches Gradle.
    id("com.google.devtools.ksp") version "1.9.24-1.0.20" apply false
    id("io.github.takahirom.roborazzi") version "1.26.0" apply false
}

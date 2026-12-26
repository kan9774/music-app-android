buildscript {
    dependencies {
        // AGP 9 built-in Kotlin support requires KGP >= 2.2.10; pin the project's
        // fixed Kotlin version (2.5.0) as documented in the AGP 9.0 release notes
        // ("Upgrade to a higher KGP version").
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    // NOTE: org.jetbrains.kotlin.android is NOT declared/applied: AGP 9.0+ has
    // built-in Kotlin support and rejects that plugin.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}

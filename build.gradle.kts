// Build-tool security corrections only. Do not force these versions into the
// application runtime classpath. The expanded OSV gate verifies resolved versions.
buildscript {
    configurations.named("classpath") {
        resolutionStrategy.eachDependency {
            val group = requested.group
            val name = requested.name
            val version = requested.version.orEmpty()
            val secureVersion = when {
                group == "io.netty" && version.startsWith("4.1.") -> "4.1.141.Final"
                group == "com.google.guava" && name == "guava" -> "33.8.0-jre"
                group == "org.bouncycastle" && name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") -> "1.87"
                group == "org.apache.commons" && name == "commons-compress" -> "1.28.0"
                group == "org.bitbucket.b_c" && name == "jose4j" -> "0.9.6"
                group == "org.jdom" && name == "jdom2" -> "2.0.6.1"
                else -> null
            }
            if (secureVersion != null) {
                useVersion(secureVersion)
                because("Phase 25D: remediate buildscript advisory findings; verify resolved graph in CI")
            }
        }
    }
}

plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// Toolchain: AGP 9.1.1, Kotlin 2.4.0, Gradle 9.7.1 (wrapper).
buildscript {
    repositories {
        mavenCentral()
        google()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:9.1.1")
        classpath(kotlin("gradle-plugin", version = "2.4.0"))
    }
}

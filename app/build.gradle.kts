plugins {
    id("com.android.application") version "8.6.1"
}

android {
    namespace = "com.diegoboston.miguidi"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.diegoboston.miguidi"
        minSdk = 23
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0) + 1
        versionName = System.getenv("GITHUB_RUN_NUMBER")?.let { "0.1.$it" } ?: "0.1"
    }
}

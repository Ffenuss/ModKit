plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Sync only reviewed source files. Never put :app or its entire source tree on the classpath.
val shared = layout.buildDirectory.dir("generated/owned").get().asFile
val syncOwned by tasks.registering(Sync::class) {
    val root = "io/github/ffenuss/modkit"
    from(rootProject.file("app/src/main/java")) {
        for (type in listOf("DisplayContract", "ReaderFile", "ReaderReview", "Variant", "ManagedProfile", "ProfileChoice"))
            include("$root/space/$type.java")
        for (screen in listOf("WorkEntry", "LocalCatalog", "BetaDiagnostics", "ReaderEditor", "ReaderTransfer", "VariantCenter"))
            include("$root/ui/screens/$screen.kt")
        include("$root/ui/theme/Theme.kt")
    }
    into(shared)
}

android {
    namespace = "io.github.ffenuss.modkit"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        applicationId = "io.github.ffenuss.modkit.guide"
        minSdk = 26
        targetSdk = 36
        versionCode = 30
        versionName = "0.0.30"
        buildConfigField("boolean", "FIXTURE_BETA", "true")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets.getByName("main").java.srcDir(shared)
    sourceSets.getByName("main").kotlin.srcDir(shared)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
androidComponents.beforeVariants { if (it.buildType != "debug") it.enable = false }
tasks.named("preBuild") { dependsOn(syncOwned) }
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}

import java.io.File
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val fixtureBeta = providers.gradleProperty("fixtureBeta").orNull == "true"
val runtimeProbeAssetDir =
    layout.buildDirectory.dir("generated/runtimeProbeAssets")
val runtimeProbeDexAsset =
    runtimeProbeAssetDir.map { it.file("modkit-runtime-probe.dex") }
val runtimeProbeNativeAssetRoot =
    runtimeProbeAssetDir.map {
        it.dir("modkit-runtime-probe-native")
    }
android {
    namespace = "io.github.ffenuss.modkit"
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "io.github.ffenuss.modkit"
        minSdk = 26
        targetSdk = 36
        buildConfigField("boolean", "FIXTURE_BETA", fixtureBeta.toString())
        versionCode = 30
        versionName = "0.0.30"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // CI/debug certificates are not the installed release's certificate.
            // Keep testing possible without deleting the user's existing ModKit.
            applicationIdSuffix = ".test"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    if (fixtureBeta) sourceSets.getByName("main").manifest.srcFile("src/fixtureBeta/AndroidManifest.xml")
    else sourceSets.getByName("main").assets.directories.add(runtimeProbeAssetDir.get().asFile.absolutePath)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":practicekit"))
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.android.tools.build:apksig:9.3.0")
    implementation("org.smali:dexlib2:2.5.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

val fixtureAssets = layout.buildDirectory.dir("generated/fixtureAssets")
android.sourceSets.getByName("androidTest").assets.directories.add(fixtureAssets.get().asFile.absolutePath)
val prepareFixtureAssets = tasks.register<Copy>("prepareFixtureAssets") {
    dependsOn(":testgame:assembleDebug")
    from(project(":testgame").layout.buildDirectory.file("outputs/apk/debug/testgame-debug.apk"))
    into(fixtureAssets)
    rename { "fixture.apk" }
}
tasks.configureEach {
    if (name == "mergeDebugAndroidTestAssets" || (name.contains("AndroidTest") && name.contains("Lint", ignoreCase = true))) dependsOn(prepareFixtureAssets)
}


val generateRuntimeProbeDexAsset =
    tasks.register("generateRuntimeProbeDexAsset") {
        dependsOn(":runtimeprobe:assembleDebug")
        outputs.file(runtimeProbeDexAsset)
        outputs.dir(runtimeProbeNativeAssetRoot)

        doLast {
            val payloadApk = project(":runtimeprobe")
                .layout
                .buildDirectory
                .file("outputs/apk/debug/runtimeprobe-debug.apk")
                .get()
                .asFile
            check(payloadApk.isFile && payloadApk.length() > 0L) {
                "Runtime probe payload APK was not produced."
            }

            val output = runtimeProbeDexAsset.get().asFile
            output.parentFile.mkdirs()
            val temp = File(
                output.parentFile,
                output.name + ".tmp",
            )
            temp.delete()
            output.delete()

            val providerMarker =
                "RuntimeEvidenceProvider".toByteArray(Charsets.UTF_8)
            val matchingDex = mutableListOf<ByteArray>()
            ZipFile(payloadApk).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (
                        !entry.isDirectory &&
                        Regex("""classes(?:\d*)?\.dex""")
                            .matches(entry.name)
                    ) {
                        val bytes = zip.getInputStream(entry).use {
                            it.readBytes()
                        }
                        val markerFound =
                            bytes.indices.any { start ->
                                start + providerMarker.size <= bytes.size &&
                                    providerMarker.indices.all { offset ->
                                        bytes[start + offset] ==
                                            providerMarker[offset]
                                    }
                            }
                        if (markerFound) matchingDex += bytes
                    }
                }
            }
            check(matchingDex.size == 1) {
                "Runtime probe provider must resolve to exactly one DEX; found " +
                    matchingDex.size
            }
            temp.outputStream().buffered().use { target ->
                target.write(matchingDex.single())
            }

            val magic = ByteArray(4)
            val magicBytesRead = temp.inputStream().use { input ->
                input.read(magic)
            }
            check(
                magicBytesRead == 4 &&
                    magic.contentEquals(
                        byteArrayOf(0x64, 0x65, 0x78, 0x0a),
                    ),
            ) {
                "Generated runtime probe payload is not a DEX file."
            }
            check(temp.renameTo(output)) {
                temp.delete()
                "Could not finalize runtime probe DEX asset."
            }


            val nativeRoot =
                runtimeProbeNativeAssetRoot.get().asFile
            nativeRoot.deleteRecursively()
            nativeRoot.mkdirs()
            val expectedAbis = listOf(
                "arm64-v8a",
                "armeabi-v7a",
                "x86",
                "x86_64",
            )
            val extractedAbis = mutableSetOf<String>()
            ZipFile(payloadApk).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val match = Regex(
                        """lib/(arm64-v8a|armeabi-v7a|x86|x86_64)/libmodkit_runtime_probe\.so""",
                    ).matchEntire(entry.name) ?: continue
                    val abi = match.groupValues[1]
                    check(extractedAbis.add(abi)) {
                        "Duplicate runtime probe native payload for $abi"
                    }
                    val nativeOutput = File(
                        nativeRoot,
                        "$abi/libmodkit_runtime_probe.so",
                    )
                    nativeOutput.parentFile.mkdirs()
                    zip.getInputStream(entry).use { source ->
                        nativeOutput.outputStream().buffered().use { target ->
                            source.copyTo(target)
                        }
                    }
                    val magic = ByteArray(4)
                    val read = nativeOutput.inputStream().use {
                        it.read(magic)
                    }
                    check(
                        read == 4 &&
                            magic.contentEquals(
                                byteArrayOf(
                                    0x7f,
                                    0x45,
                                    0x4c,
                                    0x46,
                                ),
                            ),
                    ) {
                        "Runtime probe native payload for $abi is not ELF."
                    }
                }
            }
            check(extractedAbis == expectedAbis.toSet()) {
                "Runtime probe native payload ABI set mismatch: " +
                    extractedAbis.sorted().joinToString()
            }

        }
    }

tasks.configureEach {
    if (
        (name.startsWith("merge") && name.endsWith("Assets")) ||
        name.contains("Lint", ignoreCase = true)
    ) {
        if (!fixtureBeta) dependsOn(generateRuntimeProbeDexAsset)
    }
}


// Structural native-discovery JVM regression consumes the actual NDK-built
// independent fixture ELF; never rely on a hand-authored fake library.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    dependsOn(":nativefixture:assembleDebug")
}

// The connected suite installs this independent APK alongside the existing fixtures.
tasks.matching { it.name == "assembleDebugAndroidTest" }.configureEach {
    dependsOn(":polar:assembleDebug")
}

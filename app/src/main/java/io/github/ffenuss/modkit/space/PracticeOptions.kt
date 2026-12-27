package io.github.ffenuss.modkit.space

/** Closed set of starting options for the cooperative practice game. */
internal object PracticeOptions {
    const val LEGACY = "owned_movement_shield_v1"
    const val CUSTOM = "owned_movement_shield_v2"
    const val STEP = 1
    const val SHIELD = 2
    const val BOTH = STEP or SHIELD

    fun eligible(profile: DeveloperProfile): Boolean =
        profile.source.packageName == "dev.modkit.fixture" && profile.source.versionCode == 1L

    fun key(profile: DeveloperProfile): String =
        "practice/$CUSTOM/${profile.source.packageName}/${profile.source.versionCode}/${profile.apkCount}/${profile.sha256}"

    fun initial(value: Any?): Int? = when (value) {
        null -> BOTH
        is Int -> value.takeIf { it in 0..BOTH }
        else -> null
    }
}

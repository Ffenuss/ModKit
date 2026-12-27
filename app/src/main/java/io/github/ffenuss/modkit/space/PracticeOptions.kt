package io.github.ffenuss.modkit.space

import dev.modkit.practice.PracticeSpec

/** Settings are namespaced by protocol and exact installed set. */
internal object PracticeOptions {
    const val STEP = 1
    const val SHIELD = 2
    const val BOTH = STEP or SHIELD

    fun spec(profile: DeveloperProfile): PracticeSpec? =
        PracticeSpec.preferred(profile.source.packageName, profile.source.versionCode)

    fun eligible(profile: DeveloperProfile): Boolean = spec(profile) != null

    fun key(profile: DeveloperProfile): String =
        "practice/${spec(profile)?.preset ?: "unsupported"}/${profile.source.packageName}/${profile.source.versionCode}/${profile.apkCount}/${profile.sha256}"

    fun initial(value: Any?, spec: PracticeSpec = PracticeSpec.TRAINING): Int? = when (value) {
        null -> spec.effects
        is Int -> value.takeIf { spec.validStart(it) }
        else -> null
    }
}

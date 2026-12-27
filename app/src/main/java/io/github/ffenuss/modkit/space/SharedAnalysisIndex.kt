package io.github.ffenuss.modkit.space

/** Only deliberately shared analyses enter this list. First entry is the legacy selection. */
internal object SharedAnalysisIndex {
    const val LIMIT = 32

    fun add(existing: List<DeveloperProfile>, selected: DeveloperProfile): List<DeveloperProfile> {
        val retained = existing.filterNot { it.source.packageName == selected.source.packageName }
        check(retained.size < LIMIT) {
            "В Companion уже $LIMIT игры. Отзовите ненужный профиль и повторите передачу."
        }
        check(retained.none { it.sha256 == selected.sha256 }) { "Несовместимый профиль." }
        return listOf(selected) + retained
    }

    /** Revoking an obsolete screen must not revoke a newly shared version. */
    fun remove(existing: List<DeveloperProfile>, digest: String): List<DeveloperProfile> =
        existing.filterNot { it.sha256 == digest }

    fun restore(ordered: String?, legacy: String?, read: (String) -> DeveloperProfile?): List<DeveloperProfile> {
        val ids = if (ordered == null) listOfNotNull(legacy)
            else if (ordered.isEmpty()) emptyList() else ordered.split(',', limit = LIMIT + 1)
        if (ids.size > LIMIT || ids.distinct().size != ids.size) return emptyList()
        val profiles = ids.mapNotNull { id ->
            if (!id.matches(Regex("[a-f0-9]{64}"))) null
            else read(id)?.takeIf { it.sha256 == id }
        }
        return if (profiles.distinctBy { it.source.packageName }.size == profiles.size) profiles
            else emptyList()
    }
}

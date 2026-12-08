package io.github.artcraftandroid.procraft.gallery

import java.io.File

/** Local gallery metadata. The native project archive does not include this file. */
sealed interface ArtworkOrigin {
    data class Version(val sourceId: String) : ArtworkOrigin
    data object Imported : ArtworkOrigin

    companion object {
        // The Rust gallery writes version markers using the same local filename.
        private const val FILE_NAME = "eon-origin.txt"
        private const val VERSION_PREFIX = "version:"
        private const val IMPORT = "import"
        private val folderId = Regex("[A-Za-z0-9_-]{1,128}")

        internal fun read(dir: File): ArtworkOrigin? = runCatching {
            val file = File(dir, FILE_NAME)
            if (!file.isFile || file.length() !in 1L..256L) return null
            val raw = file.readText()
            if (raw == IMPORT) Imported
            else raw.removePrefix(VERSION_PREFIX)
                .takeIf { raw.startsWith(VERSION_PREFIX) && folderId.matches(it) }
                ?.let(::Version)
        }.getOrNull()

        internal fun markImported(dir: File) = File(dir, FILE_NAME).writeText(IMPORT)
    }
}

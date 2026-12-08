package io.github.artcraftandroid.procraft.gallery

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtworkOriginTest {
    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun legacyAndInvalidMetadataDoesNotTurnNamesIntoLinks() {
        val dir = files.newFolder("Untitled - Version 2026-12-06")
        assertNull(ArtworkOrigin.read(dir))
        val marker = File(dir, "eon-origin.txt")
        for (invalid in listOf("version:", "version:../original", "version:stack\\name", "import\nother")) {
            marker.writeText(invalid)
            assertNull(ArtworkOrigin.read(dir))
        }
    }

    @Test
    fun readsVersionFolderIdAndWritesIndependentImportMarker() {
        val dir = files.newFolder()
        File(dir, "eon-origin.txt").writeText("version:original-id")
        assertEquals(ArtworkOrigin.Version("original-id"), ArtworkOrigin.read(dir))
        ArtworkOrigin.markImported(dir)
        assertEquals(ArtworkOrigin.Imported, ArtworkOrigin.read(dir))
    }
}

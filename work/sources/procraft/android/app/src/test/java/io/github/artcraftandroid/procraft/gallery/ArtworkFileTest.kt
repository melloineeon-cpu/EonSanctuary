package io.github.artcraftandroid.procraft.gallery

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtworkFileTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun archiveRestoresReferencesAndLayerDataWithoutWritingOutsideTheProject() {
        val files = mapOf(
            "artwork.json" to "{}",
            "reference.png" to "first",
            "reference-2.png" to "second",
            "layers/3.png" to "pixels",
            "layers/3.layerdata" to "editable",
            "layers/../../outside.png" to "unsafe",
            "layers/note.txt" to "unrelated",
            "eon-origin.txt" to "version:another-installation",
        )
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        val project = folder.newFolder()
        assertTrue(ArtworkFile.read(ByteArrayInputStream(bytes.toByteArray()), project))
        for (name in files.keys.take(5)) assertEquals(files[name], File(project, name).readText())
        assertFalse(File(project, "layers/note.txt").exists())
        assertFalse(File(project, "eon-origin.txt").exists())
        assertFalse(File(folder.root, "outside.png").exists())
    }
}

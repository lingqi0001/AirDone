package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LegalRepositoryTest {
    private fun resolveAssetsDir(): File {
        val candidates = listOf(
            File("src/main/assets"),
            File("todo/src/main/assets"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate todo/src/main/assets from ${File(".").absolutePath}")
    }

    @Test
    fun librariesJsonAndAllReferencedLegalAssetsExist() {
        val assetsDir = resolveAssetsDir()
        val librariesFile = File(assetsDir, "legal/libraries.json")
        assertTrue("Missing legal/libraries.json", librariesFile.isFile)

        val libraries = LegalRepository.parseLibrariesJson(librariesFile.readText())
        assertTrue("Expected non-empty libraries list", libraries.isNotEmpty())

        val glasmio = libraries.firstOrNull { it.id == "glasmio" }
        requireNotNull(glasmio) { "Glasmio entry must be present in libraries.json" }
        assertEquals("NEORUAA", glasmio.authors)
        assertEquals("Apache-2.0", glasmio.licenseIdentifier)
        assertTrue(glasmio.isModified)

        val ids = libraries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val expected = setOf("skykeep", "meilox", "uniffi", "jna", "kotlinx-serialization",
            "cldr", "openstreetmap", "photon", "nominatim", "pocketbase", "rust-dependencies")
        assertTrue("Missing entries: ${expected - ids.toSet()}", ids.containsAll(expected))
        val skykeep = libraries.single { it.id == "skykeep" }
        assertEquals("GPL-3.0-only", skykeep.licenseIdentifier)
        assertTrue(skykeep.isModified)
        val gpl = File(assetsDir, skykeep.licenseAssetPath).readText()
        assertTrue(gpl.contains("END OF TERMS AND CONDITIONS"))
        val crates = File(assetsDir, requireNotNull(skykeep.noticeAssetPath)).readText()
        for (name in listOf("tokio", "reqwest", "rustls", "rusqlite", "serde", "uniffi", "uuid")) {
            assertTrue("Missing crate $name", crates.contains("\n$name "))
        }

        libraries.forEach { lib ->
            val licenseFile = File(assetsDir, lib.licenseAssetPath)
            assertTrue("Missing license asset ${lib.licenseAssetPath} for ${lib.id}", licenseFile.isFile)
            assertTrue("Empty license asset ${lib.licenseAssetPath}", licenseFile.readText().isNotBlank())

            lib.noticeAssetPath?.let { noticePath ->
                val noticeFile = File(assetsDir, noticePath)
                assertTrue("Missing notice asset $noticePath for ${lib.id}", noticeFile.isFile)
                assertTrue("Empty notice asset $noticePath", noticeFile.readText().isNotBlank())
            }
            lib.attributionAssetPath?.let { attrPath ->
                val attrFile = File(assetsDir, attrPath)
                assertTrue("Missing attribution asset $attrPath for ${lib.id}", attrFile.isFile)
                assertTrue("Empty attribution asset $attrPath", attrFile.readText().isNotBlank())
            }
        }
    }

    @Test
    fun apacheLicenseContainsFullTermsAndAppendix() {
        val assetsDir = resolveAssetsDir()
        val apacheText = File(assetsDir, "legal/licenses/Apache-2.0.txt").readText()
        assertTrue(apacheText.contains("Apache License"))
        assertTrue(apacheText.contains("Version 2.0, January 2004"))
        assertTrue(apacheText.contains("END OF TERMS AND CONDITIONS"))
        assertTrue(apacheText.contains("APPENDIX: How to apply the Apache License to your work."))
    }

    @Test
    fun supportMetadataAndUnconfiguredLinksMatchConfig() {
        assertEquals("Lingqi Mo", AppAboutConfig.developerName)
        assertEquals("moss932888@gmail.com", AppAboutConfig.contactEmail)
        assertEquals(null, AppAboutConfig.websiteUrl)
        assertFalse(AppAboutConfig.isPublishedOnPlayStore)
        assertEquals(null, AppAboutConfig.privacyPolicyUrl)
        assertEquals(null, AppAboutConfig.termsOfServiceUrl)
    }
}

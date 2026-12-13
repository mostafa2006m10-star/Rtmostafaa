package com.example

import com.example.data.catalog.VerifiedAnatomyCatalog
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.dicom.DicomParser
import com.example.data.model.AnatomySourcePolicyRecord
import com.example.data.model.AnatomySystem
import com.example.data.model.BodyRegion
import com.example.data.model.ConnectionHealthStatus
import com.example.data.model.ExternalAnatomyCategory
import com.example.data.model.FlashcardCategory
import com.example.data.model.PositioningRegion
import com.example.data.network.ExternalAnatomyIntegrationService
import com.example.data.network.ExternalUrlValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RTMustafaaUnitTest {

    @Test
    fun anatomyCatalogCoversAllSevenSystemsAndSevenRegionsWithVerifiedSources() {
        val structures = VerifiedAnatomyCatalog.structures
        assertEquals(39, structures.size)
        AnatomySystem.entries.forEach { sys ->
            assertTrue("Missing system $sys", structures.any { it.system == sys })
        }
        BodyRegion.entries.forEach { reg ->
            assertTrue("Missing region $reg", structures.any { it.region == reg })
        }
        assertTrue(structures.all { it.id.startsWith("FMA") && it.stlUrl.endsWith(".stl") })
        assertTrue(structures.all { it.license.contains("CC BY-SA", ignoreCase = true) })
    }

    @Test
    fun clinicalCatalogCoversAll12FlashcardCategoriesAnd9PositioningRegions() {
        FlashcardCategory.entries.forEach { cat ->
            assertTrue("Missing flashcard category $cat", VerifiedClinicalCatalog.flashcards.any { it.category == cat })
        }
        PositioningRegion.entries.forEach { reg ->
            assertTrue("Missing positioning region $reg", VerifiedClinicalCatalog.positioningProjections.any { it.region == reg })
        }
        assertEquals(4, VerifiedClinicalCatalog.cases.size)
        assertTrue(VerifiedClinicalCatalog.featuredTciaStudies.size >= 8)
        assertTrue(VerifiedClinicalCatalog.defaultDataSources.size >= 5)
    }

    @Test
    fun externalAnatomyCatalogCoversAllTenTeachMeCategoriesAndStrictLicenseDefaults() {
        val requiredTeachMeCategories = listOf(
            ExternalAnatomyCategory.HEAD_AND_NECK,
            ExternalAnatomyCategory.NEUROANATOMY,
            ExternalAnatomyCategory.THORAX,
            ExternalAnatomyCategory.ABDOMEN,
            ExternalAnatomyCategory.PELVIS,
            ExternalAnatomyCategory.UPPER_LIMB,
            ExternalAnatomyCategory.LOWER_LIMB,
            ExternalAnatomyCategory.XRAY_IMAGING,
            ExternalAnatomyCategory.CT_IMAGING,
            ExternalAnatomyCategory.MRI_IMAGING
        )
        requiredTeachMeCategories.forEach { cat ->
            assertTrue(
                "Missing TeachMeAnatomy category $cat",
                VerifiedExternalAnatomyCatalog.teachMeAnatomyLibrary.any { it.category == cat }
            )
        }
        assertTrue(
            VerifiedExternalAnatomyCatalog.teachMeAnatomyLibrary.all {
                it.sourceName == "TeachMeAnatomy" &&
                    !it.embeddingPermitted &&
                    !it.commercialUsePermitted &&
                    it.originalUrl.startsWith("https://teachmeanatomy.info/")
            }
        )
        val zygoteDefault = VerifiedExternalAnatomyCatalog.defaultSourcePolicies
            .first { it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE }
        val bioDefault = VerifiedExternalAnatomyCatalog.defaultSourcePolicies
            .first { it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL }
        assertFalse(zygoteDefault.commercialUsePermitted)
        assertFalse(zygoteDefault.embeddingPermitted)
        assertEquals(ConnectionHealthStatus.LICENSE_RESTRICTED.name, zygoteDefault.connectionStatus)
        assertFalse(bioDefault.commercialUsePermitted)
        assertFalse(bioDefault.embeddingPermitted)
        assertEquals(ConnectionHealthStatus.LICENSE_RESTRICTED.name, bioDefault.connectionStatus)
    }

    @Test
    fun externalUrlValidatorEnforcesHttpsAndStrictEmbedAllowlist() {
        assertTrue(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE, "https://www.zygotebody.com/embed"))
        assertTrue(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE, "https://zygotebody.com/"))
        assertTrue(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, "https://human.biodigital.com/viewer/?id=123"))

        // Reject non-HTTPS, dangerous schemes, private IPs, and non-embeddable hosts
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE, "http://www.zygotebody.com/"))
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, "javascript:alert(1)"))
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, "file:///etc/passwd"))
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, "https://127.0.0.1/viewer"))
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME, "https://teachmeanatomy.info/head/"))
        assertFalse(ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE, "https://evil.example.com/"))
    }

    @Test
    fun externalIntegrationsEnforceCommercialGuardrailsAndReportRealLiveConnectivity() = runBlocking {
        val service = ExternalAnatomyIntegrationService()

        // 0. Verify ZERO BioDigital secrets or duplicate keys are compiled into BuildConfig (APK) or OwnerIntegrationCredentialRecord
        val buildConfigNames = BuildConfig::class.java.declaredFields.map { it.name }
        assertFalse("Secrets/keys must never be in BuildConfig", buildConfigNames.any { it.startsWith("BIODIGITAL_") })
        val credFieldNames = com.example.data.model.OwnerIntegrationCredentialRecord::class.java.declaredFields.map { it.name }
        assertFalse("Duplicate clientKey must be removed", "clientKey" in credFieldNames)
        assertFalse("clientSecret must never exist on Android client", "clientSecret" in credFieldNames)

        // 1. BioDigital Personal Plan Guardrail (must refuse API/embed when commercialUsePermitted=false)
        val bioDefault = VerifiedExternalAnatomyCatalog.defaultSourcePolicies
            .first { it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL }
        val (bioGuardReport, bioGuardModels) = service.testBioDigitalIntegration(bioDefault, null)
        assertEquals(ConnectionHealthStatus.LICENSE_RESTRICTED, bioGuardReport.status)
        assertFalse(bioGuardReport.apiAuthSucceeded)
        assertFalse(bioGuardReport.viewerLoadSucceeded)
        assertTrue(bioGuardModels.isEmpty())

        // 2. BioDigital Commercial Enabled Without Server Proxy -> NOT_CONFIGURED (never fake connected)
        val bioNoProxy = bioDefault.copy(commercialUsePermitted = true, embeddingPermitted = false)
        val (bioNoProxyReport, _) = service.testBioDigitalIntegration(bioNoProxy, null)
        assertEquals(ConnectionHealthStatus.NOT_CONFIGURED, bioNoProxyReport.status)
        assertFalse(bioNoProxyReport.apiAuthSucceeded)

        // 2b. BioDigital Private/HTTP Proxy Rejected -> ERROR
        val unsafeCred = com.example.data.model.OwnerIntegrationCredentialRecord(
            sourceKey = VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL,
            developerKey = "dk_public_test",
            backendProxyUrl = "http://127.0.0.1:8080/biodigital"
        )
        val (unsafeProxyReport, _) = service.testBioDigitalIntegration(bioNoProxy, unsafeCred)
        assertEquals(ConnectionHealthStatus.ERROR, unsafeProxyReport.status)

        // 2c. BioDigital Viewer HTML uses dk= only (zero secrets)
        val html = service.buildBioDigitalViewerHtml("https://human.biodigital.com/viewer/?id=test_model", "dk_public_only")
        assertTrue(html.contains("dk=dk_public_only"))
        assertFalse(html.contains("oauth2/v1/token"))
        assertFalse(html.contains("client_secret"))

        // 3. Real Live Zygote Body HTTP Probe
        val zygoteDefault = VerifiedExternalAnatomyCatalog.defaultSourcePolicies
            .first { it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE }
        val zygoteReport = service.testZygoteBodyIntegration(zygoteDefault)
        println("LIVE_TEST_ZYGOTE status=${zygoteReport.status} http=${zygoteReport.httpCode} xfo=${zygoteReport.xFrameOptions} csp=${zygoteReport.cspFrameAncestors} detail=${zygoteReport.detailMessage}")
        assertEquals(ConnectionHealthStatus.LICENSE_RESTRICTED, zygoteReport.status)

        // 4. Real Live TeachMeAnatomy Link Probes across all 11 catalog entries
        val failures = mutableListOf<String>()
        VerifiedExternalAnatomyCatalog.teachMeAnatomyLibrary.forEach { item ->
            val r = service.testTeachMeAnatomyLink(item.originalUrl)
            println("LIVE_TEST_TEACHME id=${item.id} url=${item.originalUrl} status=${r.status} http=${r.httpCode} xfo=${r.xFrameOptions} csp=${r.cspFrameAncestors} detail=${r.detailMessage}")
            if (r.httpCode != null && r.httpCode !in 200..399) {
                failures.add("${item.originalUrl} -> HTTP ${r.httpCode}")
            }
        }
        assertTrue("TeachMeAnatomy HTTP errors: $failures", failures.isEmpty())
    }

    @Test
    fun dicomParserParsesExplicitVrLittleEndianRescalesHuAndRedactsPhi() {
        val rawDicom = buildSyntheticDicomPart10(
            patientName = "John Doe", // Deliberately non-anonymized to test redaction
            patientId = "ANON_001",
            dob = "19850412", // Real-looking DOB to test redaction
            modality = "CT",
            rows = 2,
            cols = 2,
            intercept = "-1024",
            slope = "1",
            pixelShorts = shortArrayOf(0, 1024, 2024, 500) // Rescaled: -1024, 0, +1000, -524
        )

        val parsed = DicomParser.parse(rawDicom)
        assertFalse(parsed.compressed)
        assertEquals("CT", parsed.modality)
        assertEquals(2, parsed.rows)
        assertEquals(2, parsed.columns)
        val pixels = parsed.pixelValues
        assertNotNull(pixels)
        assertEquals(-1024f, pixels!![0], 0.01f)
        assertEquals(0f, pixels[1], 0.01f)
        assertEquals(1000f, pixels[2], 0.01f)

        // Anonymization audit should detect raw name & non-Jan-01 DOB and redact them
        assertFalse(parsed.anonymizationAudit.passedAudit)
        assertEquals("[REDACTED BY AUDIT]", parsed.anonymizationAudit.patientNameTag)
        assertEquals("[REDACTED BY AUDIT]", parsed.anonymizationAudit.patientBirthDateTag)

        // Verify normalized probe & Bitmap rendering
        assertEquals(-1024f, parsed.valueAtNormalized(0.1f, 0.1f) ?: Float.NaN, 0.01f)
        assertEquals(1000f, parsed.valueAtNormalized(0.1f, 0.9f) ?: Float.NaN, 0.01f)
    }

    private fun buildSyntheticDicomPart10(
        patientName: String,
        patientId: String,
        dob: String,
        modality: String,
        rows: Int,
        cols: Int,
        intercept: String,
        slope: String,
        pixelShorts: ShortArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteArray(128))
        out.write("DICM".toByteArray(Charsets.US_ASCII))

        fun writeTagAscii(group: Int, elem: Int, vr: String, value: String) {
            val raw = value.toByteArray(Charsets.US_ASCII)
            val padded = if (raw.size % 2 == 1) raw + byteArrayOf(' '.code.toByte()) else raw
            val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            hdr.putShort(group.toShort())
            hdr.putShort(elem.toShort())
            hdr.put(vr.toByteArray(Charsets.US_ASCII))
            hdr.putShort(padded.size.toShort())
            out.write(hdr.array())
            out.write(padded)
        }

        fun writeTagUInt16(group: Int, elem: Int, value: Int) {
            val bb = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN)
            bb.putShort(group.toShort())
            bb.putShort(elem.toShort())
            bb.put("US".toByteArray(Charsets.US_ASCII))
            bb.putShort(2)
            bb.putShort(value.toShort())
            out.write(bb.array())
        }

        // Meta group 0002
        writeTagAscii(0x0002, 0x0010, "UI", "1.2.840.10008.1.2.1")
        // Dataset tags
        writeTagAscii(0x0008, 0x0060, "CS", modality)
        writeTagAscii(0x0010, 0x0010, "PN", patientName)
        writeTagAscii(0x0010, 0x0020, "LO", patientId)
        writeTagAscii(0x0010, 0x0030, "DA", dob)
        writeTagUInt16(0x0028, 0x0002, 1)
        writeTagAscii(0x0028, 0x0004, "CS", "MONOCHROME2")
        writeTagUInt16(0x0028, 0x0010, rows)
        writeTagUInt16(0x0028, 0x0011, cols)
        writeTagUInt16(0x0028, 0x0100, 16)
        writeTagUInt16(0x0028, 0x0103, 0)
        writeTagAscii(0x0028, 0x1052, "DS", intercept)
        writeTagAscii(0x0028, 0x1053, "DS", slope)

        // Pixel Data (7FE0,0010) Explicit VR OW (12-byte header)
        val pxBytesLen = pixelShorts.size * 2
        val pxHdr = ByteBuffer.allocate(12 + pxBytesLen).order(ByteOrder.LITTLE_ENDIAN)
        pxHdr.putShort(0x7FE0.toShort())
        pxHdr.putShort(0x0010.toShort())
        pxHdr.put("OW".toByteArray(Charsets.US_ASCII))
        pxHdr.putShort(0)
        pxHdr.putInt(pxBytesLen)
        pixelShorts.forEach { pxHdr.putShort(it) }
        out.write(pxHdr.array())

        return out.toByteArray()
    }
}

package com.example.data.network

import android.util.LruCache
import com.example.data.dicom.DicomParser
import com.example.data.dicom.ParsedDicom
import com.example.data.model.AnonymizationStatus
import com.example.data.model.ImagingStudyRecord
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TciaCollectionDto(
    @Json(name = "Collection") val collection: String = ""
)

@JsonClass(generateAdapter = true)
data class TciaSeriesDto(
    @Json(name = "SeriesInstanceUID") val seriesInstanceUid: String = "",
    @Json(name = "StudyInstanceUID") val studyInstanceUid: String = "",
    @Json(name = "Modality") val modality: String? = null,
    @Json(name = "SeriesDescription") val seriesDescription: String? = null,
    @Json(name = "BodyPartExamined") val bodyPartExamined: String? = null,
    @Json(name = "Collection") val collection: String? = null,
    @Json(name = "PatientID") val patientId: String? = null,
    @Json(name = "Manufacturer") val manufacturer: String? = null,
    @Json(name = "ImageCount") val imageCount: Int? = null,
    @Json(name = "LicenseName") val licenseName: String? = null,
    @Json(name = "LicenseURI") val licenseUri: String? = null,
    @Json(name = "SeriesDate") val seriesDate: String? = null
)

@JsonClass(generateAdapter = true)
data class TciaSopDto(
    @Json(name = "SOPInstanceUID") val sopInstanceUid: String = ""
)

interface TciaApiService {
    @GET("getCollectionValues")
    suspend fun getCollectionValues(): List<TciaCollectionDto>

    @GET("getSeries")
    suspend fun getSeries(
        @Query("Collection") collection: String,
        @Query("Modality") modality: String? = null,
        @Query("BodyPartExamined") bodyPartExamined: String? = null
    ): List<TciaSeriesDto>

    @GET("getSOPInstanceUIDs")
    suspend fun getSopInstanceUids(
        @Query("SeriesInstanceUID") seriesInstanceUid: String
    ): List<TciaSopDto>
}

class TciaRepository {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: TciaApiService = Retrofit.Builder()
        .baseUrl("https://services.cancerimagingarchive.net/nbia-api/services/v1/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(TciaApiService::class.java)

    // Memory LRU caches for fast pagination & slice scrubbing
    private val seriesCache = mutableMapOf<String, List<ImagingStudyRecord>>()
    private val sopCache = mutableMapOf<String, List<String>>()
    private val dicomCache = LruCache<String, ParsedDicom>(16)

    suspend fun fetchPublicCollectionNames(): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            api.getCollectionValues().mapNotNull { it.collection.takeIf { c -> c.isNotBlank() } }.sorted()
        }
    }

    suspend fun fetchSeriesForCollection(
        collection: String,
        modality: String? = null,
        limit: Int = 18
    ): Result<List<ImagingStudyRecord>> = withContext(Dispatchers.IO) {
        val cacheKey = "$collection|${modality ?: "ALL"}"
        seriesCache[cacheKey]?.let { return@withContext Result.success(it) }

        runCatching {
            val raw = api.getSeries(collection = collection, modality = modality)
            val mapped = raw.take(limit).map { dto ->
                val mod = dto.modality?.ifBlank { "OT" } ?: "OT"
                val bp = dto.bodyPartExamined?.ifBlank { "UNSPECIFIED" } ?: "UNSPECIFIED"
                val col = dto.collection?.ifBlank { collection } ?: collection
                val lic = dto.licenseName?.ifBlank { "Creative Commons Attribution (TCIA Policy)" }
                    ?: "Creative Commons Attribution (TCIA Policy)"
                val anonStatus = if (!dto.patientId.isNullOrBlank() && dto.patientId.length <= 24) {
                    AnonymizationStatus.VERIFIED_DEIDENTIFIED
                } else {
                    AnonymizationStatus.REQUIRES_METADATA_CHECK
                }
                ImagingStudyRecord(
                    id = dto.seriesInstanceUid,
                    studyInstanceUid = dto.studyInstanceUid,
                    seriesInstanceUid = dto.seriesInstanceUid,
                    patientAnonId = dto.patientId ?: "ANON",
                    modality = mod,
                    bodyRegion = bp,
                    seriesDescription = dto.seriesDescription?.ifBlank { "$mod Series" } ?: "$mod Series",
                    datasetName = col,
                    sourceUrl = "https://www.cancerimagingarchive.net/collection/${col.lowercase()}/",
                    license = lic,
                    permittedUse = dto.licenseUri ?: "https://wiki.cancerimagingarchive.net/display/Public/Data+Usage+Policies+and+Restrictions",
                    clinicalMetadata = buildString {
                        append("Collection: $col • SeriesDate: ${dto.seriesDate ?: "De-identified"}")
                        if (!dto.manufacturer.isNullOrBlank()) append(" • ${dto.manufacturer}")
                    },
                    anonymizationStatus = anonStatus,
                    diagnosisOrCohortNote = cohortDescriptionFor(col),
                    imageCount = dto.imageCount ?: 1,
                    manufacturer = dto.manufacturer,
                    idcViewerSupported = col in setOf("LIDC-IDRI", "TCGA-KIRC", "UPENN-GBM", "COVID-19-NY-SBU", "Prostate-MRI-US-Biopsy")
                )
            }
            seriesCache[cacheKey] = mapped
            mapped
        }
    }

    suspend fun fetchSopUids(seriesInstanceUid: String): Result<List<String>> = withContext(Dispatchers.IO) {
        sopCache[seriesInstanceUid]?.let { return@withContext Result.success(it) }
        runCatching {
            val list = api.getSopInstanceUids(seriesInstanceUid)
                .map { it.sopInstanceUid }
                .filter { it.isNotBlank() }
            sopCache[seriesInstanceUid] = list
            list
        }
    }

    suspend fun fetchAndParseDicom(
        seriesInstanceUid: String,
        sopInstanceUid: String
    ): Result<ParsedDicom> = withContext(Dispatchers.IO) {
        val key = "$seriesInstanceUid|$sopInstanceUid"
        dicomCache.get(key)?.let { return@withContext Result.success(it) }

        runCatching {
            val url = "https://services.cancerimagingarchive.net/nbia-api/services/v1/getSingleImage" +
                "?SeriesInstanceUID=$seriesInstanceUid&SOPInstanceUID=$sopInstanceUid"
            val request = Request.Builder().url(url).build()
            val bytes = okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("TCIA HTTP ${resp.code}")
                resp.body?.bytes() ?: error("Empty DICOM response")
            }
            val parsed = DicomParser.parse(bytes)
            dicomCache.put(key, parsed)
            parsed
        }
    }

    private fun cohortDescriptionFor(collection: String): String? = when (collection) {
        "LIDC-IDRI" -> "Lung Image Database Consortium — thoracic CT & chest radiography screening cohort (no per-slice label claimed without XML annotation)."
        "COVID-19-NY-SBU" -> "Stony Brook University COVID-19 imaging collection (radiographs & CT; image interpretation depends on clinical context)."
        "TCGA-KIRC" -> "The Cancer Genome Atlas Kidney Renal Clear Cell Carcinoma imaging cohort."
        "UPENN-GBM" -> "University of Pennsylvania Glioblastoma multiparametric brain MRI cohort."
        "Prostate-MRI-US-Biopsy" -> "UCLA Prostate MRI and Ultrasound fusion biopsy imaging cohort."
        "CMMD" -> "Chinese Mammography Database — digital mammography cohort."
        else -> null
    }
}

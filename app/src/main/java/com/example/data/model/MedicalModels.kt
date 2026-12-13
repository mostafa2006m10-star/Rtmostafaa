package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AnatomySystem(val titleEn: String, val titleAr: String) {
    SKELETON("Skeleton", "الجهاز الهيكلي"),
    MUSCLES("Muscles", "الجهاز العضلي"),
    ORGANS("Organs", "الأعضاء الداخلية"),
    NERVOUS("Nervous System", "الجهاز العصبي"),
    CARDIOVASCULAR("Cardiovascular", "الجهاز القلبي الوعائي"),
    RESPIRATORY("Respiratory", "الجهاز التنفسي"),
    DIGESTIVE("Digestive", "الجهاز الهضمي")
}

enum class BodyRegion(val titleEn: String, val titleAr: String) {
    HEAD_NECK("Head & Neck", "الرأس والعنق"),
    BRAIN_NEURO("Brain & Neuroanatomy", "الدماغ والأعصاب"),
    THORAX("Thorax", "الصدر"),
    ABDOMEN("Abdomen", "البطن"),
    PELVIS("Pelvis", "الحوض"),
    UPPER_LIMB("Upper Limb", "الطرف العلوي"),
    LOWER_LIMB("Lower Limb", "الطرف السفلي")
}

data class AnatomyStructure(
    val id: String, // FMA ID matching BodyParts3D STL filename
    val nameEn: String,
    val nameAr: String?,
    val system: AnatomySystem,
    val region: BodyRegion,
    val locationEn: String,
    val locationAr: String,
    val relatedStructures: List<String>,
    val imagingModalities: List<String>,
    val xrayAppearanceEn: String,
    val xrayAppearanceAr: String,
    val ctAppearanceEn: String,
    val ctAppearanceAr: String,
    val mriAppearanceEn: String,
    val mriAppearanceAr: String,
    val linkedTciaCollection: String,
    val linkedBodyPartFilter: String,
    val stlUrl: String,
    val colorHex: String,
    val version: String = "BodyParts3D v4.0",
    val sourceUrl: String = "https://dbarchive.biosciencedbc.jp/en/bodyparts3d/",
    val license: String = "CC BY-SA 2.1 Japan",
    val attribution: String = "BodyParts3D, Copyright 2008 Life Science Integrated Database Center (DBCLS)"
)

enum class ModalityType(val code: String, val labelEn: String, val labelAr: String) {
    CR("CR", "CR X-Ray", "أشعة سينية (CR)"),
    DX("DX", "Digital X-Ray", "أشعة رقمية (DX)"),
    CT("CT", "CT Scan", "تصوير مقطعي (CT)"),
    MR("MR", "MRI", "رنين مغناطيسي (MRI)"),
    MG("MG", "Mammography", "تصوير الثدي (MG)"),
    US("US", "Ultrasound", "موجات فوق صوتية (US)")
}

enum class AnonymizationStatus {
    VERIFIED_DEIDENTIFIED,
    REQUIRES_METADATA_CHECK
}

data class ImagingStudyRecord(
    val id: String,
    val studyInstanceUid: String,
    val seriesInstanceUid: String,
    val patientAnonId: String,
    val modality: String,
    val bodyRegion: String,
    val seriesDescription: String,
    val datasetName: String,
    val sourceUrl: String,
    val license: String,
    val permittedUse: String,
    val clinicalMetadata: String,
    val anonymizationStatus: AnonymizationStatus,
    val diagnosisOrCohortNote: String?,
    val imageCount: Int,
    val defaultSopInstanceUid: String? = null,
    val manufacturer: String? = null,
    val idcViewerSupported: Boolean = true
)

data class AnonymizationAudit(
    val patientNameTag: String,
    val patientIdTag: String,
    val patientBirthDateTag: String,
    val patientIdentityRemoved: String,
    val deidentificationMethod: String,
    val passedAudit: Boolean
)

enum class CaseDifficulty { BEGINNER, INTERMEDIATE, ADVANCED }

data class RadiologyCase(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val modality: String,
    val anatomicalRegionEn: String,
    val anatomicalRegionAr: String,
    val difficulty: CaseDifficulty,
    val clinicalInfoEn: String,
    val clinicalInfoAr: String,
    val questionEn: String,
    val questionAr: String,
    val optionsEn: List<String>,
    val optionsAr: List<String>,
    val correctIndex: Int,
    val hintsEn: List<String>,
    val hintsAr: List<String>,
    val findingsEn: String,
    val findingsAr: String,
    val explanationEn: String,
    val explanationAr: String,
    val sourceCitation: String,
    val originalSourceUrl: String,
    val licenseAndReuse: String,
    val confirmedDiagnosisAvailable: Boolean,
    val tciaStudyUid: String,
    val tciaSeriesUid: String,
    val tciaSopUid: String
)

enum class FlashcardCategory(val titleEn: String, val titleAr: String) {
    RADIOGRAPHIC_ANATOMY("Radiographic Anatomy", "التشريح الشعاعي"),
    XRAY_POSITIONING("X-ray Positioning", "أوضاع التصوير السيني"),
    CHEST_RADIOGRAPHY("Chest Radiography", "أشعة الصدر"),
    SKELETAL_RADIOGRAPHY("Skeletal Radiography", "أشعة الهيكل العظمي"),
    CT_ANATOMY("CT Anatomy", "التشريح المقطعي"),
    CT_PROTOCOLS("CT Protocols", "بروتوكولات CT"),
    MRI_BASICS("MRI Basics", "أساسيات الرنين"),
    MRI_ANATOMY("MRI Anatomy", "التشريح بالرنين"),
    RADIATION_PROTECTION("Radiation Protection", "الوقاية الإشعاعية"),
    IMAGING_PHYSICS("Imaging Physics", "فيزياء التصوير"),
    CONTRAST_MEDIA("Contrast Media", "الصبغات الطبية"),
    RADIOLOGICAL_PATHOLOGY("Radiological Pathology", "الباثولوجيا الشعاعية")
}

data class FlashcardItem(
    val id: String,
    val category: FlashcardCategory,
    val difficulty: CaseDifficulty,
    val termEn: String,
    val termAr: String,
    val questionEn: String,
    val questionAr: String,
    val answerEn: String,
    val answerAr: String,
    val explanationEn: String,
    val explanationAr: String,
    val sourceReference: String,
    val isSourceDerived: Boolean
)

enum class PositioningRegion(val titleEn: String, val titleAr: String) {
    CHEST("Chest", "الصدر"),
    ABDOMEN("Abdomen", "البطن"),
    SKULL("Skull", "الجمجمة"),
    SPINE("Spine", "العمود الفقري"),
    UPPER_LIMB("Upper Limb", "الطرف العلوي"),
    LOWER_LIMB("Lower Limb", "الطرف السفلي"),
    PELVIS("Pelvis", "الحوض"),
    HIP("Hip", "الورك"),
    SPECIAL("Special Projections", "أوضاع خاصة")
}

data class PositioningProjection(
    val id: String,
    val region: PositioningRegion,
    val nameEn: String,
    val nameAr: String,
    val patientPositionEn: String,
    val patientPositionAr: String,
    val partPositionEn: String,
    val partPositionAr: String,
    val centralRayEn: String,
    val centralRayAr: String,
    val sid: String,
    val collimationEn: String,
    val collimationAr: String,
    val imageReceptor: String,
    val anatomyDemonstratedEn: String,
    val anatomyDemonstratedAr: String,
    val evaluationCriteriaEn: String,
    val evaluationCriteriaAr: String,
    val commonErrorsEn: String,
    val commonErrorsAr: String,
    val referenceCitation: String,
    val linkedTciaSeriesUid: String? = null,
    val linkedTciaSopUid: String? = null
)

data class CtWindowPreset(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val width: Float,
    val level: Float,
    val clinicalNoteEn: String,
    val clinicalNoteAr: String
)

data class CtProtocolGuide(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val planeEn: String,
    val planeAr: String,
    val contrastPhaseEn: String,
    val contrastPhaseAr: String,
    val huSummaryEn: String,
    val huSummaryAr: String,
    val protocolDetailsEn: String,
    val protocolDetailsAr: String,
    val tciaStudyUid: String,
    val tciaSeriesUid: String,
    val tciaSopUid: String,
    val sourceCitation: String
)

data class MriSequenceGuide(
    val id: String,
    val sequenceName: String,
    val titleEn: String,
    val titleAr: String,
    val csfSignalEn: String,
    val csfSignalAr: String,
    val fatSignalEn: String,
    val fatSignalAr: String,
    val clinicalRoleEn: String,
    val clinicalRoleAr: String,
    val tciaStudyUid: String,
    val tciaSeriesUid: String,
    val tciaSopUid: String,
    val sourceCitation: String
)

// Firestore-persisted models (strict @Keep, @IgnoreExtraProperties, @DocumentId, default values)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "student",
    val preferredLanguage: String = "ar",
    val completedLessonsCount: Long = 0L,
    val casesSolvedCount: Long = 0L,
    val casesCorrectCount: Long = 0L,
    val flashcardsReviewedCount: Long = 0L,
    val streakDays: Long = 1L,
    val achievements: List<String> = emptyList(),
    val recentLessons: List<String> = emptyList(),
    val recentCases: List<String> = emptyList(),
    val bookmarkedIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CaseAttemptRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caseId: String = "",
    val selectedIndex: Long = 0L,
    val correct: Boolean = false,
    val hintsUsed: Long = 0L,
    val responseTimeSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FlashcardProgressRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cardId: String = "",
    val confidence: String = "review",
    val saved: Boolean = false,
    val reviewCount: Long = 0L,
    val nextReviewEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DataSourceRegistryEntry(
    @DocumentId val id: String = "",
    val sourceTitle: String = "",
    val provider: String = "",
    val originalUrl: String = "",
    val datasetIdentifier: String = "",
    val license: String = "",
    val attributionText: String = "",
    val commercialUseAllowed: Boolean = false,
    val accessMethod: String = "",
    val lastVerifiedDate: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomResourceRecord(
    @DocumentId val id: String = "",
    val resourceType: String = "lesson",
    val titleEn: String = "",
    val titleAr: String = "",
    val bodyEn: String = "",
    val bodyAr: String = "",
    val modality: String = "CT",
    val bodyRegion: String = "Thorax",
    val sourceUrl: String = "",
    val license: String = "",
    val attribution: String = "",
    val accessTier: String = "free",
    val published: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ErrorReportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetId: String = "",
    val targetType: String = "",
    val description: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tier: String = "free",
    val status: String = "active",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- External Anatomy Education Integrations (Zygote Body, BioDigital Human, TeachMeAnatomy) ---

enum class ExternalAnatomyCategory(val titleEn: String, val titleAr: String) {
    THREED_ATLAS("3D Interactive Anatomy", "أطلس التشريح ثلاثي الأبعاد"),
    HEAD_AND_NECK("Head and Neck", "الرأس والعنق"),
    NEUROANATOMY("Neuroanatomy", "التشريح العصبي"),
    THORAX("Thorax", "الصدر"),
    ABDOMEN("Abdomen", "البطن"),
    PELVIS("Pelvis", "الحوض"),
    UPPER_LIMB("Upper Limb", "الطرف العلوي"),
    LOWER_LIMB("Lower Limb", "الطرف السفلي"),
    XRAY_IMAGING("X-ray Imaging", "التصوير بالأشعة السينية"),
    CT_IMAGING("CT Imaging", "التصوير المقطعي (CT)"),
    MRI_IMAGING("MRI Imaging", "التصوير بالرنين (MRI)")
}

enum class ConnectionHealthStatus(val labelEn: String, val labelAr: String) {
    NOT_CONFIGURED("Not Configured", "غير مُعدّ بعد"),
    LICENSE_RESTRICTED("License Restricted (No Commercial Embed)", "مقيّد بالترخيص (يتطلب ترخيصاً تجارياً)"),
    VERIFIED_REACHABLE("Source Reachable (Link-Only)", "المصدر متاح (رابط خارجي فقط)"),
    AUTHORIZED_EMBED_READY("Authorized Embed Ready", "التضمين المصرح به جاهز"),
    EMBED_BLOCKED("Remote Frame Headers Block Embed", "رؤوس الأمان تمنع التضمين"),
    API_AUTH_PENDING_VIEWER("API Auth OK • Test 3D Viewer Next", "تم توثيق الـ API • اختبر تحميل العارض ثلاثي الأبعاد"),
    API_AUTH_SUCCESS("Connected (API + 3D Viewer Verified)", "متصل (تم التحقق من الـ API والعارض ثلاثي الأبعاد)"),
    API_AUTH_FAILED("API Authentication Failed", "فشل التحقق من الـ API"),
    VIEWER_LOAD_FAILED("3D Viewer Load Failed", "فشل تحميل العارض ثلاثي الأبعاد"),
    ERROR("Connection Error", "خطأ في الاتصال")
}

data class ExternalAnatomyResource(
    val id: String,
    val sourceKey: String, // "zygote_body" | "biodigital_human" | "teachmeanatomy"
    val sourceName: String,
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String,
    val originalUrl: String,
    val category: ExternalAnatomyCategory,
    val licenseStatusEn: String,
    val licenseStatusAr: String,
    val embeddingPermitted: Boolean,
    val commercialUsePermitted: Boolean,
    val embedUrl: String? = null,
    val supportsViewerApi: Boolean = false,
    val policyNoteEn: String = "",
    val policyNoteAr: String = ""
)

data class BioDigitalModelItem(
    val contentId: String,
    val title: String,
    val viewerUrl: String,
    val thumbnailUrl: String? = null
)

data class ConnectionTestReport(
    val sourceKey: String,
    val sourceName: String,
    val status: ConnectionHealthStatus,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val xFrameOptions: String? = null,
    val cspFrameAncestors: String? = null,
    val detailMessage: String,
    val testedAtUtc: String,
    val apiAuthSucceeded: Boolean = false,
    val viewerLoadSucceeded: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class AnatomySourcePolicyRecord(
    @DocumentId val id: String = "",
    val sourceKey: String = "",
    val sourceName: String = "",
    val provider: String = "",
    val originalUrl: String = "",
    val resourceCategory: String = "",
    val licenseStatus: String = "",
    val embeddingPermitted: Boolean = false,
    val commercialUsePermitted: Boolean = false,
    val embedUrl: String = "",
    val accessTier: String = "free",
    val connectionStatus: String = ConnectionHealthStatus.LICENSE_RESTRICTED.name,
    val connectionDetail: String = "",
    val lastVerifiedAt: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OwnerIntegrationCredentialRecord(
    @DocumentId val id: String = "",
    val sourceKey: String = "",
    val developerKey: String = "", // Public domain-restricted Viewer API key (dk) only
    val backendProxyUrl: String = "", // Server-side Content API proxy URL (holds Developer Secret server-side)
    val biodigitalModelId: String = "",
    val apiAuthVerified: Boolean = false,
    val viewerLoadVerified: Boolean = false,
    val lastTestStatus: String = ConnectionHealthStatus.NOT_CONFIGURED.name,
    val lastTestHttpCode: Long = 0L,
    val lastTestDetail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

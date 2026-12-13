package com.example.data.catalog

import com.example.data.model.AnatomySourcePolicyRecord
import com.example.data.model.ConnectionHealthStatus
import com.example.data.model.ExternalAnatomyCategory
import com.example.data.model.ExternalAnatomyResource
import com.example.data.model.OwnerIntegrationCredentialRecord

object VerifiedExternalAnatomyCatalog {

    const val SOURCE_KEY_ZYGOTE = "zygote_body"
    const val SOURCE_KEY_BIODIGITAL = "biodigital_human"
    const val SOURCE_KEY_TEACHME = "teachmeanatomy"

    val defaultSourcePolicies: List<AnatomySourcePolicyRecord> = listOf(
        AnatomySourcePolicyRecord(
            id = SOURCE_KEY_ZYGOTE,
            sourceKey = SOURCE_KEY_ZYGOTE,
            sourceName = "Zygote Body",
            provider = "Zygote Media Group, Inc.",
            originalUrl = "https://www.zygotebody.com/",
            resourceCategory = "3D Interactive Human Anatomy",
            licenseStatus = "Proprietary / Standard free embed restricted to personal non-commercial viewing; ZygoteBody Professional or API license required for commercial use",
            embeddingPermitted = false,
            commercialUsePermitted = false,
            embedUrl = "",
            accessTier = "free",
            connectionStatus = ConnectionHealthStatus.LICENSE_RESTRICTED.name,
            connectionDetail = "Commercial embedding permission not yet verified by platform owner. Displays Open Original Source link safely.",
            lastVerifiedAt = "2026-12-13",
            published = true
        ),
        AnatomySourcePolicyRecord(
            id = SOURCE_KEY_BIODIGITAL,
            sourceKey = SOURCE_KEY_BIODIGITAL,
            sourceName = "BioDigital Human",
            provider = "BioDigital, Inc.",
            originalUrl = "https://human.biodigital.com/",
            resourceCategory = "3D Anatomy & Clinical Viewer/Content API",
            licenseStatus = "Commercial / School license required for Viewer API & Content API; Personal plan does not permit commercial embedding",
            embeddingPermitted = false,
            commercialUsePermitted = false,
            embedUrl = "",
            accessTier = "pro",
            connectionStatus = ConnectionHealthStatus.LICENSE_RESTRICTED.name,
            connectionDetail = "Refusing personal-plan embed. Requires Commercial/School license, server-side Content API proxy (Developer Secret stays server-side), and real 3D Viewer verification.",
            lastVerifiedAt = "2026-12-13",
            published = true
        ),
        AnatomySourcePolicyRecord(
            id = SOURCE_KEY_TEACHME,
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            provider = "TeachMeSeries Limited",
            originalUrl = "https://teachmeanatomy.info/",
            resourceCategory = "Categorized Anatomy & Imaging Reference",
            licenseStatus = "Copyrighted Educational Reference — No commercial reuse, scraping, or unauthorized iframe embedding without Institutional License",
            embeddingPermitted = false,
            commercialUsePermitted = false,
            embedUrl = "",
            accessTier = "free",
            connectionStatus = ConnectionHealthStatus.VERIFIED_REACHABLE.name,
            connectionDetail = "Authorized external reference links only (no scraping or unauthorized embedding).",
            lastVerifiedAt = "2026-12-13",
            published = true
        )
    )

    val defaultOwnerIntegrations: List<OwnerIntegrationCredentialRecord> = listOf(
        OwnerIntegrationCredentialRecord(
            id = SOURCE_KEY_ZYGOTE,
            sourceKey = SOURCE_KEY_ZYGOTE,
            developerKey = "",
            backendProxyUrl = "",
            biodigitalModelId = "",
            apiAuthVerified = false,
            viewerLoadVerified = false,
            lastTestStatus = ConnectionHealthStatus.LICENSE_RESTRICTED.name,
            lastTestHttpCode = 0L,
            lastTestDetail = "Awaiting commercial embedding verification before enabling in-app embed."
        ),
        OwnerIntegrationCredentialRecord(
            id = SOURCE_KEY_BIODIGITAL,
            sourceKey = SOURCE_KEY_BIODIGITAL,
            developerKey = "",
            backendProxyUrl = "",
            biodigitalModelId = "",
            apiAuthVerified = false,
            viewerLoadVerified = false,
            lastTestStatus = ConnectionHealthStatus.NOT_CONFIGURED.name,
            lastTestHttpCode = 0L,
            lastTestDetail = "Server-side Content API proxy URL and Developer Key (dk) not configured. Developer Secret must remain server-side only."
        ),
        OwnerIntegrationCredentialRecord(
            id = SOURCE_KEY_TEACHME,
            sourceKey = SOURCE_KEY_TEACHME,
            developerKey = "",
            backendProxyUrl = "",
            biodigitalModelId = "",
            apiAuthVerified = false,
            viewerLoadVerified = false,
            lastTestStatus = ConnectionHealthStatus.VERIFIED_REACHABLE.name,
            lastTestHttpCode = 0L,
            lastTestDetail = "Link-only reference library active."
        )
    )

    val platformResources: List<ExternalAnatomyResource> = listOf(
        ExternalAnatomyResource(
            id = "ext_zygote_body",
            sourceKey = SOURCE_KEY_ZYGOTE,
            sourceName = "Zygote Body",
            titleEn = "Zygote Body — Interactive 3D Human Anatomy Atlas",
            titleAr = "Zygote Body — أطلس التشريح البشري ثلاثي الأبعاد",
            descriptionEn = "Official Zygote 3D anatomical viewer. Embedded in-app only after owner verification of commercial embedding rights.",
            descriptionAr = "عارض التشريح التفاعلي من Zygote. يتم التضمين داخل المنصة فقط بعد التحقق من تصريح التضمين التجاري.",
            originalUrl = "https://www.zygotebody.com/",
            category = ExternalAnatomyCategory.THREED_ATLAS,
            licenseStatusEn = "Free standard viewer is non-commercial; Commercial embed/API requires ZygoteBody Professional or Zygote commercial license",
            licenseStatusAr = "الاستخدام القياسي غير تجاري؛ التضمين التجاري يتطلب ترخيص ZygoteBody Professional أو اتفاقية API تجارية",
            embeddingPermitted = false,
            commercialUsePermitted = false,
            embedUrl = null,
            supportsViewerApi = false,
            policyNoteEn = "Verify commercial embedding permissions in Owner Dashboard before activating embedded frame.",
            policyNoteAr = "تحقق من صلاحيات التضمين التجاري في لوحة المالك قبل تفعيل العارض المدمج."
        ),
        ExternalAnatomyResource(
            id = "ext_biodigital_human",
            sourceKey = SOURCE_KEY_BIODIGITAL,
            sourceName = "BioDigital Human",
            titleEn = "BioDigital Human — 3D Viewer API & Content API Platform",
            titleAr = "BioDigital Human — منصة التشريح التفاعلي وواجهات API",
            descriptionEn = "Integrates BioDigital HumanAPI Viewer and Content API v2.0 (OAuth 2.0) when a verified Commercial or School developer license is configured.",
            descriptionAr = "تكامل مع واجهة Viewer API وContent API v2.0 من BioDigital عند توفر ترخيص تجاري أو مؤسسي معتمد.",
            originalUrl = "https://human.biodigital.com/",
            category = ExternalAnatomyCategory.THREED_ATLAS,
            licenseStatusEn = "Developer Portal (https://developer.biodigital.com/) — Commercial/School plan required; Personal plan does NOT permit commercial embedding",
            licenseStatusAr = "بوابة المطورين (developer.biodigital.com) — يتطلب خطة تجارية/مدرسية؛ الخطة الشخصية لا تسمح بالتضمين التجاري",
            embeddingPermitted = false,
            commercialUsePermitted = false,
            embedUrl = null,
            supportsViewerApi = true,
            policyNoteEn = "Requires Commercial/School Developer Key (dk) and OAuth2 Client Credentials; blocked on Personal plan.",
            policyNoteAr = "يتطلب مفتاح مطور (dk) وبيانات OAuth2 لخطة تجارية أو مؤسسية؛ محظور على الخطة الشخصية."
        )
    )

    // Authentic categorized external reference library for TeachMeAnatomy (All 10 requested categories)
    val teachMeAnatomyLibrary: List<ExternalAnatomyResource> = listOf(
        ExternalAnatomyResource(
            id = "tma_head",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Head Anatomy — Skull, Cranial Fossae & Facial Structures",
            titleAr = "تشريح الرأس — الجمجمة والحفر القحفية وبنى الوجه",
            descriptionEn = "Peer-reviewed regional anatomy covering calvaria, cranial base, paranasal sinuses, orbit, and facial compartments.",
            descriptionAr = "مرجع تشريحي محكّم يغطي الجمجمة وقاعدة القحف والجيوب الأنفية والحجاج.",
            originalUrl = "https://teachmeanatomy.info/head/",
            category = ExternalAnatomyCategory.HEAD_AND_NECK,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Personal educational reference; no scraping or commercial embed without Institutional License",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — مرجع تعليمي خارجي؛ يمنع النسخ أو التضمين التجاري دون ترخيص مؤسسي",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_neck",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Neck Anatomy — Triangles, Fascia, Larynx & Thyroid",
            titleAr = "تشريح العنق — المثلثات العنقية واللفافات والحنجرة",
            descriptionEn = "Detailed regional reference on cervical triangles, deep neck spaces, carotid sheath, pharynx, and larynx.",
            descriptionAr = "مرجع تفصيلي لمثلثات العنق واللفافات العميقة والغمد السباتي والبلعوم والحنجرة.",
            originalUrl = "https://teachmeanatomy.info/neck/",
            category = ExternalAnatomyCategory.HEAD_AND_NECK,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Personal educational reference; Institutional License required for embed/commercial use",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — مرجع خارجي؛ يتطلب ترخيصاً مؤسسياً للتضمين أو الاستخدام التجاري",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_neuro",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Neuroanatomy — Brain, Brainstem, Meninges & Circle of Willis",
            titleAr = "التشريح العصبي — الدماغ وجذع الدماغ والسحايا ودائرة ويليس",
            descriptionEn = "Comprehensive CNS reference covering cerebral lobes, ventricles, dural venous sinuses, brainstem, and spinal cord tracts.",
            descriptionAr = "مرجع شامل للجهاز العصبي المركزي يشمل فصوص الدماغ والبطينات والجيوب الوريدية السحائية وجذع الدماغ.",
            originalUrl = "https://teachmeanatomy.info/neuroanatomy/",
            category = ExternalAnatomyCategory.NEUROANATOMY,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no redistribution or unauthorized framing",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي فقط؛ يمنع التضمين أو إعادة التوزيع",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_thorax",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Thorax — Thoracic Wall, Mediastinum, Pleura, Lungs & Heart",
            titleAr = "الصدر — جدار الصدر والمنصف والجنبة والرئتان والقلب",
            descriptionEn = "Essential thoracic anatomy reference correlating mediastinal compartments, great vessels, and bronchopulmonary segments.",
            descriptionAr = "مرجع تشريح الصدر لربط حجرات المنصف والأوعية الكبرى والقطع القصبية الرئوية بالتصوير الإشعاعي.",
            originalUrl = "https://teachmeanatomy.info/thorax/",
            category = ExternalAnatomyCategory.THORAX,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no commercial use without license",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ لا يسمح بالاستخدام التجاري دون ترخيص",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_abdomen",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Abdomen — Peritoneum, GI Viscera & Retroperitoneal Organs",
            titleAr = "البطن — الصفاق وأحشاء الجهاز الهضمي وخلف الصفاق",
            descriptionEn = "Regional abdominal anatomy detailing peritoneal reflections, hepatobiliary system, kidneys, adrenals, and aorta/IVC.",
            descriptionAr = "تشريح البطن شامل للانعكاسات الصفاقية والكبد والمرارة والكليتين والأبهر البطني.",
            originalUrl = "https://teachmeanatomy.info/abdomen/",
            category = ExternalAnatomyCategory.ABDOMEN,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no commercial use without license",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ لا يسمح بالاستخدام التجاري دون ترخيص",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_pelvis",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Pelvis — Bony Pelvis, Pelvic Floor, Viscera & Perineum",
            titleAr = "الحوض — العظام الحوضية وقاع الحوض والأحشاء والعجان",
            descriptionEn = "Covers bony pelvic landmarks, sacroiliac/pubic joints, bladder, reproductive viscera, and pelvic neurovasculature.",
            descriptionAr = "يغطي المعالم العظمية للحوض والمفاصل العجزية الحرقفية والمثانة وأعضاء الحوض.",
            originalUrl = "https://teachmeanatomy.info/pelvis/",
            category = ExternalAnatomyCategory.PELVIS,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no commercial use without license",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ لا يسمح بالاستخدام التجاري دون ترخيص",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_upper_limb",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Upper Limb — Shoulder, Arm, Forearm, Wrist & Hand",
            titleAr = "الطرف العلوي — الكتف والعضد والساعد والرسغ واليد",
            descriptionEn = "Detailed musculoskeletal and neurovascular guide to clavicle, scapula, humerus, elbow, carpal bones, and brachial plexus.",
            descriptionAr = "مرجع شامل لعظام ومفاصل وضفيرة العضد والأوعية الدموية في الطرف العلوي.",
            originalUrl = "https://teachmeanatomy.info/upper-limb/",
            category = ExternalAnatomyCategory.UPPER_LIMB,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no commercial use without license",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ لا يسمح بالاستخدام التجاري دون ترخيص",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_lower_limb",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "Lower Limb — Hip, Thigh, Knee, Leg, Ankle & Foot",
            titleAr = "الطرف السفلي — الورك والفخذ والركبة والساق والكاحل والقدم",
            descriptionEn = "Regional musculoskeletal guide spanning femoral neck, hip capsule, knee menisci/ligaments, ankle mortise, and foot arches.",
            descriptionAr = "مرجع الطرف السفلي يشمل الورك وعنق الفخذ والركبة ومفصل الكاحل وعظام القدم.",
            originalUrl = "https://teachmeanatomy.info/lower-limb/",
            category = ExternalAnatomyCategory.LOWER_LIMB,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no commercial use without license",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ لا يسمح بالاستخدام التجاري دون ترخيص",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_xray",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "X-ray Imaging — Plain Film Radiography Principles & Densities",
            titleAr = "التصوير بالأشعة السينية — مبادئ الأشعة البسيطة والكثافات",
            descriptionEn = "Foundational guide on ionizing beam attenuation, radiolucent vs radiopaque tissues, projection geometry, and clinical uses.",
            descriptionAr = "مقدمة تعليمية لفيزياء الأشعة السينية وتباين الكثافات (الأبيض والأكثر شفافية) والاستخدامات السريرية.",
            originalUrl = "https://teachmeanatomy.info/the-basics/imaging/x-ray/",
            category = ExternalAnatomyCategory.XRAY_IMAGING,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no scraping or commercial embed",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ يمنع النسخ أو التضمين التجاري",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_ct",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "CT Imaging — Cross-Sectional Principles & Hounsfield Scale",
            titleAr = "التصوير المقطعي (CT) — المقاطع المحورية ومقياس هاونسفيلد",
            descriptionEn = "Explains rotational X-ray acquisition, Hounsfield Unit attenuation, windowing, and IV contrast indications.",
            descriptionAr = "يشرح أساسيات التصوير المقطعي المحوسب ووحدات هاونسفيلد وضبط النوافذ والصبغة الوريدية.",
            originalUrl = "https://teachmeanatomy.info/the-basics/imaging/computed-tomography-ct-scans/",
            category = ExternalAnatomyCategory.CT_IMAGING,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no scraping or commercial embed",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ يمنع النسخ أو التضمين التجاري",
            embeddingPermitted = false,
            commercialUsePermitted = false
        ),
        ExternalAnatomyResource(
            id = "tma_mri",
            sourceKey = SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            titleEn = "MRI Imaging — Magnetic Fields, T1/T2 Weighting & Soft Tissue",
            titleAr = "التصوير بالرنين المغناطيسي (MRI) — أوزان T1/T2 والأنسجة الرخوة",
            descriptionEn = "Introduces proton relaxation, T1 vs T2 signal appearances, fat/fluid contrast, and safety contraindications.",
            descriptionAr = "يقدم مبادئ الرنين المغناطيسي والفرق بين إشارات T1 وT2 وتباين الأنسجة الرخوة والسلامة.",
            originalUrl = "https://teachmeanatomy.info/the-basics/imaging/magnetic-resonance-imaging-mri/",
            category = ExternalAnatomyCategory.MRI_IMAGING,
            licenseStatusEn = "Copyright © TeachMeSeries Ltd — Link-only external reference; no scraping or commercial embed",
            licenseStatusAr = "محمي بحقوق النشر © TeachMeSeries Ltd — رابط مرجعي خارجي؛ يمنع النسخ أو التضمين التجاري",
            embeddingPermitted = false,
            commercialUsePermitted = false
        )
    )
}

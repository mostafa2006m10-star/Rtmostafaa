package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.data.firebase.GoogleSignInButton
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(
    strings: AppStrings,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val uiScope = rememberCoroutineScope()
    var authError by remember { mutableStateOf<String?>(null) }
    var hasAutoAttempted by rememberSaveable { mutableStateOf(false) }
    var pickerCancelledHint by rememberSaveable { mutableStateOf(false) }
    var autoLaunchingPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!hasAutoAttempted) {
            hasAutoAttempted = true
            autoLaunchingPicker = true
            // Yield briefly so the host Window is attached, try silent auto-sign-in first,
            // then open the Google account chooser directly if no authorized session is cached.
            delay(150L)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    autoLaunchingPicker = false
                    authError = null
                    pickerCancelledHint = false
                    onAuthSuccess()
                },
                onUnauthenticated = {
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            autoLaunchingPicker = false
                            authError = null
                            pickerCancelledHint = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            autoLaunchingPicker = false
                            authError = msg
                        },
                        scope = uiScope,
                        onAuthCancelled = {
                            autoLaunchingPicker = false
                            pickerCancelledHint = true
                        }
                    )
                },
                scope = uiScope
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyPrimary, NavySecondary, Color(0xFF0A192F))
                )
            )
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onToggleLanguage,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = GoldBright
                    ),
                    modifier = Modifier.testTag("auth_language_toggle")
                ) {
                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.switchLangLabel)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 520.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(GoldBright.copy(alpha = 0.16f))
                        .border(2.dp, GoldBright, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Biotech,
                        contentDescription = null,
                        tint = GoldBright,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = strings.brandName,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldBright,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.signInSubtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, GoldBright.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.ARABIC) "مصادر طبية حقيقية وموثقة:" else "Authentic Connected Sources:",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                        Text(
                            text = "• The Cancer Imaging Archive (TCIA NBIA API v1)\n• NCI Imaging Data Commons & OHIF Viewer\n• BodyParts3D (DBCLS CC BY-SA 2.1 JP)\n• Firebase Auth & Firestore User Isolation",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                GoogleSignInButton(
                    label = strings.signInWithGoogle,
                    onAuthSuccess = {
                        authError = null
                        pickerCancelledHint = false
                        onAuthSuccess()
                    },
                    onAuthError = { msg -> authError = msg },
                    externalLoading = autoLaunchingPicker,
                    onAuthStarted = {
                        authError = null
                        pickerCancelledHint = false
                    },
                    onAuthCancelled = {
                        pickerCancelledHint = true
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (language == AppLanguage.ARABIC) {
                        "ملاحظة: في المعاينة السحابية (المحاكي)، لا توجد حسابات Google مسجلة مسبقاً في الجهاز الافتراضي؛ لذا يظهر خيار إضافة حساب. عند تثبيت التطبيق (APK) على هاتفك الحقيقي ستظهر حساباتك مباشرة للاختيار بضغطة واحدة مثل الألعاب."
                    } else {
                        "Note: The cloud preview emulator starts without saved Google accounts, so Android shows Add another account. When installed (APK) on your real Android phone, your saved Google accounts appear directly for one-tap sign-in."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )

                if (pickerCancelledHint && authError == null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = GoldBright.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, GoldBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (language == AppLanguage.ARABIC) {
                                    "تم إغلاق نافذة الحسابات أو لم يكتمل تسجيل الدخول. إذا كنت تستخدم المعاينة داخل المتصفح، فإن خدمات Google في المحاكي السحابي لا تحتوي على حسابات هاتفك وغالباً تمنع إضافة حساب جديد. لتسجيل الدخول بضغطة واحدة من حساباتك، نزّل ملف APK وثبّته على هاتفك الحقيقي من قائمة AI Studio."
                                } else {
                                    "Account selection was cancelled or did not complete. In the browser cloud emulator, Google Play Services has no saved accounts and may block adding a new one. Download and install the APK on your real Android phone from the AI Studio menu for instant one-tap account selection."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }
                }

                if (authError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = ClinicalErrorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClinicalError,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

package com.sigmamath.solver.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.R
import kotlinx.coroutines.launch

private data class OnboardingCardData(
    val icon: ImageVector,
    val badgeHi: String,
    val badgeEn: String,
    val titleHi: String,
    val titleEn: String,
    val descHi: String,
    val descEn: String,
    val highlightsHi: List<String>,
    val highlightsEn: List<String>
)

/**
 * Value-first, non-blocking 3-card onboarding flow with instant Hindi/English selection
 * and inline offline-first Terms & Privacy links.
 */
@Composable
fun OnboardingFlow(
    language: String,
    onSelectLanguage: (String) -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHindi = language == "hi"
    val coroutineScope = rememberCoroutineScope()

    val pages = listOf(
        OnboardingCardData(
            icon = Icons.Default.Calculate,
            badgeHi = "100% ऑफ़लाइन • 0ms हल",
            badgeEn = "100% Offline • Instant Solve",
            titleHi = "चरण-दर-चरण स्मार्ट गणित ट्यूटर",
            titleEn = "Step-by-Step Offline Math Tutor",
            descHi = "बीजगणित, कलन, त्रिकोणमिति, आव्यूह और इबारती प्रश्न — बिना इंटरनेट के तुरंत और सटीक हल पाएं।",
            descEn = "Solve algebra, calculus, trigonometry, matrices, and word problems with clear steps — completely offline.",
            highlightsHi = listOf(
                "ऑडियो ट्यूटर के साथ बोलकर समझें",
                "अभ्यास मोड और समान प्रश्न जनरेटर"
            ),
            highlightsEn = listOf(
                "Word-highlighted Audio Tutor playback",
                "Guided Practice & Similar Problem generator"
            )
        ),
        OnboardingCardData(
            icon = Icons.Default.AutoGraph,
            badgeHi = "कैमरा • हस्तलेखन • 2D ग्राफ़",
            badgeEn = "Camera • Handwriting • 2D Graphs",
            titleHi = "स्कैन करें, लिखें या बोलकर हल करें",
            titleEn = "Scan, Draw, or Speak Any Equation",
            descHi = "कॉपी का प्रश्न स्कैन करें, उँगली से ऑफ़लाइन लिखें, या इंटरैक्टिव 2D ग्राफ़ में दो वक्र और समाकलन क्षेत्रफल देखें।",
            descEn = "Scan printed math, write on the pure offline scratchpad, or explore 2D curves, intersections & shaded integrals.",
            highlightsHi = listOf(
                "बिना स्टोरेज अनुमति के सुरक्षित गैलरी क्रॉप",
                "इकाई कन्वर्टर, आव्यूह व भिन्न बिल्डर एक जगह"
            ),
            highlightsEn = listOf(
                "Zero-permission gallery photo picker & crop",
                "Unified Tools sheet: Units, Matrices & Fractions"
            )
        ),
        OnboardingCardData(
            icon = Icons.Default.CenterFocusStrong,
            badgeHi = "ज़ीरो इंटरनेट अनुमति • सुरक्षित",
            badgeEn = "Zero Internet Permission • Private",
            titleHi = "स्मार्ट फ़्लोटिंग लेंस और पूर्ण गोपनीयता",
            titleEn = "Floating Smart Lens & Complete Privacy",
            descHi = "PDF, नोट्स या वीडियो के ऊपर Σ बबल घुमाकर तुरंत हल देखें। इस ऐप में इंटरनेट अनुमति ही नहीं है — आपका डेटा केवल आपके फ़ोन में रहता है।",
            descEn = "Drag the Σ magnifier over PDFs or notes for instant answers. Zero internet permission means your data never leaves your phone.",
            highlightsHi = listOf(
                "बैंकिंग व UPI ऐप्स पर ऑटो-डिटैच प्राइवेसी शील्ड",
                "100% रीड-ओनली रीडर व 1-टैप कॉपी"
            ),
            highlightsEn = listOf(
                "Auto-detach Privacy Shield over Banking & UPI apps",
                "Read-only screen math reader with safe 1-tap Copy"
            )
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val isLastPage = pagerState.currentPage == pages.lastIndex

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .testTag("onboarding_flow_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header: Brand + Instant Bilingual Selector + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_logo),
                        contentDescription = "SigmaMath",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isHindi) "सिग्मा मैथ्स" else "SigmaMath",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isHindi) "100% ऑफ़लाइन" else "100% Offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Instant Hindi / English Pill Switcher
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("welcome_language_switcher")
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("hi" to "हिंदी", "en" to "English").forEach { (code, label) ->
                            val selected = language == code
                            Surface(
                                onClick = { onSelectLanguage(code) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("welcome_lang_$code")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Center Pager: 3 Value-First Visual Cards
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
            ) { pageIndex ->
                val card = pages[pageIndex]
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(76.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = card.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = if (isHindi) card.badgeHi else card.badgeEn,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = if (isHindi) card.titleHi else card.titleEn,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (isHindi) card.descHi else card.descEn,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 22.sp
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val points = if (isHindi) card.highlightsHi else card.highlightsEn
                                points.forEach { pt ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = pt,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Controls: Page Dots + Primary CTA + Inline Legal Links
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Page indicator dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages.size) { idx ->
                        val active = pagerState.currentPage == idx
                        val dotColor by animateColorAsState(
                            targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            label = "OnboardingDotColor"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                // Primary CTA (Next or Get Started) + Quick Skip on pages 1-2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isLastPage) {
                        TextButton(
                            onClick = onComplete,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("onboarding_skip_btn")
                        ) {
                            Text(
                                text = if (isHindi) "सीधे शुरू करें" else "Skip",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastPage) {
                                onComplete()
                            } else {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("onboarding_primary_cta")
                    ) {
                        Text(
                            text = if (isLastPage) {
                                if (isHindi) "शुरू करें" else "Get Started"
                            } else {
                                if (isHindi) "आगे बढ़ें" else "Next"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Non-blocking inline Privacy & Terms notice (opens in-app offline dialogs first)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "शुरू करके आप स्वीकार करते हैं:" else "By continuing, you agree to:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenTerms,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("consent_terms_link_btn")
                    ) {
                        Text(
                            text = if (isHindi) "उपयोग की शर्तें (Terms)" else "Terms of Service",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text("•", color = MaterialTheme.colorScheme.outline)
                    TextButton(
                        onClick = onOpenPrivacy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("consent_privacy_link_btn")
                    ) {
                        Text(
                            text = if (isHindi) "गोपनीयता नीति (Privacy)" else "Privacy Policy",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

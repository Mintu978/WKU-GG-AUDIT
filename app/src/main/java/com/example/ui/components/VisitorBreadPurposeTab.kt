package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Fasting Bread Purpose & Slogan Showcase (የጾም ዳቦ ዋና ዓላማዎች).
 * - Visible to Visitors (primary Fasting Bread screen) and other authorized roles.
 * - Prominent slogan: "ቁርሳችን ለቤተክርስቲያናችን"
 * - 4 core EOTC Gibi Gubae purposes:
 *   1. ነዳያንን ለመደገፍ (Owner-only photo upload placeholder; uploaded photo visible to all)
 *   2. ነዳያንን ለማብላት (Owner-only photo upload placeholder; uploaded photo visible to all)
 *   3. በግቢው ውስጥ ድጋፍ ለሚሹ ተማሪዎች የፋይናንስ አቅም ማጠናከሪያ
 *   4. ለግቢ ጉባኤ አገልግሎት ማስኬጃ
 */
@Composable
fun VisitorBreadPurposeTab(
    settings: SystemSettings,
    isOwner: Boolean,
    onUpdateBreadPurposePhoto: (slot: String, photoBase64: String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("visitor_bread_purpose_list")
    ) {
        // Slogan Hero Banner: "ቁርሳችን ለቤተክርስቲያናችን"
        item(key = "bread_slogan_banner") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bread_slogan_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    ComplianceEmerald,
                                    MaterialTheme.colorScheme.primary
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusPill(
                            text = "የጾም ዳቦ አገልግሎት መሪ ቃል",
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White
                        )
                        Text(
                            text = "«ቁርሳችን ለቤተክርስቲያናችን»",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "በወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ በጾም ወቅት የሚዘጋጀው የጾም ዳቦ መርሐ ግብር ተማሪዎች የዕለት ቁርሳቸውን ለቤተ ክርስቲያንና ለበጎ አድራጎት በመስጠት በረከት የሚሳተፉበት ቅዱስ አገልግሎት ነው።",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        item(key = "bread_purposes_header") {
            SectionHeader(
                title = "የጾም ዳቦ ዋና ዓላማዎች",
                subtitle = "በኦዲትና ኢንስፔክሽን ክፍል በግልጽነት ቁጥጥር የሚደረግባቸው 4 ዓላማዎች"
            )
        }

        // Purpose 1: ነዳያንን ለመደገፍ (Owner-only photo placeholder)
        item(key = "purpose_needy_support") {
            BreadPurposeDetailCard(
                indexLabel = "ዓላማ 1",
                title = "ነዳያንን ለመደገፍ",
                description = "ከጾም ዳቦ ሽያጭ የሚገኘው ገቢ በግቢው አካባቢና በወልቂጤ ማዕከል ለሚገኙ አቅመ ደካማ ወገኖች፣ አረጋውያንና ነዳያን መሠረታዊ ድጋፍ (ልብስ፣ መጠለያና የዕለት ፍላጎት ማሟያ) ለማቅረብ በቀጥታ ይውላል።",
                icon = Icons.Filled.VolunteerActivism,
                accentColor = ComplianceEmerald,
                photoBase64 = settings.breadNeedySupportPhotoBase64,
                supportsPhoto = true,
                isOwner = isOwner,
                uploadLabel = "የነዳያን ድጋፍ ፎቶ አስገባ (ለኃላፊ ብቻ)",
                testTagPrefix = "bread_purpose_needy_support",
                onPhotoChanged = { encoded -> onUpdateBreadPurposePhoto("needy_support", encoded) }
            )
        }

        // Purpose 2: ነዳያንን ለማብላት (Owner-only photo placeholder)
        item(key = "purpose_needy_feeding") {
            BreadPurposeDetailCard(
                indexLabel = "ዓላማ 2",
                title = "ነዳያንን ለማብላት",
                description = "በየዕለቱ ከሚወጣው የጾም ዳቦ ውስጥ በቀጥታ ተለይቶ ለነዳያን የሚታደል ሲሆን፣ በዓላትና ታላላቅ የጾም ቀናት ላይ የተራቡ ወገኖችን የማብላት የበጎ አድራጎት መርሐ ግብር በዚህ ገቢ ይከናወናል።",
                icon = Icons.Filled.Favorite,
                accentColor = HeritageGold,
                photoBase64 = settings.breadNeedyFeedingPhotoBase64,
                supportsPhoto = true,
                isOwner = isOwner,
                uploadLabel = "የነዳያን ማብላት ፎቶ አስገባ (ለኃላፊ ብቻ)",
                testTagPrefix = "bread_purpose_needy_feeding",
                onPhotoChanged = { encoded -> onUpdateBreadPurposePhoto("needy_feeding", encoded) }
            )
        }

        // Purpose 3: በግቢው ውስጥ ድጋፍ ለሚሹ ተማሪዎች የፋይናንስ አቅም ማጠናከሪያ
        item(key = "purpose_student_support") {
            BreadPurposeDetailCard(
                indexLabel = "ዓላማ 3",
                title = "በግቢው ውስጥ ድጋፍ ለሚሹ ተማሪዎች የፋይናንስ አቅም ማጠናከሪያ",
                description = "በወልቂጤ ዩኒቨርሲቲ ውስጥ በኢኮኖሚ ችግር ምክንያት ትምህርታቸውን ለመከታተል ለሚቸገሩ ተማሪዎች የመማሪያ ቁሳቁስ፣ የሕክምናና የዕለት ኑሮ ድጋፍ በማድረግ የፋይናንስ አቅማቸውን ለማጠናከር ይውላል።",
                icon = Icons.Filled.Groups,
                accentColor = AuditSapphire,
                photoBase64 = "",
                supportsPhoto = false,
                isOwner = false,
                uploadLabel = "",
                testTagPrefix = "bread_purpose_students",
                onPhotoChanged = {}
            )
        }

        // Purpose 4: ለግቢ ጉባኤ አገልግሎት ማስኬጃ
        item(key = "purpose_gibi_ministry") {
            BreadPurposeDetailCard(
                indexLabel = "ዓላማ 4",
                title = "ለግቢ ጉባኤ አገልግሎት ማስኬጃ",
                description = "የግቢ ጉባኤው 10ሩ ክፍላት መንፈሳዊ ትምህርቶችን፣ ጉባኤያትን፣ የአብነትና የመዝሙር አገልግሎቶችን እንዲሁም የበጀት ዕቅዶችን በብቃትና በቀጣይነት ለማስኬድ የሚያስፈልገውን ወጪ ለመሸፈን ይውላል።",
                icon = Icons.Filled.AccountBalance,
                accentColor = MaterialTheme.colorScheme.primary,
                photoBase64 = "",
                supportsPhoto = false,
                isOwner = false,
                uploadLabel = "",
                testTagPrefix = "bread_purpose_gibi",
                onPhotoChanged = {}
            )
        }
    }
}

@Composable
private fun BreadPurposeDetailCard(
    indexLabel: String,
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    photoBase64: String,
    supportsPhoto: Boolean,
    isOwner: Boolean,
    uploadLabel: String,
    testTagPrefix: String,
    onPhotoChanged: (String) -> Unit
) {
    val decodedPhoto = rememberDecodedBase64Bitmap(photoBase64)

    PortalCard(
        accentColor = accentColor,
        modifier = Modifier.testTag("${testTagPrefix}_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                StatusPill(
                    text = indexLabel,
                    containerColor = accentColor.copy(alpha = 0.15f),
                    contentColor = accentColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Show uploaded photo to ALL users if present (for non-owner; Owner uses PhotoAttachmentPicker below)
        if (supportsPhoto && !isOwner && decodedPhoto != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Image(
                bitmap = decodedPhoto,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            )
        }

        // Upload / Replace placeholder strictly visible ONLY to Owner
        if (supportsPhoto && isOwner) {
            Spacer(modifier = Modifier.height(12.dp))
            PhotoAttachmentPicker(
                label = uploadLabel,
                base64Image = photoBase64,
                onImagePicked = onPhotoChanged,
                testTag = "${testTagPrefix}_photo_picker"
            )
            if (photoBase64.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { onPhotoChanged("") },
                    colors = ButtonDefaults.textButtonColors(contentColor = AlertCrimson),
                    modifier = Modifier.testTag("${testTagPrefix}_remove_photo_btn")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ፎቶ አስወግድ")
                }
            }
        }
    }
}

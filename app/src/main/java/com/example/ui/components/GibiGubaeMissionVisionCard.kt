package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.SystemSettings
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Permanent, immutable official charter for Wolkite University Gibi Gubae (Mahibere Kidusan).
 * Locked as read-only so Vision, Mission, and Objectives never reset or get overwritten.
 */
object OfficialGibiGubaeCharter {
    const val VISION: String = "ቤተ ክርስቲያን ሁለንተናዊ የመሪነት ሚናዋን ስትወጣ ማየት"

    const val MISSION: String =
        "ለቤተ ክርስቲያን ተልእኮ መሳካት እና ለሕልውናዋ የሚተጋ፣ የተደራጀ ፣ ምሉዕ ኦርቶዶክሳዊ፤ ርቱዕ ዘመናዊ፤ ሁለገብ መሪ ትውልድ ማፍራት እና ማሰማራት"

    val OBJECTIVES: List<String> = listOf(
        "የቤተ ክርስቲያን ተቋማዊ አስተዳደር፣ የአሠራር ሥርዐትና አስተሳሰብ፣ በቴክኖሎጂ እና በልዩ ልዩ መንገዶች በመደገፍ ዘመኑን ለዋጀ ጠንካራ አገልግሎት ማብቃት፤",
        "የከፍተኛ ትምህርት ተቋማት ተማሪዎችን ሙሉ ሰብእናን የሚገነባ ሥርዐተ ትምህርት በማስተማር ዘመኑን የዋጁ ምሉዕ ኦርቶዶክሳዊ የሆኑ በቤተ ክርስቲያን አስተዳደራዊ መዋቅር የሚያገለግሉ እንዲሁም በማኅበራዊ፣ በኢኮኖሚያዊ በፖለቲካዊ እና በሀገር አስተዳደር ጉዳዮች መሪ/ንቁ ተሳታፊ አገልጋዮችን ማፍራት እና ማሠማራት፤",
        "የተተኪውን ትውልድ ምንጭ ለማጎልበት የሰ/ት/ቤቶችን አቅም በማጠናከር የሕጻናት እና የወጣቶችን የተተኪነት ሚና ማሳደግ፤",
        "ኦርቶዶክሳዊ መንፈሳዊነትን በተግባር የሚገልጽ ቤተሰብ እና አንድነቱን የጠበቀ ኦርቶዶክሳዊ ማኅበረሰብ በመገንባት የተደራጀ እና የተናበበ አገልግሎት መስጠት፤",
        "በተደራጀ እና ተደራሹን ማእከል ባደረገ መንገድ ስብከተ ወንጌልንና ሐዋርያዊ ተልእኮን ዘርፈ ብዙ በሆኑ መንገዶች በመላው ዓለም ማስፋፋት፤",
        "በቤተ ክርስቲያን ላይ የሚነዙትን የርእዮተ ዓለም፣ የሐሰት ትርክቶች እና የአጽራረ ቤተ ክርስቲያንን እንቅስቃሴ ጥናት እና ምርምር ላይ ተመርኩዞ መሞገት እና የተሳሳቱትን በማረም፣ በጠንካራ የዕቅበተ እምነት አገልግሎት የቤተ ክርስቲያንን ሕልውና ማስጠበቅ፤",
        "በተመረጡ ገዳማት እና አብነት ትምህርት ቤቶች የልኅቀት ማእከል እና የተለየ ክርስቲያናዊ ተልእኮ የሚፈጽሙ እንዲሆኑ የሚያስችል ሁለገብ የአእምሮ ልማት ድጋፍ ማድረግ፤",
        "ማኅበሩ ዘመኑን የዋጀ ተቋማዊ የአሠራር ሥርዓት በመዘርጋት ተልእኮውን ማሳካት የሚችልበት አቅም መፍጥር ( በአመራር፣ በሰው ኃይል፣ በመንፈሳዊነት፣ በግንኙነት፣ በዕውቀት፣በልማት፣ በፋይናንስ፣ በቴክኖሎጂ)፤",
        "ዓለም አቀፍ ግንኙነትና የትብብር አገልግሎትን መርሕ ያደረገ የኦርቶዶክሳውያን ኢኮኖሚያዊ፣ ማኅበራዊና ፖለቲካዊ ተሳትፎ ማሳደግ፣"
    )

    val OBJECTIVES_TEXT: String = OBJECTIVES.joinToString("\n")
}

/**
 * Dashboard card visible to ALL users (Owner, Admin, Auditor, Sira Asfetsami, Maekel, Visitor).
 * Displays the permanent, non-editable official Gibi Gubae Vision, Mission, and Objectives
 * (ርእይ፣ ተልእኮ እና ዓላማዎች).
 */
@Composable
fun GibiGubaeMissionVisionCard(
    @Suppress("UNUSED_PARAMETER") annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    @Suppress("UNUSED_PARAMETER") settings: SystemSettings = SystemSettings(),
    @Suppress("UNUSED_PARAMETER") isOwner: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onSaveMissionVisionPlan: ((vision: String, mission: String, objectives: String, plan: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    PortalCard(
        accentColor = AuditSapphire,
        modifier = modifier.testTag("gibi_gubae_mission_vision_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.AccountBalance,
                contentDescription = null,
                tint = AuditSapphire,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "የግቢ ጉባኤው ርእይ፣ ተልእኮ እና ዓላማዎች",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Text(
                    text = "በኢ/ኦ/ተ/ቤ/ክ ሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AuditSapphire.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.28f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "ቋሚ እና የማይቀየር",
                        tint = AuditSapphire,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "ቋሚ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AuditSapphire
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MissionVisionBlock(
                badge = "ርእይ",
                accentColor = HeritageGold,
                body = OfficialGibiGubaeCharter.VISION
            )
            MissionVisionBlock(
                badge = "ተልእኮ",
                accentColor = AuditSapphire,
                body = OfficialGibiGubaeCharter.MISSION
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ComplianceEmerald.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Text(
                        text = "ዓላማዎች",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                    OfficialGibiGubaeCharter.OBJECTIVES.forEachIndexed { idx, aim ->
                        Text(
                            text = "${idx + 1}. $aim",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionVisionBlock(
    badge: String,
    accentColor: Color,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

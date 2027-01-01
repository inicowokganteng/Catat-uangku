package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.Formatters
import java.io.File

fun categoryIconFor(iconKey: String): ImageVector = when (iconKey) {
    "work" -> Icons.Filled.Work
    "restaurant" -> Icons.Filled.Restaurant
    "stars" -> Icons.Filled.Stars
    "card_giftcard" -> Icons.Filled.CardGiftcard
    "receipt" -> Icons.Filled.ReceiptLong
    "shopping_bag" -> Icons.Filled.ShoppingBag
    "medical" -> Icons.Filled.LocalHospital
    "movie" -> Icons.Filled.Movie
    "home" -> Icons.Filled.Home
    "car" -> Icons.Filled.DirectionsCar
    "school" -> Icons.Filled.School
    "savings" -> Icons.Filled.Savings
    "more" -> Icons.Filled.MoreHoriz
    else -> Icons.Filled.Category
}

fun avatarIconFor(avatarKey: String): ImageVector = when (avatarKey) {
    "person" -> Icons.Filled.Person
    "face" -> Icons.Filled.Face
    "savings" -> Icons.Filled.Savings
    "stars" -> Icons.Filled.Stars
    "work" -> Icons.Filled.Work
    else -> Icons.Filled.AccountBalanceWallet
}

fun avatarDrawableFor(avatarKey: String): Int? = when (avatarKey) {
    "executive_male" -> R.drawable.img_mascot_executive_male
    "carbon_pro" -> R.drawable.img_mascot_carbon_pro
    "anime_portrait" -> R.drawable.img_avatar_anime_default_1798116837506
    "fintech_mascot" -> R.drawable.img_mascot_fintech_anime_1798116835595
    "kawaii_chibi" -> R.drawable.img_mascot_cozy_kawaii_1798116836778
    else -> null
}

val IllustratedAvatarPresets = listOf(
    Triple("executive_male", "Executive", R.drawable.img_mascot_executive_male),
    Triple("carbon_pro", "Carbon", R.drawable.img_mascot_carbon_pro),
    Triple("anime_portrait", "Anime", R.drawable.img_avatar_anime_default_1798116837506),
    Triple("fintech_mascot", "Fintech", R.drawable.img_mascot_fintech_anime_1798116835595),
    Triple("kawaii_chibi", "Kawaii", R.drawable.img_mascot_cozy_kawaii_1798116836778),
)

val AvailableAvatarKeys = listOf(
    "wallet" to "Dompet",
    "person" to "Profil",
    "face" to "Santai",
    "savings" to "Tabungan",
    "stars" to "Bintang",
    "work" to "Karier",
)

@Composable
fun UserAvatarBadge(
    avatarKey: String,
    customAvatarPath: String,
    size: Dp = 48.dp,
    contentDescription: String = "Avatar profil",
    modifier: Modifier = Modifier,
) {
    val customFile = customAvatarPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    val presetDrawable = avatarDrawableFor(avatarKey)
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(BorderStroke(1.5.dp, borderColor), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            customFile != null -> {
                AsyncImage(
                    model = customFile,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            presetDrawable != null -> {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(presetDrawable)
                } else {
                    null
                }
                AsyncImage(
                    model = presetDrawable,
                    contentDescription = contentDescription,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                Icon(
                    imageVector = avatarIconFor(avatarKey),
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(size * 0.54f),
                )
            }
        }
    }
}

val AvailableCategoryIconKeys = listOf(
    "work" to "Gaji/Kerja",
    "restaurant" to "Makan",
    "shopping_bag" to "Belanja",
    "receipt" to "Tagihan",
    "medical" to "Kesehatan",
    "movie" to "Hiburan",
    "home" to "Rumah",
    "car" to "Transport",
    "school" to "Pendidikan",
    "card_giftcard" to "Bonus",
    "savings" to "Simpanan",
    "category" to "Umum",
)

@Composable
fun PeriodSelectorBar(
    periodKey: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCurrent = periodKey == Formatters.currentPeriodKey()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("period_prev_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Bulan sebelumnya",
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = Formatters.formatPeriodLabel(periodKey),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("period_label_text"),
                )
                if (!isCurrent) {
                    TextButton(
                        onClick = onJumpCurrent,
                        modifier = Modifier.testTag("period_jump_today"),
                    ) {
                        Text("Kembali ke Bulan Ini", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("period_next_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Bulan berikutnya",
                )
            }
        }
    }
}

@Composable
fun SemanticBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

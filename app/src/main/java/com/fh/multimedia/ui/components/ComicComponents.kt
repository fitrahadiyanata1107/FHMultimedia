package com.fh.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.ui.theme.AmberSuggestive
import com.fh.multimedia.ui.theme.EmeraldSafe
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.RoseAdult
import com.fh.multimedia.ui.theme.VioletPrimary
import java.util.Locale

/** Filters comic list by user content rating and preferred language settings. */
fun filterComicsByPreferences(comics: List<Comic>, prefs: UserPreferences): List<Comic> =
    comics.filter { comic ->
        val rating = comic.contentRating.lowercase()
        val isAdult = rating == "erotica" || rating == "pornographic"
        if (prefs.hideAdult && isAdult) return@filter false
        if (prefs.allowedRatings.isNotEmpty() && rating !in prefs.allowedRatings) return@filter false

        val langFilter = prefs.preferredLanguages
        if (langFilter.isNotEmpty() && "all" !in langFilter) {
            val matchesLang = langFilter.any { lang ->
                comic.originalLanguage == lang || lang in comic.availableTranslatedLanguages
            }
            if (!matchesLang) return@filter false
        }
        true
    }

/** Returns true when adult cover blurring is active and the comic carries an adult rating. */
fun shouldBlurCover(comic: Comic, prefs: UserPreferences): Boolean {
    val rating = comic.contentRating.lowercase()
    return prefs.blurAdultCovers && (rating == "erotica" || rating == "pornographic")
}

/**
 * Grid card displaying comic cover, rating, bookmark badge, status, and source label.
 */
@Composable
fun ComicGridCard(
    modifier: Modifier = Modifier,
    comic: Comic,
    isBookmarked: Boolean = false,
    blurCover: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.70f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = comic.coverImageUrl,
                    contentDescription = comic.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurCover) Modifier.blur(16.dp) else Modifier)
                )
                if (comic.coverImageUrl.isBlank()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = comic.resolvedSource().label,
                            color = VioletPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                            )
                        )
                )

                comic.bayesianRating?.let { rating ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isBookmarked) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(VioletPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    StatusBadge(status = comic.status)
                    SourceBadge(source = comic.resolvedSource())
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = comic.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                val subtext = comic.flatTags.take(2).joinToString(" • ")
                    .ifEmpty { comic.originalLanguage.uppercase() }
                Text(
                    text = subtext,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Horizontal list row for search results and comic catalogs.
 */
@Composable
fun ComicListRow(
    modifier: Modifier = Modifier,
    comic: Comic,
    isBookmarked: Boolean = false,
    blurCover: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            AsyncImage(
                model = comic.coverImageUrl,
                contentDescription = comic.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(76.dp)
                    .height(108.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (blurCover) Modifier.blur(14.dp) else Modifier)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comic.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isBookmarked) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = VioletPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (comic.authors.isNotEmpty()) {
                    Text(
                        text = comic.authors.joinToString(", "),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(status = comic.status)
                    SourceBadge(source = comic.resolvedSource())
                    ContentRatingBadge(rating = comic.contentRating)
                    comic.bayesianRating?.let { rating ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = comic.description,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SourceBadge(
    modifier: Modifier = Modifier,
    source: ComicSourceType
) {
    val bg = when (source) {
        ComicSourceType.KOMIKU -> Color(0xFF0D9488).copy(alpha = 0.92f)
        ComicSourceType.BACAKOMIK -> Color(0xFF059669).copy(alpha = 0.92f)
        ComicSourceType.KOMIKINDO -> Color(0xFF16A34A).copy(alpha = 0.92f)
        ComicSourceType.SHINIGAMI -> Color(0xFFE11D48).copy(alpha = 0.92f)
        ComicSourceType.WEEBCENTRAL -> Color(0xFF7C3AED).copy(alpha = 0.92f)
        ComicSourceType.MANGAPILL -> Color(0xFF4F46E5).copy(alpha = 0.92f)
        ComicSourceType.KAIZEN -> Color(0xFFD946EF).copy(alpha = 0.92f)
        ComicSourceType.MANGADEX -> VioletPrimary.copy(alpha = 0.9f)
        ComicSourceType.ANILIST -> Color(0xFF0284C7).copy(alpha = 0.92f)
        ComicSourceType.JIKAN -> Color(0xFF2563EB).copy(alpha = 0.92f)
        ComicSourceType.KITSU -> Color(0xFFEA580C).copy(alpha = 0.92f)
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(
            text = source.label,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun StatusBadge(
    modifier: Modifier = Modifier,
    status: String
) {
    val (bg, label) = when (status.lowercase()) {
        "ongoing" -> EmeraldSafe.copy(alpha = 0.88f) to "Ongoing"
        "completed" -> Color(0xFF3B82F6).copy(alpha = 0.88f) to "Completed"
        "hiatus" -> AmberSuggestive.copy(alpha = 0.88f) to "Hiatus"
        "cancelled" -> RoseAdult.copy(alpha = 0.88f) to "Cancelled"
        else -> Color(0xFF6B7280).copy(alpha = 0.88f) to status.replaceFirstChar { it.uppercase() }
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ContentRatingBadge(
    modifier: Modifier = Modifier,
    rating: String
) {
    val (color, label) = when (rating.lowercase()) {
        "safe" -> EmeraldSafe to "Safe"
        "suggestive" -> AmberSuggestive to "Suggestive"
        "erotica" -> RoseAdult to "18+"
        "pornographic" -> Color(0xFFB91C1C) to "18++"
        else -> Color.Gray to rating
    }
    Box(
        modifier = modifier
            .border(1.dp, color, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(text = label, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

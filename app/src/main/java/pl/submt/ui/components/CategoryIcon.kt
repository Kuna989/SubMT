package pl.submt.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import pl.submt.domain.model.SubscriptionCategory

fun SubscriptionCategory.icon(): ImageVector = when (this) {
    SubscriptionCategory.STREAMING -> Icons.Outlined.Movie
    SubscriptionCategory.MUSIC -> Icons.Outlined.MusicNote
    SubscriptionCategory.SOFTWARE -> Icons.Outlined.Terminal
    SubscriptionCategory.GAMING -> Icons.Outlined.SportsEsports
    SubscriptionCategory.CLOUD -> Icons.Outlined.Cloud
    SubscriptionCategory.NEWS -> Icons.Outlined.Newspaper
    SubscriptionCategory.FITNESS -> Icons.Outlined.FitnessCenter
    SubscriptionCategory.EDUCATION -> Icons.Outlined.School
    SubscriptionCategory.OTHER -> Icons.Outlined.Category
}

/**
 * Round category badge. Decorative: the category name is always shown or read next to it,
 * so the icon has no content description of its own.
 */
@Composable
fun CategoryIcon(category: SubscriptionCategory, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Surface(
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(category.icon(), contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

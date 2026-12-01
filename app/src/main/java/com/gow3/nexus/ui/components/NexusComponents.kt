package com.gow3.nexus.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gow3.nexus.ui.theme.Bronze
import com.gow3.nexus.ui.theme.Ember
import com.gow3.nexus.ui.theme.Gold
import com.gow3.nexus.ui.theme.SurfaceDark
import com.gow3.nexus.ui.theme.SurfaceDarkAlt

/**
 * A framed panel that gives the launcher its engraved-slab look.
 *
 * Uses the non-clickable [Surface] overload (shape / color / border /
 * tonalElevation) so no click handling is implied.
 */
@Composable
internal fun NexusPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = SurfaceDark,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Gold.copy(alpha = 0.5f), Bronze.copy(alpha = 0.25f)),
            ),
        ),
        tonalElevation = 2.dp,
    ) {
        Box(Modifier.padding(16.dp)) { content() }
    }
}

/** Ember-to-gold rule used to separate sections. */
@Composable
internal fun EmberDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Ember, Gold.copy(alpha = 0.6f), Color.Transparent),
                ),
            ),
    )
}

/** Status chip: colour-coded pip plus label, used for the game-folder row. */
@Composable
internal fun StatusChip(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    Row(
        modifier = modifier
            .background(accent.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(accent, RoundedCornerShape(percent = 50)),
        )
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Small icon plus caption pair, used for the metadata footer row. */
@Composable
internal fun MetaItem(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Gold.copy(alpha = 0.8f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Tinted rounded container reused by list rows. */
@Composable
internal fun TierRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(
                color = SurfaceDarkAlt.copy(alpha = 0.35f),
                shape = RoundedCornerShape(4.dp),
            )
            .padding(12.dp),
    ) { content() }
}

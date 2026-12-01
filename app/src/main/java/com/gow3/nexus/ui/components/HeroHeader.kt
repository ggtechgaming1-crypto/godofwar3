package com.gow3.nexus.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gow3.nexus.ui.theme.Ember
import com.gow3.nexus.ui.theme.Gold
import com.gow3.nexus.ui.theme.Obsidian
import com.gow3.nexus.ui.theme.ObsidianDeep

/**
 * Static, GPU-cheap hero header. No blur or skew effects, so it stays smooth even
 * on the low-end devices this runtime targets.
 */
@Composable
internal fun HeroHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val glow by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 900),
        label = "heroGlow",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp)
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianDeep, Obsidian, Color(0xFF131118)),
                ),
            ),
    ) {
        // Ember streak across the lower third.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Ember.copy(alpha = 0.9f * glow),
                            Gold.copy(alpha = 0.9f * glow),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Text(
            text = title,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = Gold.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
        )
    }
}

/** Full-bleed background used behind every launcher screen. */
@Composable
internal fun NexusBackground(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF191319), ObsidianDeep),
                ),
            ),
    )
}

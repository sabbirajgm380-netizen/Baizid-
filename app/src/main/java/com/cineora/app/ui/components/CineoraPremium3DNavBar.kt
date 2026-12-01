package com.cineora.app.ui.components

import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cineora.app.ui.theme.ObsidianBorder
import com.cineora.app.ui.theme.NavGlassBottom
import com.cineora.app.ui.theme.NavGlassTop
import com.cineora.app.ui.theme.CineoraRed
import com.cineora.app.ui.theme.CineoraRedSoft
import com.cineora.app.ui.theme.TextPrimary
import com.cineora.app.ui.theme.TextSecondary

enum class CineoraNavDestination(val label: String, val tag: String) {
    HOME("Home", "nav_home"),
    EXPLORE("Explore", "nav_explore"),
    TV("TV", "nav_tv"),
    REELS("Shorts", "nav_reels"),
    MY_LIST("My List", "nav_library"),
    ME("Me", "nav_me")
}

private fun CineoraNavDestination.icon(selected: Boolean): ImageVector = when (this) {
    CineoraNavDestination.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    CineoraNavDestination.EXPLORE -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
    CineoraNavDestination.TV -> if (selected) Icons.Rounded.LiveTv else Icons.Outlined.LiveTv
    CineoraNavDestination.REELS -> if (selected) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle
    CineoraNavDestination.MY_LIST -> if (selected) Icons.Rounded.Bookmarks else Icons.Outlined.Bookmarks
    CineoraNavDestination.ME -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}

/**
 * Floating frosted-glass pill bottom navigation.
 * - White translucent capsule with a soft red rim and shadow
 * - Selected tab gets a soft red pill behind a red icon, with a small red marker on top
 *
 * Signature is unchanged; [shortsThumbUrl] is kept for API compatibility.
 */
@Composable
fun CineoraPremium3DNavBar(
    currentDestination: CineoraNavDestination,
    shortsThumbUrl: String?,
    onSelectDestination: (CineoraNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = pillShape,
                    ambientColor = CineoraRed.copy(alpha = 0.18f),
                    spotColor = Color.Black.copy(alpha = 0.28f)
                )
                .liquidGlass(pillShape)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CineoraNavDestination.entries.forEach { dest ->
                NavPillSlot(
                    destination = dest,
                    selected = dest == currentDestination,
                    onClick = { onSelectDestination(dest) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.NavPillSlot(
    destination: CineoraNavDestination,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "nav_scale"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) CineoraRed else TextSecondary,
        label = "nav_icon_color"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) CineoraRedSoft else Color.Transparent,
        label = "nav_indicator_color"
    )

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = CineoraRed),
                onClick = onClick
            )
            .testTag(destination.tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Box(
                modifier = Modifier
                    .scale(scale)
                    .width(46.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(indicatorColor)
                    // Selected tab sits under a little glass lens
                    .then(if (selected) Modifier.glassBubble(RoundedCornerShape(14.dp)) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = destination.icon(selected),
                    contentDescription = destination.label,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CineoraRed)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp
            ),
            color = if (selected) TextPrimary else TextSecondary,
            maxLines = 1
        )
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CompletedAzure
import com.example.ui.theme.CompletedAzureContainer
import com.example.ui.theme.DarkCompletedAzure
import com.example.ui.theme.DarkCompletedAzureContainer
import com.example.ui.theme.DarkPendingAmber
import com.example.ui.theme.DarkPendingAmberContainer
import com.example.ui.theme.DarkRejectedCrimson
import com.example.ui.theme.DarkRejectedCrimsonContainer
import com.example.ui.theme.DarkVerifiedEmerald
import com.example.ui.theme.DarkVerifiedEmeraldContainer
import com.example.ui.theme.LocalRoomeeDarkTheme
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.PendingAmberContainer
import com.example.ui.theme.RejectedCrimson
import com.example.ui.theme.RejectedCrimsonContainer
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val isDark = LocalRoomeeDarkTheme.current
    val (backgroundColor, contentColor, icon) = when (status.lowercase()) {
        "accepted", "confirmed" -> Triple(
            if (isDark) DarkVerifiedEmeraldContainer else VerifiedEmeraldContainer,
            if (isDark) DarkVerifiedEmerald else VerifiedEmerald,
            Icons.Default.CheckCircle
        )
        "rejected", "cancelled" -> Triple(
            if (isDark) DarkRejectedCrimsonContainer else RejectedCrimsonContainer,
            if (isDark) DarkRejectedCrimson else RejectedCrimson,
            Icons.Default.Cancel
        )
        "completed" -> Triple(
            if (isDark) DarkCompletedAzureContainer else CompletedAzureContainer,
            if (isDark) DarkCompletedAzure else CompletedAzure,
            Icons.Default.DoneAll
        )
        "pending" -> Triple(
            if (isDark) DarkPendingAmberContainer else PendingAmberContainer,
            if (isDark) DarkPendingAmber else PendingAmber,
            Icons.Default.Schedule
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Info
        )
    }

    Surface(
        modifier = modifier,
        color = backgroundColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, contentColor.copy(alpha = if (isDark) 0.35f else 0.24f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

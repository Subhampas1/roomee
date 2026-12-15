package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.Secondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun RoomeeSplashScreen(
    onSplashFinished: () -> Unit,
    displayDurationMs: Long = 900L,
    isReadyToDismiss: Boolean = true
) {
    val navyBg = colorResource(id = R.color.roomee_navy)
    val latestReady by rememberUpdatedState(isReadyToDismiss)
    val progressFraction = remember { Animatable(0.14f) }

    val sweepTransition = rememberInfiniteTransition(label = "splash_line_sweep")
    val sweepFraction by sweepTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "splash_sweep_x"
    )

    LaunchedEffect(displayDurationMs) {
        val initialJob = launch {
            progressFraction.animateTo(
                targetValue = 0.86f,
                animationSpec = tween(
                    durationMillis = displayDurationMs.toInt().coerceAtLeast(300),
                    easing = FastOutSlowInEasing
                )
            )
        }
        delay(displayDurationMs)
        if (!latestReady) {
            snapshotFlow { latestReady }.first { it }
        }
        initialJob.cancel()
        progressFraction.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
        )
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF173F61),
                        navyBg
                    )
                )
            )
            .systemBarsPadding()
            .padding(horizontal = 32.dp, vertical = 36.dp)
            .testTag("roomee_splash_screen")
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(132.dp),
                shape = RoundedCornerShape(34.dp),
                color = navyBg,
                shadowElevation = 14.dp,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.roomee_app_icon),
                    contentDescription = stringResource(R.string.splash_logo_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .testTag("splash_loading_line")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.value.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Secondary.copy(alpha = 0.85f),
                                    Color.White.copy(alpha = 0.92f),
                                    Secondary
                                ),
                                start = Offset(sweepFraction * 220f - 60f, 0f),
                                end = Offset(sweepFraction * 220f + 60f, 0f)
                            )
                        )
                )
            }
        }
    }
}

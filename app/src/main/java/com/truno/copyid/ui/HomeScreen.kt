package com.truno.copyid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.R

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .verticalScroll(rememberScrollState()),
    ) {
        // ---------------------------------------------------------------- header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(NavyDark, Navy, NavyBright))),
        ) {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 24.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = vm::openAbout) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.home_info_cd),
                            tint = Color.White,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.home_tagline),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }

        // ---------------------------------------------------------------- main actions
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            ActionCard(
                icon = Icons.Rounded.CameraAlt,
                title = stringResource(R.string.home_action_camera_title),
                subtitle = stringResource(R.string.home_action_camera_sub),
                onClick = onCamera,
                primary = true,
            )
            Spacer(Modifier.height(10.dp))
            ActionCard(
                icon = Icons.Rounded.PhotoLibrary,
                title = stringResource(R.string.home_action_gallery_title),
                subtitle = stringResource(R.string.home_action_gallery_sub),
                onClick = onGallery,
            )
            Spacer(Modifier.height(10.dp))
            ActionCard(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.home_action_vault_title),
                subtitle = if (vm.vaultCount > 0) {
                    stringResource(R.string.home_vault_count, vm.vaultCount)
                } else {
                    stringResource(R.string.home_action_vault_sub_empty)
                },
                onClick = vm::openVault,
            )
        }

        // ---------------------------------------------------------------- how it works
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = stringResource(R.string.home_how_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(10.dp))
            HomeStep(1, stringResource(R.string.home_step1_title), stringResource(R.string.home_step1_text))
            HomeStep(2, stringResource(R.string.home_step2_title), stringResource(R.string.home_step2_text))
            HomeStep(3, stringResource(R.string.home_step3_title), stringResource(R.string.home_step3_text))
            HomeStep(4, stringResource(R.string.home_step4_title), stringResource(R.string.home_step4_text))
        }

        // ---------------------------------------------------------------- privacy note
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFE7F4EC),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFC5E2D1)),
        ) {
            Row(Modifier.padding(16.dp)) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.home_privacy_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF124D2E),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_privacy_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF23583C),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.home_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
        )
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun HomeStep(number: Int, title: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        NumberBadge(number)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
    }
}

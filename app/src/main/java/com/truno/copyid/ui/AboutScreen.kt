package com.truno.copyid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.BuildConfig
import com.truno.copyid.R

@Composable
fun AboutScreen(vm: AppViewModel) {
    ScreenScaffold(
        title = stringResource(R.string.about_title),
        onBack = vm::handleBack,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(16.dp))
            AboutSection(
                title = stringResource(R.string.about_intro_title),
                text = stringResource(R.string.about_intro_text),
            )
            Spacer(Modifier.height(12.dp))
            AboutSection(
                title = stringResource(R.string.about_conditions_title),
                text = stringResource(R.string.about_conditions_text),
            )
            Spacer(Modifier.height(12.dp))
            AboutSection(
                title = stringResource(R.string.about_privacy_title),
                text = stringResource(R.string.about_privacy_text),
                tint = Color(0xFFE7F4EC),
                borderColor = Color(0xFFC5E2D1),
            )
            Spacer(Modifier.height(12.dp))
            AboutSection(
                title = stringResource(R.string.about_disclaimer_title),
                text = stringResource(R.string.about_disclaimer_text),
                tint = Color(0xFFFFF6E0),
                borderColor = Color(0xFFF0D9A6),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = stringResource(R.string.about_done),
                onClick = vm::handleBack,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AboutSection(
    title: String,
    text: String,
    tint: Color = Color.White,
    borderColor: Color = CardBorder,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = tint,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF344054))
        }
    }
}

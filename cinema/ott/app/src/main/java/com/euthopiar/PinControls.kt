package com.euthopiar

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.DockBareIcon
import com.euthopiar.ui.player.PlaybackLanguageOptions
import com.euthopiar.ui.player.PlayerSidePanelType
import com.euthopiar.ui.player.PlayerUiState
import androidx.compose.ui.res.stringResource

private val LocalPins = compositionLocalOf<PlaybackPins?> { null }
private val LocalPinAction = compositionLocalOf<(PinKind, String) -> Unit> { { _, _ -> } }

/** One observer shared by the entire visible drawer. The view model owns pending writes. */
@Composable
internal fun PinPanel(onChange: (PinKind, String) -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val repo = remember(context) { PreferencesRepository.getInstance(context) }
    val pins by repo.playbackPins.collectAsState(initial = null)
    CompositionLocalProvider(LocalPins provides pins, LocalPinAction provides onChange, content = content)
}

/** Use sibling targets so tapping Pin cannot also switch streams or dismiss the drawer. */
@Composable
internal fun PinRow(kind: PinKind, value: String?, content: @Composable () -> Unit) {
    if (value == null) {
        content()
        return
    }
    val pins = LocalPins.current
    val selectedValue = when (kind) {
        PinKind.AUDIO -> pins?.audio
        PinKind.CAPTION -> pins?.caption
        PinKind.SERVER -> pins?.server
    }
    val pinned = value.equals(selectedValue, ignoreCase = true)
    val label = when (kind) {
        PinKind.AUDIO -> PlaybackLanguageOptions.labelForAudio(value) + " audio"
        PinKind.CAPTION -> if (value == "off") "captions off" else PlaybackLanguageOptions.labelForSubtitle(value) + " captions"
        PinKind.SERVER -> PlaybackPins.serverLabel(value) + " server"
    }
    val action = if (pinned) "Unpin $label" else "Pin $label for future playback"
    val onChange = LocalPinAction.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { content() }
        Box(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp)
                .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .semantics { selected = pinned; contentDescription = action }
                .clickable(enabled = pins != null, role = Role.Button, onClickLabel = action) {
                    onChange(kind, if (pinned) (if (kind == PinKind.SERVER) "" else "auto") else value)
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.widthIn(min = 52.dp)
                    .background(if (pinned) Color.White else Color.White.copy(alpha = .08f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = .22f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (pinned) "Pinned" else "Pin",
                    color = if (pinned) Color.Black else Color.White,
                    fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1
                )
            }
        }
    }
}

/** In normal playback the dock owns CC. When it fades, keep a single accessible target in a safe corner. */
@Composable
internal fun CaptionShortcut(
    state: PlayerUiState, covered: Boolean, modifier: Modifier = Modifier, onOpen: () -> Unit
) {
    if (!LocalEffects.current.on("alwaysCaption") || covered || state.controlsVisible ||
        state.isScreenLocked || state.isLoading || state.isScrubbing || state.isFastForwarding2x ||
        state.userError != null || state.pendingCloudStreamWarning != null ||
        state.activeSidePanel != PlayerSidePanelType.NONE) return
    Box(modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
        DockBareIcon(
            iconRes = R.drawable.myott_ic_player_subtitles,
            contentDescription = stringResource(R.string.myott_player_subtitles_desc),
            hasDot = state.selectedSubtitle.id != "off",
            onClick = onOpen
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MeeVisionButton() {
    val host = LocalContext.current
    Box(Modifier.heightIn(min=44.dp).clip(CircleShape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x5c787e94),Color(0x4d10101e))))
        .border(1.dp, Color.White.copy(alpha=.32f), CircleShape)
        .combinedClickable(onClickLabel="Adaptive Colour Grade",onLongClickLabel="Open MeeVision",
            onLongClick={HostHooks.vision.accept(host)}, onClick={HostHooks.adaptive.accept(host)})
        .padding(horizontal=14.dp), contentAlignment=Alignment.Center) {
        Text("Adaptive Colour Grade", color=Color.White, fontSize=13.sp, maxLines=1)
    }
}

package com.nivak.player.ui.listentogether

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import java.io.ByteArrayOutputStream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.data.listentogether.JoinRequest
import com.nivak.player.data.listentogether.ListenTogetherConnectionState
import com.nivak.player.data.listentogether.ListenTogetherRole
import com.nivak.player.data.listentogether.ListenTogetherRoomTab
import com.nivak.player.data.listentogether.ListenTogetherUiState
import com.nivak.player.data.listentogether.ListenTrack
import com.nivak.player.data.listentogether.RoomCodeGenerator
import com.nivak.player.data.listentogether.RoomMember
import com.nivak.player.data.listentogether.RoomMemberStatus
import com.nivak.player.data.listentogether.RoomMessage
import com.nivak.player.data.listentogether.SyncStartState
import com.nivak.player.data.listentogether.TrackSuggestion
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.RoomInviteRecord
import com.nivak.player.data.social.SocialUiState
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.SOCIAL_AVATAR_PRESETS
import com.nivak.player.ui.components.SocialUserAvatar
import com.nivak.player.ui.components.UserProfileDetailSheet
import com.nivak.player.ui.components.encodeSocialAvatarBase64
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.components.presenceStatusColor
import com.nivak.player.ui.theme.AnimatedFluidArtworkBackdrop
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Immutable
data class ListenTogetherActions(
    val onUpdateProfile: (String, String) -> Unit = { _, _ -> },
    val onCreateRoom: (String?, String?, String?) -> Unit = { _, _, _ -> },
    val onJoinRoom: (String, String?, String?) -> Unit = { _, _, _ -> },
    val onJoinFromInvite: (RoomInviteRecord) -> Unit = {},
    val onDismissInvite: (String) -> Unit = {},
    val onInviteFriend: (SocialUserProfile) -> Unit = {},
    val onRejoinLastRoom: () -> Unit = {},
    val onCancelApprovalWait: () -> Unit = {},
    val onLeaveRoom: () -> Unit = {},
    val onToggleSyncStart: (Boolean) -> Unit = {},
    val onToggleRequireApproval: (Boolean) -> Unit = {},
    val onStartWithoutWaiting: () -> Unit = {},
    val onApproveJoinRequest: (String) -> Unit = {},
    val onRejectJoinRequest: (String) -> Unit = {},
    val onKickMember: (String) -> Unit = {},
    val onBlockMember: (String) -> Unit = {},
    val onTransferHost: (String) -> Unit = {},
    val onAcceptSuggestion: (TrackSuggestion, playNow: Boolean) -> Unit = { _, _ -> },
    val onDeclineSuggestion: (String) -> Unit = {},
    val onSendMessage: (String, List<RoomMember>, RoomMessage?) -> Unit = { _, _, _ -> },
    val onAcceptChatTrack: (ListenTrack, playNow: Boolean) -> Unit = { _, _ -> },
    val onSelectRoomTab: (ListenTogetherRoomTab) -> Unit = {},
    val onSetScreenVisible: (Boolean) -> Unit = {},
    val onSearchTracksToSuggest: suspend (String) -> List<ListenTrack> = { emptyList() },
    val onSuggestTrack: (ListenTrack, String) -> Unit = { _, _ -> },
    val onToggleGuestLocalPause: () -> Unit = {},
    val onResyncGuest: () -> Unit = {},
    val onSetBluetoothOffsetMs: (Int) -> Unit = {},
    val onClearMessage: () -> Unit = {},
    val onOpenFullPlayer: () -> Unit = {},
    val onLookupUserProfile: suspend (friendId: String, uid: String, name: String, avatar: String) -> SocialUserProfile? = { _, _, _, _ -> null },
    val onAddFriend: (SocialUserProfile) -> Unit = {},
    val onRemoveFriend: (String) -> Unit = {},
    val onShowMessage: (String) -> Unit = {}
)

@Composable
fun ListenTogetherScreen(
    state: ListenTogetherUiState,
    socialState: SocialUiState = SocialUiState(),
    defaultDisplayName: String,
    currentSongArtworkUrl: String? = null,
    actions: ListenTogetherActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    DisposableEffect(Unit) {
        actions.onSetScreenVisible(true)
        onDispose { actions.onSetScreenVisible(false) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Listen Together",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (state.isInRoom) {
                OutlinedButton(
                    onClick = actions.onLeaveRoom,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Leave",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        val phase = when {
            state.isInRoom -> "ROOM"
            state.connectionState == ListenTogetherConnectionState.WAITING_APPROVAL -> "WAITING"
            else -> "LANDING"
        }

        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            },
            label = "listen_together_phase",
            modifier = Modifier.fillMaxSize()
        ) { currentPhase ->
            when (currentPhase) {
                "WAITING" -> {
                    WaitingForApprovalContent(
                        roomCode = state.roomCode,
                        hostName = state.meta.hostName,
                        onCancel = actions.onCancelApprovalWait
                    )
                }
                "ROOM" -> {
                    ActiveRoomContent(
                        state = state,
                        socialState = socialState,
                        currentSongArtworkUrl = currentSongArtworkUrl,
                        actions = actions,
                        onCopyCode = {
                            clipboard.setText(AnnotatedString(state.roomCode))
                        },
                        onShareCode = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Join my Listen Together room on Nivak Player! Room code: ${state.roomCode}"
                                )
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share room code"))
                        }
                    )
                }
                else -> {
                    LandingContent(
                        state = state,
                        socialState = socialState,
                        defaultDisplayName = defaultDisplayName,
                        actions = actions
                    )
                }
            }
        }
    }
}

@Composable
private fun LandingContent(
    state: ListenTogetherUiState,
    socialState: SocialUiState,
    defaultDisplayName: String,
    actions: ListenTogetherActions
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    var joinCode by remember { mutableStateOf("") }
    var roomNameInput by remember { mutableStateOf("") }
    var displayName by remember(defaultDisplayName, state.selfName, socialState.selfDisplayName) {
        mutableStateOf(
            state.selfName
                .ifBlank { socialState.selfDisplayName }
                .ifBlank { defaultDisplayName }
                .ifBlank { "Listener" }
        )
    }
    var selectedAvatar by remember(state.selfAvatar, socialState.selfAvatar) {
        mutableStateOf(state.selfAvatar.ifBlank { socialState.selfAvatar })
    }
    val validJoinCode = RoomCodeGenerator.isValidCode(joinCode)
    val isCooldownLocked = state.cooldownRemainingMs > 0L

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = encodeSocialAvatarBase64(context, uri)
            if (encoded != null) {
                selectedAvatar = encoded
                actions.onUpdateProfile(displayName, encoded)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (socialState.pendingRoomInvites.isNotEmpty()) {
            items(socialState.pendingRoomInvites, key = { "lt_inv_${it.id}" }) { inv ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.accent.copy(alpha = 0.14f))
                        .border(0.8.dp, tokens.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ListenTogetherAvatar(name = inv.fromName, avatar = inv.fromAvatar, size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Invite: ${inv.roomName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "From ${inv.fromName} • Join without code",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                    Button(
                        onClick = { actions.onJoinFromInvite(inv) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Join")
                    }
                    IconButton(onClick = { actions.onDismissInvite(inv.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Dismiss", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        if (!state.firebaseConfigured) {
            item(key = "fb_setup") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.8.dp, tokens.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Firebase setup needed",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Place google-services.json in app/ with Realtime Database (Singapore) & Anonymous Auth enabled, then rebuild.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            item(key = "lt_err") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .clickable(onClick = actions.onClearMessage)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (state.savedLastRoomCode.isNotBlank() && RoomCodeGenerator.isValidCode(state.savedLastRoomCode)) {
            item(key = "rejoin") {
                OutlinedButton(
                    onClick = actions.onRejoinLastRoom,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Rejoin room ${state.savedLastRoomCode}")
                }
            }
        }

        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Listen in sync with friends",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Each phone streams its own audio while staying synced together.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        item(key = "name_input") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ListenTogetherAvatar(
                        name = displayName,
                        avatar = selectedAvatar,
                        size = 52.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(28) },
                        label = { Text("Your room name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.divider,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Initials option
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (selectedAvatar.isBlank()) 2.dp else 1.dp,
                                color = if (selectedAvatar.isBlank()) tokens.accent else tokens.divider,
                                shape = CircleShape
                            )
                            .clickable {
                                selectedAvatar = ""
                                actions.onUpdateProfile(displayName, "")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "L",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                    }

                    AVATAR_PRESETS.forEachIndexed { idx, preset ->
                        val token = "preset:$idx:${preset.emoji}"
                        val isPicked = selectedAvatar == token
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(preset.colors))
                                .border(
                                    width = if (isPicked) 2.dp else 0.dp,
                                    color = if (isPicked) tokens.textPrimary else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedAvatar = token
                                    actions.onUpdateProfile(displayName, token)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = preset.emoji, fontSize = 16.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item(key = "create_btn") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = roomNameInput,
                    onValueChange = { roomNameInput = it.take(36) },
                    label = { Text("Room name (optional)") },
                    placeholder = { Text("${displayName.ifBlank { "Host" }}'s Room") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.divider,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { actions.onCreateRoom(displayName, selectedAvatar, roomNameInput) },
                    enabled = !state.isBusy && !isCooldownLocked,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (state.isBusy && state.connectionState == ListenTogetherConnectionState.CONNECTING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = tokens.onAccent,
                            strokeWidth = 2.dp
                        )
                    } else if (isCooldownLocked) {
                        val mins = (state.cooldownRemainingMs / 60_000L).coerceAtLeast(0L)
                        val secs = ((state.cooldownRemainingMs % 60_000L) / 1000L).coerceAtLeast(0L)
                        Text(
                            text = "Cooldown: ${mins}m ${secs}s",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "Create room",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = if (isCooldownLocked) {
                        "Limit reached (5 rooms/hour). Wait 1 hour before creating another."
                    } else {
                        "${state.remainingRoomCreates} of 5 room creations left this hour"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCooldownLocked) MaterialTheme.colorScheme.error else tokens.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item(key = "join_section") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Join room",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = RoomCodeGenerator.normalizeInput(it) },
                    placeholder = { Text("Enter 6-character code (e.g. A7K9P2)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (validJoinCode && !state.isBusy) {
                                actions.onJoinRoom(joinCode, displayName, selectedAvatar)
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.divider,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { actions.onJoinRoom(joinCode, displayName, selectedAvatar) },
                    enabled = validJoinCode && !state.isBusy,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "Join room",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }
}

@Composable
private fun WaitingForApprovalContent(
    roomCode: String,
    hostName: String,
    onCancel: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(color = tokens.accent)
            Text(
                text = roomCode,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
                color = tokens.textPrimary
            )
            Text(
                text = "Waiting for ${hostName.ifBlank { "host" }} to approve…",
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Cancel")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveRoomContent(
    state: ListenTogetherUiState,
    socialState: SocialUiState,
    currentSongArtworkUrl: String? = null,
    actions: ListenTogetherActions,
    onCopyCode: () -> Unit,
    onShareCode: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val isHost = state.role == ListenTogetherRole.HOST
    val scope = rememberCoroutineScope()
    var showSuggestSheet by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var inspectedChatUser by remember { mutableStateOf<SocialUserProfile?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Error / Status Banner
        AnimatedVisibility(
            visible = !state.errorMessage.isNullOrBlank() || !state.statusBanner.isNullOrBlank(),
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            val isError = !state.errorMessage.isNullOrBlank()
            val bannerText = state.errorMessage ?: state.statusBanner.orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        else tokens.accent.copy(alpha = 0.14f)
                    )
                    .border(
                        0.75.dp,
                        if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else tokens.accent.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = actions.onClearMessage, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss", tint = tokens.textMuted, modifier = Modifier.size(15.dp))
                }
            }
        }

        // Top 2 Sections Switcher: Overview | Chat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.surfaceElevated)
                .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val tabs = listOf(
                ListenTogetherRoomTab.OVERVIEW to "Overview",
                ListenTogetherRoomTab.CHAT to "Chat"
            )
            tabs.forEach { (tab, label) ->
                val selected = state.selectedRoomTab == tab
                val bgColor by animateColorAsState(
                    targetValue = if (selected) tokens.accent else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "lt_tab_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) tokens.onAccent else tokens.textSecondary,
                    animationSpec = tween(180),
                    label = "lt_tab_fg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { actions.onSelectRoomTab(tab) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fgColor
                        )
                        if (tab == ListenTogetherRoomTab.CHAT && state.hasUnreadMention && !selected) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                        } else if (tab == ListenTogetherRoomTab.CHAT && state.messages.isNotEmpty() && !selected) {
                            Text(
                                text = "${state.messages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = state.selectedRoomTab,
            transitionSpec = {
                val toChat = targetState == ListenTogetherRoomTab.CHAT
                val enterSlide = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                ) { full -> if (toChat) full / 5 else -full / 5 } + fadeIn(tween(200))
                val exitSlide = slideOutHorizontally(
                    animationSpec = tween(170)
                ) { full -> if (toChat) -full / 6 else full / 6 } + fadeOut(tween(150))
                enterSlide togetherWith exitSlide
            },
            label = "room_tab_content",
            modifier = Modifier.weight(1f)
        ) { currentTab ->
            when (currentTab) {
                ListenTogetherRoomTab.OVERVIEW -> {
                    OverviewRoomTab(
                        state = state,
                        isHost = isHost,
                        actions = actions,
                        onCopyCode = onCopyCode,
                        onShareCode = onShareCode,
                        onOpenInviteSheet = { showInviteSheet = true },
                        onOpenSuggestSheet = { showSuggestSheet = true }
                    )
                }
                ListenTogetherRoomTab.CHAT -> {
                    RoomChatSection(
                        state = state,
                        isHost = isHost,
                        currentSongArtworkUrl = currentSongArtworkUrl,
                        onSendMessage = actions.onSendMessage,
                        onAcceptChatTrack = actions.onAcceptChatTrack,
                        onOpenSuggestSheet = { showSuggestSheet = true },
                        onInspectMessageSender = { msg ->
                            val fid = msg.senderFriendId.ifBlank {
                                state.members.firstOrNull { it.uid == msg.senderUid }?.friendId.orEmpty()
                            }
                            scope.launch {
                                inspectedChatUser = actions.onLookupUserProfile(
                                    fid,
                                    msg.senderUid,
                                    msg.senderName,
                                    msg.senderAvatar
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    if (showSuggestSheet) {
        RecommendSongSheet(
            currentTrack = state.playback.track,
            isHost = isHost,
            onSearch = actions.onSearchTracksToSuggest,
            onSelectTrack = { track, note ->
                actions.onSuggestTrack(track, note)
                showSuggestSheet = false
            },
            onDismiss = { showSuggestSheet = false }
        )
    }
    if (showInviteSheet && isHost) {
        InviteFriendsModalSheet(
            friends = socialState.friends,
            inviteCooldownRemainingMs = socialState.inviteCooldownRemainingMs,
            onInvite = { friend ->
                actions.onInviteFriend(friend)
                showInviteSheet = false
            },
            onDismiss = { showInviteSheet = false }
        )
    }
    inspectedChatUser?.let { chatProfile ->
        UserProfileDetailSheet(
            profile = chatProfile,
            socialState = socialState,
            onAddFriend = actions.onAddFriend,
            onRemoveFriend = actions.onRemoveFriend,
            onShowMessage = actions.onShowMessage,
            onDismiss = { inspectedChatUser = null }
        )
    }
}

@Composable
private fun OverviewRoomTab(
    state: ListenTogetherUiState,
    isHost: Boolean,
    actions: ListenTogetherActions,
    onCopyCode: () -> Unit,
    onShareCode: () -> Unit,
    onOpenInviteSheet: () -> Unit,
    onOpenSuggestSheet: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var showAdvanced by remember { mutableStateOf(false) }
    var keepWaitingOverride by remember(state.playback.syncGeneration) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Large 6-character code card with Copy / Share
        item(key = "room_code_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(0.8.dp, tokens.divider, RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.meta.roomName.isNotBlank()) {
                    Text(
                        text = state.meta.roomName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = if (isHost) "ROOM CODE • YOU ARE HOST" else "ROOM CODE • CONNECTED",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.2.sp,
                    color = tokens.accent,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.roomCode,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCopyCode,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = onShareCode,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                    if (isHost) {
                        OutlinedButton(
                            onClick = onOpenInviteSheet,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Rounded.Person, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Invite friends")
                        }
                    }
                }
            }
        }

        // Waiting for [name] / 10s host prompt banner
        item(key = "sync_wait_banner") {
            val isWaiting = state.playback.syncState == SyncStartState.WAITING_FOR_BUFFER ||
                state.playback.syncState == SyncStartState.COUNTDOWN
            AnimatedVisibility(
                visible = isWaiting,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.accent.copy(alpha = 0.12f))
                        .border(0.8.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        val msg = when {
                            state.playback.syncState == SyncStartState.COUNTDOWN ->
                                "Starting together…"
                            state.waitingForMemberNames.isNotEmpty() ->
                                "Waiting for ${state.waitingForMemberNames.joinToString(", ")}"
                            else -> "Syncing playback…"
                        }
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                    }
                    if (isHost && state.canStartWithoutWaiting && !keepWaitingOverride &&
                        state.playback.syncState == SyncStartState.WAITING_FOR_BUFFER
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = actions.onStartWithoutWaiting,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.onAccent
                                )
                            ) {
                                Text("Start without them")
                            }
                            OutlinedButton(
                                onClick = { keepWaitingOverride = true },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Keep waiting")
                            }
                        }
                    }
                }
            }
        }

        // Now Playing Card
        item(key = "now_playing") {
            val track = state.playback.track
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    .clickable(enabled = track != null) { actions.onOpenFullPlayer() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Now playing",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
                if (track == null) {
                    Text(
                        text = if (isHost) "Pick any song to start listening together" else "Waiting for host to play a song",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(
                            artworkUri = track.artworkUrl,
                            seed = "${track.title}-${track.artist}",
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val syncStatus = when {
                                state.isPausedLocally -> "Paused locally"
                                state.playback.syncState == SyncStartState.WAITING_FOR_BUFFER -> "Syncing…"
                                state.playback.syncState == SyncStartState.COUNTDOWN -> "Ready to start…"
                                !state.playback.isPlaying -> "Host paused"
                                else -> "Synced live"
                            }
                            Text(
                                text = syncStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isPausedLocally) MaterialTheme.colorScheme.error else tokens.accent
                            )
                        }
                    }
                    if (!isHost) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = actions.onToggleGuestLocalPause,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (state.isPausedLocally) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (state.isPausedLocally) "Resume" else "Pause locally")
                            }
                            OutlinedButton(
                                onClick = actions.onResyncGuest,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Re-sync")
                            }
                        }
                    }
                }
            }
        }

        // Pending Join Requests (Host only)
        if (isHost && state.joinRequests.isNotEmpty()) {
            item(key = "join_req_hdr") {
                Text(
                    text = "Join requests (${state.joinRequests.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
            }
            items(state.joinRequests, key = { "req_${it.uid}" }) { req ->
                JoinRequestRow(
                    request = req,
                    onApprove = { actions.onApproveJoinRequest(req.uid) },
                    onReject = { actions.onRejectJoinRequest(req.uid) }
                )
            }
        }

        // Members
        item(key = "members_hdr") {
            Text(
                text = "Members (${state.members.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.accent
            )
        }
        items(state.members, key = { "mem_${it.uid}" }) { member ->
            MemberRow(
                member = member,
                isRoomHost = member.uid == state.meta.hostUid,
                isSelf = member.uid == state.selfUid,
                canModerate = isHost && member.uid != state.selfUid,
                onTransferHost = { actions.onTransferHost(member.uid) },
                onKick = { actions.onKickMember(member.uid) },
                onBlock = { actions.onBlockMember(member.uid) }
            )
        }

        // Suggestions & Room Queue
        item(key = "sug_hdr") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Suggestions & Up next",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
                TextButton(onClick = onOpenSuggestSheet) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Recommend song")
                }
            }
        }

        if (state.suggestions.isEmpty() && state.queue.isEmpty()) {
            item(key = "empty_q") {
                Text(
                    text = if (isHost) "No suggestions or queued tracks yet." else "Tap \"Suggest song\" or use a song's 3-dot menu to suggest tracks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted
                )
            }
        } else {
            items(state.suggestions, key = { "sug_${it.id}" }) { sug ->
                SuggestionRow(
                    suggestion = sug,
                    isHost = isHost,
                    onPlayNow = { actions.onAcceptSuggestion(sug, true) },
                    onAddToQueue = { actions.onAcceptSuggestion(sug, false) },
                    onDecline = { actions.onDeclineSuggestion(sug.id) }
                )
            }
            items(state.queue.take(12), key = { idx -> "q_${idx.trackKey}_${idx.title}" }) { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArt(
                        artworkUri = track.artworkUrl,
                        seed = "${track.title}-${track.artist}",
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(track.artist)
                                if (track.durationMs > 0L) append(" • ${FormatUtils.formatDuration(track.durationMs)}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Two main toggles + Advanced (Bluetooth sync offset)
        item(key = "room_settings") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Room settings",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isHost) 1f else 0.55f)
                        .clickable(enabled = isHost) { actions.onToggleSyncStart(!state.meta.syncStartEnabled) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sync Start",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    NivakSwitch(
                        checked = state.meta.syncStartEnabled,
                        onCheckedChange = actions.onToggleSyncStart,
                        enabled = isHost
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isHost) 1f else 0.55f)
                        .clickable(enabled = isHost) { actions.onToggleRequireApproval(!state.meta.requireApproval) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Require approval",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    NivakSwitch(
                        checked = state.meta.requireApproval,
                        onCheckedChange = actions.onToggleRequireApproval,
                        enabled = isHost
                    )
                }

                // Advanced -> Bluetooth sync offset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Advanced",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tokens.textMuted
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BluetoothAudio, null, tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Bluetooth sync offset",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${if (state.bluetoothOffsetMs > 0) "+" else ""}${state.bluetoothOffsetMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent
                            )
                        }
                        Slider(
                            value = state.bluetoothOffsetMs.toFloat(),
                            onValueChange = { actions.onSetBluetoothOffsetMs((it / 10f).roundToInt() * 10) },
                            valueRange = -500f..500f,
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = tokens.surfaceHighest
                            )
                        )
                        if (state.bluetoothOffsetMs != 0) {
                            TextButton(
                                onClick = { actions.onSetBluetoothOffsetMs(0) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Reset to 0 ms", color = tokens.textMuted)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

@Composable
private fun JoinRequestRow(
    request: JoinRequest,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ListenTogetherAvatar(name = request.name, avatar = request.avatar, size = 32.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = request.name,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onReject, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, "Reject", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onApprove, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Check, "Approve", tint = tokens.accent, modifier = Modifier.size(18.dp))
            }
        }
}

@Composable
private fun MemberRow(
    member: RoomMember,
    isRoomHost: Boolean,
    isSelf: Boolean,
    canModerate: Boolean,
    onTransferHost: () -> Unit,
    onKick: () -> Unit,
    onBlock: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (member.isOnline) 1f else 0.5f)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ListenTogetherAvatar(
            name = member.name,
            avatar = member.avatar,
            size = 38.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = buildString {
                    append(member.name)
                    if (isSelf) append(" (You)")
                },
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val statusText = buildString {
                append(if (isRoomHost) "Host" else "Listener")
                append(" • ")
                append(
                    when {
                        !member.isOnline -> "Reconnecting…"
                        member.status == RoomMemberStatus.PAUSED_LOCAL -> "Paused"
                        member.status == RoomMemberStatus.BUFFERING -> "Buffering…"
                        else -> "Synced"
                    }
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isRoomHost) tokens.accent else tokens.textMuted
            )
        }
        if (canModerate) {
            Box {
                IconButton(onClick = { expanded = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreVert, "Member options", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Make host") },
                        onClick = { expanded = false; onTransferHost() }
                    )
                    DropdownMenuItem(
                        text = { Text("Kick") },
                        onClick = { expanded = false; onKick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Ban from room", color = MaterialTheme.colorScheme.error) },
                        onClick = { expanded = false; onBlock() }
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(
    suggestion: TrackSuggestion,
    isHost: Boolean,
    onPlayNow: () -> Unit,
    onAddToQueue: () -> Unit,
    onDecline: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = suggestion.track.artworkUrl,
            seed = "${suggestion.track.title}-${suggestion.track.artist}",
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.size(42.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = suggestion.track.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${suggestion.track.artist} • by ${suggestion.suggestedByName}",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isHost) {
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                        .pressableScale(0.88f)
                        .clickable(onClick = onPlayNow),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, "Play now", tint = tokens.onAccent, modifier = Modifier.size(19.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tokens.iconCircleBg)
                        .pressableScale(0.88f)
                        .clickable(onClick = onAddToQueue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, "Add to queue", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Transparent)
                        .clickable(onClick = onDecline),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, "Dismiss", tint = tokens.textMuted, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

private val AVATAR_PRESETS = SOCIAL_AVATAR_PRESETS

@Composable
private fun ListenTogetherAvatar(
    name: String,
    avatar: String,
    size: Dp
) {
    SocialUserAvatar(name = name, avatar = avatar, size = size)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteFriendsModalSheet(
    friends: List<SocialUserProfile>,
    inviteCooldownRemainingMs: Long,
    onInvite: (SocialUserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cooldownSec = if (inviteCooldownRemainingMs > 0L) {
        ((inviteCooldownRemainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    } else 0
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Invite friends",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                if (cooldownSec > 0) {
                    Text(
                        text = "Cooldown: ${cooldownSec}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (friends.isEmpty()) {
                Text(
                    text = "Add friends by their 9-digit ID in the Friends tab to invite them directly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(friends, key = { it.friendId }) { friend ->
                        val isDnd = friend.effectiveStatus == FriendPresenceStatus.DND
                        val inOtherRoom = friend.isInAnotherRoomVisible
                        val canInvite = friend.canBeInvited && cooldownSec == 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.background.copy(alpha = 0.5f))
                                .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SocialUserAvatar(
                                name = friend.displayName,
                                avatar = friend.avatar,
                                size = 42.dp,
                                status = friend.effectiveStatus
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = friend.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = when {
                                    isDnd -> "Do Not Disturb (invites blocked)"
                                    inOtherRoom -> "In room: ${friend.activeRoomName.ifBlank { friend.activeRoomCode }}"
                                    else -> friend.effectiveStatus.label
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isDnd) Color(0xFFEF4444) else tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onInvite(friend) },
                                enabled = canInvite,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    when {
                                        isDnd -> "DND"
                                        inOtherRoom -> "In room"
                                        cooldownSec > 0 -> "${cooldownSec}s"
                                        else -> "Invite"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val CHAT_USER_PALETTE = listOf(
    Color(0xFF4ADE80), // Mint green
    Color(0xFF38BDF8), // Sky blue
    Color(0xFFF472B6), // Rose pink
    Color(0xFFFBBF24), // Amber gold
    Color(0xFFA78BFA), // Soft lavender
    Color(0xFFFB7185), // Coral
    Color(0xFF2DD4BF), // Teal
    Color(0xFF60A5FA)  // Periwinkle
)

private fun memberNameColor(uid: String): Color {
    val idx = abs(uid.hashCode()) % CHAT_USER_PALETTE.size
    return CHAT_USER_PALETTE[idx]
}

@Composable
private fun RoomChatSection(
    state: ListenTogetherUiState,
    isHost: Boolean,
    currentSongArtworkUrl: String?,
    onSendMessage: (String, List<RoomMember>, RoomMessage?) -> Unit,
    onAcceptChatTrack: (ListenTrack, playNow: Boolean) -> Unit,
    onOpenSuggestSheet: () -> Unit,
    onInspectMessageSender: (RoomMessage) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var draft by remember { mutableStateOf("") }
    var taggedMembers by remember { mutableStateOf<List<RoomMember>>(emptyList()) }
    var replyingTo by remember { mutableStateOf<RoomMessage?>(null) }
    var showTagBar by remember { mutableStateOf(false) }

    val otherMembers = remember(state.members, state.selfUid) {
        state.members.filter { it.uid != state.selfUid }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val spamSec = if (state.chatCooldownRemainingMs > 0L) {
        ceil(state.chatCooldownRemainingMs / 1000.0).toInt().coerceAtLeast(1)
    } else 0
    val chatArtwork = state.playback.track?.artworkUrl ?: currentSongArtworkUrl
    val seedTitle = state.playback.track?.title ?: state.roomCode

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedFluidArtworkBackdrop(
            artworkUri = chatArtwork,
            fallbackColors = fallbackGradientColors(seedTitle),
            isAnimating = true,
            darkenOverlay = 0.44f,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = if (imeVisible) 6.dp else 82.dp)
        ) {
        // Chat messages area
        if (state.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = tokens.accent.copy(alpha = 0.75f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Room chat is quiet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Say hi, @tag friends, swipe right on messages to reply, or tap the music icon to recommend a song.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    val isMentioned = state.selfUid in msg.mentionedUids ||
                        (state.selfName.isNotBlank() && msg.mentionedNames.any { it.equals(state.selfName, ignoreCase = true) }) ||
                        (state.selfUid.isNotBlank() && msg.replyToSenderUid == state.selfUid)
                    RoomMessageBubble(
                        message = msg,
                        isSelf = msg.senderUid == state.selfUid,
                        isSelfMentioned = isMentioned,
                        isHost = isHost,
                        onSwipeReply = { replyingTo = msg },
                        onTapSenderAvatar = { onInspectMessageSender(msg) },
                        onPlayTrack = { msg.attachedTrack?.let { onAcceptChatTrack(it, true) } },
                        onQueueTrack = { msg.attachedTrack?.let { onAcceptChatTrack(it, false) } },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                        )
                    )
                }
            }
        }

        // Anti-spam cooldown banner
        AnimatedVisibility(
            visible = state.isChatTimedOut,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                    .border(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Anti-spam timeout active • wait ${spamSec}s to send messages",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Replying-to preview bar
        AnimatedVisibility(
            visible = replyingTo != null,
            enter = fadeIn(tween(160)) + expandVertically(),
            exit = fadeOut(tween(140)) + shrinkVertically()
        ) {
            replyingTo?.let { target ->
                val targetColor = memberNameColor(target.senderUid)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(targetColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (target.senderUid == state.selfUid) "Replying to yourself" else "Replying to ${target.senderName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = targetColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = target.text.ifBlank { target.attachedTrack?.let { "♪ ${it.title}" } ?: "" },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Close, "Cancel reply", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // @Tag member quick chips
        AnimatedVisibility(
            visible = (showTagBar || draft.endsWith("@")) && otherMembers.isNotEmpty(),
            enter = fadeIn(tween(150)) + expandVertically(),
            exit = fadeOut(tween(130)) + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                otherMembers.forEach { m ->
                    val tagColor = memberNameColor(m.uid)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(tagColor.copy(alpha = 0.12f))
                            .border(0.75.dp, tagColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                            .clickable {
                                val cleaned = if (draft.endsWith("@")) draft.dropLast(1) else draft
                                val sep = if (cleaned.isNotEmpty() && !cleaned.endsWith(" ")) " " else ""
                                draft = "$cleaned$sep@${m.name} "
                                if (taggedMembers.none { it.uid == m.uid }) {
                                    taggedMembers = taggedMembers + m
                                }
                                showTagBar = false
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ListenTogetherAvatar(name = m.name, avatar = m.avatar, size = 18.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "@${m.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = tagColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Bottom WhatsApp-style Composer Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onOpenSuggestSheet,
                enabled = !state.isChatTimedOut,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .pressableScale(pressedScale = 0.88f)
            ) {
                Icon(Icons.Rounded.MusicNote, "Recommend song", tint = tokens.accent, modifier = Modifier.size(20.dp))
            }
            if (otherMembers.isNotEmpty()) {
                IconButton(
                    onClick = { showTagBar = !showTagBar },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (showTagBar) tokens.accent.copy(alpha = 0.16f) else tokens.iconCircleBg)
                        .pressableScale(pressedScale = 0.88f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = "Tag member",
                        tint = if (showTagBar) tokens.accent else tokens.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(400) },
                enabled = !state.isChatTimedOut,
                placeholder = {
                    Text(
                        if (state.isChatTimedOut) "Timed out (${spamSec}s)…" else "Message room…",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draft.isNotBlank() && !state.isChatTimedOut) {
                            onSendMessage(draft, taggedMembers, replyingTo)
                            draft = ""
                            taggedMembers = emptyList()
                            replyingTo = null
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.surfaceElevated,
                    unfocusedContainerColor = tokens.surfaceElevated,
                    disabledContainerColor = tokens.surfaceElevated.copy(alpha = 0.5f),
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.divider,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            val canSend = draft.isNotBlank() && !state.isChatTimedOut
            IconButton(
                onClick = {
                    if (canSend) {
                        onSendMessage(draft, taggedMembers, replyingTo)
                        draft = ""
                        taggedMembers = emptyList()
                        replyingTo = null
                    }
                },
                enabled = canSend,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (canSend) tokens.accent else tokens.iconCircleBg)
                    .pressableScale(pressedScale = 0.88f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send",
                    tint = if (canSend) tokens.onAccent else tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        }
    }
}

@Composable
private fun RoomMessageBubble(
    message: RoomMessage,
    isSelf: Boolean,
    isSelfMentioned: Boolean,
    isHost: Boolean,
    onSwipeReply: () -> Unit,
    onTapSenderAvatar: () -> Unit,
    onPlayTrack: () -> Unit,
    onQueueTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val maxSwipePx = with(density) { 74.dp.toPx() }
    val triggerSwipePx = with(density) { 48.dp.toPx() }
    val swipeOffset = remember(message.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var triggeredThisDrag by remember { mutableStateOf(false) }

    val senderColor = memberNameColor(message.senderUid)
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isSelf) 18.dp else 5.dp,
        bottomEnd = if (isSelf) 5.dp else 18.dp
    )
    val bubbleBg = when {
        isSelf -> tokens.accent.copy(alpha = 0.18f)
        isSelfMentioned -> tokens.accent.copy(alpha = 0.11f)
        else -> tokens.surfaceElevated
    }
    val bubbleBorder = when {
        isSelfMentioned -> tokens.accent.copy(alpha = 0.65f)
        isSelf -> tokens.accent.copy(alpha = 0.35f)
        else -> tokens.divider
    }
    val timeLabel = remember(message.createdAt) {
        if (message.createdAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
        } else ""
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onDragStart = { triggeredThisDrag = false },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (swipeOffset.value + dragAmount).coerceIn(0f, maxSwipePx)
                        if (!triggeredThisDrag && next >= triggerSwipePx) {
                            triggeredThisDrag = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        scope.launch { swipeOffset.snapTo(next) }
                    },
                    onDragEnd = {
                        if (swipeOffset.value >= triggerSwipePx) {
                            onSwipeReply()
                        }
                        scope.launch {
                            swipeOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.68f,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            swipeOffset.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                )
            }
    ) {
        val replyReveal = (swipeOffset.value / triggerSwipePx).coerceIn(0f, 1f)
        if (replyReveal > 0.05f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(30.dp)
                    .alpha(replyReveal)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Reply,
                    contentDescription = "Reply",
                    tint = tokens.accent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffset.value.roundToInt(), 0) },
            horizontalArrangement = if (isSelf) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isSelf) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .pressableScale(0.9f)
                        .clickable(onClick = onTapSenderAvatar)
                ) {
                    ListenTogetherAvatar(
                        name = message.senderName,
                        avatar = message.senderAvatar,
                        size = 32.dp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .border(0.75.dp, bubbleBorder, bubbleShape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!isSelf) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = senderColor
                    )
                }

                if (message.replyToId.isNotBlank()) {
                    val replyAccent = memberNameColor(message.replyToSenderUid)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.background.copy(alpha = 0.45f))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(replyAccent)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Column {
                            Text(
                                text = message.replyToSenderName.ifBlank { "Reply" },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = replyAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (message.replyToText.isNotBlank()) {
                                Text(
                                    text = message.replyToText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    val styled = buildAnnotatedString {
                        val words = message.text.split(' ')
                        words.forEachIndexed { i, w ->
                            if (i > 0) append(' ')
                            val isMention = w.startsWith("@") && w.length > 1
                            if (isMention) {
                                withStyle(SpanStyle(color = tokens.accent, fontWeight = FontWeight.SemiBold)) {
                                    append(w)
                                }
                            } else {
                                append(w)
                            }
                        }
                    }
                    Text(
                        text = styled,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                }

                // Rectangular Recommended Song card inside chat
                message.attachedTrack?.let { tr ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.background.copy(alpha = 0.65f))
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(
                                artworkUri = tr.artworkUrl,
                                seed = "${tr.title}-${tr.artist}",
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tr.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isHost) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.accent)
                                        .pressableScale(0.95f)
                                        .clickable(onClick = onPlayTrack),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = tokens.onAccent, modifier = Modifier.size(17.dp))
                                        Text(
                                            text = "Play",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.onAccent,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.iconCircleBg)
                                        .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                                        .pressableScale(0.95f)
                                        .clickable(onClick = onQueueTrack),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, null, tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Queue",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = tokens.textMuted,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }

            if (isSelf) {
                Spacer(modifier = Modifier.width(8.dp))
                ListenTogetherAvatar(
                    name = message.senderName,
                    avatar = message.senderAvatar,
                    size = 28.dp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecommendSongSheet(
    currentTrack: ListenTrack?,
    isHost: Boolean,
    onSearch: suspend (String) -> List<ListenTrack>,
    onSelectTrack: (ListenTrack, String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<ListenTrack>>(emptyList()) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(280L)
        results = onSearch(q)
        isSearching = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Recommend a song",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            Text(
                text = if (isHost) {
                    "Share a song card in room chat — tapping a track will NOT interrupt current playback."
                } else {
                    "Pick any song to recommend in room chat. Only the host starts playback when tapped."
                },
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search song or artist…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = tokens.textMuted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, "Clear", tint = tokens.textMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.background.copy(alpha = 0.45f),
                    unfocusedContainerColor = tokens.background.copy(alpha = 0.45f),
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.divider,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            } else if (results.isEmpty()) {
                if (query.trim().length >= 2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching songs found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textMuted
                        )
                    }
                } else if (currentTrack != null) {
                    Text(
                        text = "Currently playing",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    RecommendTrackPickerRow(
                        track = currentTrack,
                        onSelect = { onSelectTrack(currentTrack, "") }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(results, key = { it.trackKey + it.videoId }) { tr ->
                        RecommendTrackPickerRow(
                            track = tr,
                            onSelect = { onSelectTrack(tr, "") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendTrackPickerRow(
    track: ListenTrack,
    onSelect: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.background.copy(alpha = 0.5f))
            .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
            .pressableScale(0.98f)
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = track.artworkUrl,
            seed = "${track.title}-${track.artist}",
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.size(46.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Recommend",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.onAccent,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.accent)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

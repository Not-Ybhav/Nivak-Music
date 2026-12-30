package com.nivak.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nivak.player.data.social.FriendIdHelper
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.SocialUiState
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.ui.theme.NivakThemeTokens
import java.io.ByteArrayOutputStream

data class SocialAvatarPresetSpec(val emoji: String, val colors: List<Color>)

val SOCIAL_AVATAR_PRESETS = listOf(
    SocialAvatarPresetSpec("🎧", listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))),
    SocialAvatarPresetSpec("🔥", listOf(Color(0xFFEF4444), Color(0xFFF97316))),
    SocialAvatarPresetSpec("🌙", listOf(Color(0xFF0EA5E9), Color(0xFF3B82F6))),
    SocialAvatarPresetSpec("🌿", listOf(Color(0xFF10B981), Color(0xFF14B8A6))),
    SocialAvatarPresetSpec("✨", listOf(Color(0xFFF59E0B), Color(0xFFEAB308))),
    SocialAvatarPresetSpec("💜", listOf(Color(0xFFEC4899), Color(0xFFA855F7))),
    SocialAvatarPresetSpec("🎵", listOf(Color(0xFF06B6D4), Color(0xFF6366F1))),
    SocialAvatarPresetSpec("⚡", listOf(Color(0xFFFB7185), Color(0xFFF43F5E)))
)

fun presenceStatusColor(status: FriendPresenceStatus): Color = when (status) {
    FriendPresenceStatus.ONLINE -> Color(0xFF22C55E)      // Green
    FriendPresenceStatus.OFFLINE -> Color(0xFFEAB308)     // Golden-Yellow
    FriendPresenceStatus.DND -> Color(0xFFEF4444)         // Red
    FriendPresenceStatus.INVISIBLE -> Color(0xFF9CA3AF)   // Grey
}

@Composable
fun SocialUserAvatar(
    name: String,
    avatar: String,
    size: Dp,
    status: FriendPresenceStatus? = null,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val decodedBitmap = remember(avatar) {
        if (avatar.startsWith("data:image/") && avatar.contains("base64,")) {
            runCatching {
                val b64 = avatar.substringAfter("base64,")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    Box(modifier = modifier.size(size)) {
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .border(0.75.dp, tokens.divider, CircleShape)
                )
            }
            avatar.startsWith("http") -> {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .border(0.75.dp, tokens.divider, CircleShape)
                )
            }
            avatar.startsWith("preset:") -> {
                val parts = avatar.split(':')
                val idx = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val preset = SOCIAL_AVATAR_PRESETS.getOrElse(idx) { SOCIAL_AVATAR_PRESETS.first() }
                val emoji = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: preset.emoji
                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(preset.colors)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = (size.value * 0.48f).sp)
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(tokens.iconCircleBg),
                    contentAlignment = Alignment.Center
                ) {
                    val ch = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "L"
                    Text(
                        text = ch,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
            }
        }

        if (status != null) {
            val dotSize = (size * 0.28f).coerceIn(10.dp, 16.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(tokens.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(presenceStatusColor(status))
            )
        }
    }
}

fun encodeSocialAvatarBase64(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
            val side = minOf(raw.width, raw.height)
            val x = (raw.width - side) / 2
            val y = (raw.height - side) / 2
            val cropped = Bitmap.createBitmap(raw, x, y, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, 96, 96, true)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (cropped !== raw) cropped.recycle()
            if (scaled !== cropped) scaled.recycle()
            raw.recycle()
            "data:image/jpeg;base64,$b64"
        }
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileDetailSheet(
    profile: SocialUserProfile,
    socialState: SocialUiState,
    onAddFriend: (SocialUserProfile) -> Unit,
    onRemoveFriend: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isSelf = (profile.friendId.isNotBlank() && profile.friendId == socialState.selfFriendId) ||
        (profile.ownerUid.isNotBlank() && profile.ownerUid == socialState.selfUid)
    val isFriend = profile.friendId.isNotBlank() && socialState.friends.any { it.friendId == profile.friendId }
    val isPendingSent = profile.friendId.isNotBlank() && profile.friendId in socialState.outgoingRequestIds
    val hasValidFriendId = FriendIdHelper.isValidFriendId(profile.friendId)
    val statusColor = presenceStatusColor(profile.effectiveStatus)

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
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SocialUserAvatar(
                    name = profile.displayName,
                    avatar = profile.avatar,
                    size = 66.dp,
                    status = profile.effectiveStatus
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = profile.effectiveStatus.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (hasValidFriendId) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .clickable {
                                    clipboard.setText(AnnotatedString(profile.friendId))
                                    onShowMessage("Copied Friend ID ${profile.friendId}")
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = tokens.accent, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "ID: ${profile.friendId}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.accent
                            )
                        }
                    } else {
                        Text(
                            text = "Guest profile (no 9-digit Friend ID linked)",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                }
            }

            if (profile.isInAnotherRoomVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.accent.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Group, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "In room: ${profile.activeRoomName.ifBlank { profile.activeRoomCode }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                }
            } else if ((profile.effectiveStatus == FriendPresenceStatus.ONLINE || profile.effectiveStatus == FriendPresenceStatus.DND) && profile.nowPlaying != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.background.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = profile.nowPlaying.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = profile.nowPlaying.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isSelf && hasValidFriendId) {
                when {
                    isFriend -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onRemoveFriend(profile.friendId)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Text("Remove friend", color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Friends")
                            }
                        }
                    }
                    isPendingSent -> {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = false,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Friend request sent")
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                onAddFriend(profile)
                                onDismiss()
                            },
                            enabled = socialState.selfFriendId.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (socialState.selfFriendId.isBlank()) "Sign in with Google to add friends" else "Add friend",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.nivak.player.ui.friends

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.nivak.player.ui.theme.LocalDynamicSongPalette
import com.nivak.player.ui.theme.LocalHasGlobalAmbientBg
import com.nivak.player.ui.theme.LocalScrollCurveViewport
import com.nivak.player.ui.theme.rememberScrollCurveViewport
import com.nivak.player.ui.theme.scrollCurveItem
import com.nivak.player.ui.theme.scrollCurveViewport
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.social.FriendIdHelper
import com.nivak.player.data.social.FriendNowPlaying
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.FriendRequestRecord
import com.nivak.player.data.social.RoomInvitePolicy
import com.nivak.player.data.social.RoomInviteRecord
import com.nivak.player.data.social.SocialFriendsTab
import com.nivak.player.data.social.SocialUiState
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.SocialUserAvatar
import com.nivak.player.ui.components.UserProfileDetailSheet
import com.nivak.player.ui.components.presenceStatusColor
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    state: SocialUiState,
    onSelectTab: (SocialFriendsTab) -> Unit,
    onSearchById: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSendFriendRequest: (String, SocialUserProfile?) -> Unit,
    onAcceptFriendRequest: (FriendRequestRecord) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onCancelOutgoingRequest: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onSetStatus: (FriendPresenceStatus) -> Unit,
    onPlayFriendTrack: (FriendNowPlaying) -> Unit,
    onJoinRoomInvite: (RoomInviteRecord) -> Unit,
    onDismissRoomInvite: (String) -> Unit,
    onLookupProfile: suspend (friendId: String, uid: String, name: String, avatar: String) -> SocialUserProfile?,
    onOpenProfileSettings: () -> Unit,
    onClearBanner: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val songPalette = LocalDynamicSongPalette.current
    val glowAccent by animateColorAsState(
        targetValue = songPalette.getOrElse(0) { tokens.accent },
        animationSpec = tween(600),
        label = "friends_glow"
    )
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val hasAmbient = LocalHasGlobalAmbientBg.current
    val viewport = rememberScrollCurveViewport()
    var idQuery by remember { mutableStateOf("") }
    var inspectedProfile by remember { mutableStateOf<SocialUserProfile?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasAmbient) Color.Transparent else tokens.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to glowAccent.copy(alpha = if (tokens.isDark) 0.16f else 0.11f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.08f),
                    radius = size.width * 0.95f
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.5f, size.height * 0.08f)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.surfaceElevated)
                    .border(0.8.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Friends",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onOpenProfileSettings,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("Edit Profile", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }

        // Top 2 Sections Switcher: Friends | Pending
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.surfaceElevated)
                .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val pendingTotalCount = state.incomingRequests.size + state.outgoingRequests.size + state.pendingRoomInvites.size
            val tabs = listOf(
                Triple(SocialFriendsTab.FRIENDS, "Friends", state.friends.size),
                Triple(SocialFriendsTab.PENDING, "Pending", pendingTotalCount)
            )
            tabs.forEach { (tab, label, count) ->
                val selected = state.selectedFriendsTab == tab
                val bgColor by animateColorAsState(
                    targetValue = if (selected) tokens.accent else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "friends_tab_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) tokens.onAccent else tokens.textSecondary,
                    animationSpec = tween(180),
                    label = "friends_tab_fg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .pressableScale(0.96f)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (count > 0) "$label ($count)" else label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fgColor
                        )
                        if (tab == SocialFriendsTab.PENDING && state.unreadPendingCount > 0 && !selected) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = state.selectedFriendsTab,
            transitionSpec = {
                val toPending = targetState == SocialFriendsTab.PENDING
                val enter = slideInHorizontally(spring(0.85f, Spring.StiffnessMediumLow)) {
                    if (toPending) it / 5 else -it / 5
                } + fadeIn(tween(190))
                val exit = slideOutHorizontally(tween(160)) {
                    if (toPending) -it / 6 else it / 6
                } + fadeOut(tween(140))
                enter togetherWith exit
            },
            label = "friends_tab_body",
            modifier = Modifier.weight(1f)
        ) { currentTab ->
            androidx.compose.runtime.CompositionLocalProvider(LocalScrollCurveViewport provides viewport) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollCurveViewport(viewport),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.statusBanner.isNullOrBlank() || !state.errorMessage.isNullOrBlank()) {
                    item(key = "social_banner") {
                        val isErr = !state.errorMessage.isNullOrBlank()
                        val msg = state.errorMessage ?: state.statusBanner.orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isErr) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else tokens.accent.copy(alpha = 0.14f))
                                .border(
                                    0.75.dp,
                                    if (isErr) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else tokens.accent.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) MaterialTheme.colorScheme.error else tokens.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearBanner, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.Close, "Dismiss", tint = tokens.textMuted, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }

                when (currentTab) {
                    SocialFriendsTab.FRIENDS -> {
                        // Self Card: Blurred-glow M3 Expressive Profile + Status Quick Switcher
                        item(key = "self_social_card") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scrollCurveItem()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.85.dp, tokens.glassBorder, RoundedCornerShape(26.dp))
                            ) {
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    drawRect(
                                        Brush.radialGradient(
                                            0f to glowAccent.copy(alpha = if (tokens.isDark) 0.22f else 0.14f),
                                            1f to Color.Transparent,
                                            center = Offset(size.width * 0.18f, size.height * 0.28f),
                                            radius = size.width * 0.78f
                                        )
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SocialUserAvatar(
                                        name = state.selfDisplayName.ifBlank { "Listener" },
                                        avatar = state.selfAvatar,
                                        size = 54.dp,
                                        status = state.effectiveStatus
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = state.selfDisplayName.ifBlank { "Listener" },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (state.selfFriendId.isNotBlank()) "ID: ${state.selfFriendId}" else "Sign in with Google to get your 9-digit ID",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (state.selfFriendId.isNotBlank()) tokens.accent else tokens.textMuted
                                        )
                                    }
                                    if (state.selfFriendId.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(state.selfFriendId))
                                                onShowMessage("Copied ID ${state.selfFriendId}")
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(tokens.accent.copy(alpha = 0.15f))
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, "Copy ID", tint = tokens.accent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textMuted
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FriendPresenceStatus.entries.forEach { st ->
                                            val selected = state.preferredStatus == st
                                            val dotColor = presenceStatusColor(st)
                                            val bg by animateColorAsState(
                                                targetValue = if (selected) dotColor.copy(alpha = if (tokens.isDark) 0.24f else 0.16f) else tokens.surfaceHighest,
                                                animationSpec = tween(180),
                                                label = "st_bg_${st.name}"
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(bg)
                                                    .border(
                                                        width = if (selected) 1.3.dp else 0.75.dp,
                                                        color = if (selected) dotColor else tokens.glassBorder,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .pressableScale(0.95f)
                                                    .clickable { onSetStatus(st) }
                                                    .padding(horizontal = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = dotColor,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(dotColor)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = if (st == FriendPresenceStatus.DND) "DND" else st.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }

                        // Add friend by 9-digit ID search
                        item(key = "add_friend_box") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scrollCurveItem()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.85.dp, tokens.glassBorder, RoundedCornerShape(24.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Add friend by 9-digit ID",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accent
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = idQuery,
                                        onValueChange = {
                                            idQuery = FriendIdHelper.normalizeInput(it)
                                            if (idQuery.isEmpty()) onClearSearch()
                                        },
                                        placeholder = { Text("Enter 9-digit user ID") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Search
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onSearch = { onSearchById(idQuery) }
                                        ),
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
                                    Button(
                                        onClick = { onSearchById(idQuery) },
                                        enabled = FriendIdHelper.isValidFriendId(idQuery) && !state.isSearching,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                        modifier = Modifier.height(52.dp)
                                    ) {
                                        if (state.isSearching) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                                        } else {
                                            Icon(Icons.Rounded.Search, "Find", modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }

                                state.searchError?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                state.searchResult?.let { user ->
                                    val alreadyFriend = state.friends.any { it.friendId == user.friendId }
                                    val alreadySent = user.friendId in state.outgoingRequestIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(tokens.surfaceElevated)
                                            .clickable { inspectedProfile = user }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SocialUserAvatar(
                                            name = user.displayName,
                                            avatar = user.avatar,
                                            size = 42.dp,
                                            status = user.effectiveStatus
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.textPrimary
                                            )
                                            Text(
                                                text = "ID: ${user.friendId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textMuted
                                            )
                                        }
                                        Button(
                                            onClick = { onSendFriendRequest(user.friendId, user) },
                                            enabled = !alreadyFriend && !alreadySent && state.selfFriendId.isNotBlank(),
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                when {
                                                    alreadyFriend -> "Friends"
                                                    alreadySent -> "Pending"
                                                    else -> "Add"
                                                },
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Friends list
                        item(key = "friends_hdr") {
                            Text(
                                text = "Your friends (${state.friends.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                        }

                        if (state.friends.isEmpty()) {
                            item(key = "friends_empty") {
                                Text(
                                    text = "No friends added yet. Search a 9-digit ID above or check Pending for requests.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted
                                )
                            }
                        } else {
                            items(state.friends, key = { it.friendId }) { friend ->
                                FriendProfileCard(
                                    friend = friend,
                                    onInspectProfile = { inspectedProfile = friend },
                                    onPlayNowPlaying = onPlayFriendTrack,
                                    onRemoveFriend = { onRemoveFriend(friend.friendId) }
                                )
                            }
                        }
                    }

                    SocialFriendsTab.PENDING -> {
                        val hasNothingPending = state.pendingRoomInvites.isEmpty() &&
                            state.incomingRequests.isEmpty() &&
                            state.outgoingRequests.isEmpty()

                        if (hasNothingPending) {
                            item(key = "pending_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(0.75.dp, tokens.divider, RoundedCornerShape(20.dp))
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No pending requests",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "Incoming/sent friend requests and Listen Together invites will appear here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }

                        // Hierarchical Section 1: Friend Requests (Incoming + Sent)
                        if (state.incomingRequests.isNotEmpty() || state.outgoingRequests.isNotEmpty()) {
                            item(key = "pending_friend_hdr") {
                                Text(
                                    text = "Friend requests",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                            }

                            if (state.incomingRequests.isNotEmpty()) {
                                item(key = "pending_in_subhdr") {
                                    Text(
                                        text = "Incoming (${state.incomingRequests.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent
                                    )
                                }
                                items(state.incomingRequests, key = { "in_req_${it.fromFriendId}" }) { req ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(tokens.surfaceElevated)
                                            .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                                            .clickable {
                                                scope.launch {
                                                    inspectedProfile = onLookupProfile(
                                                        req.fromFriendId,
                                                        req.fromUid,
                                                        req.fromName,
                                                        req.fromAvatar
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SocialUserAvatar(name = req.fromName, avatar = req.fromAvatar, size = 42.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = req.fromName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "ID: ${req.fromFriendId} • Tap to view profile",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onDeclineFriendRequest(req.fromFriendId) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Close, "Decline", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { onAcceptFriendRequest(req) },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(tokens.accent)
                                        ) {
                                            Icon(Icons.Rounded.Check, "Accept", tint = tokens.onAccent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }

                            if (state.outgoingRequests.isNotEmpty()) {
                                item(key = "pending_out_subhdr") {
                                    Text(
                                        text = "Sent (${state.outgoingRequests.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textSecondary
                                    )
                                }
                                items(state.outgoingRequests, key = { "out_req_${it.targetFriendId}" }) { sent ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                                            .clickable {
                                                scope.launch {
                                                    inspectedProfile = onLookupProfile(
                                                        sent.targetFriendId,
                                                        sent.targetUid,
                                                        sent.targetName,
                                                        sent.targetAvatar
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SocialUserAvatar(name = sent.targetName, avatar = sent.targetAvatar, size = 40.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sent.targetName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "ID: ${sent.targetFriendId} • Waiting acceptance",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textMuted
                                            )
                                        }
                                        TextButton(
                                            onClick = { onCancelOutgoingRequest(sent.targetFriendId) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            Text("Cancel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }

                        // Hierarchical Section 2: Requests to Join Room (1-minute expiry)
                        if (state.pendingRoomInvites.isNotEmpty()) {
                            item(key = "pending_room_hdr") {
                                Text(
                                    text = "Requests to join room",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(state.pendingRoomInvites, key = { "inv_${it.id}" }) { inv ->
                                val nowServer = System.currentTimeMillis() + state.serverTimeOffsetMs
                                val remSec = RoomInvitePolicy.remainingExpirySeconds(inv, nowServer)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(tokens.accent.copy(alpha = 0.12f))
                                        .border(0.8.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                        .clickable {
                                            scope.launch {
                                                inspectedProfile = onLookupProfile(
                                                    inv.fromFriendId,
                                                    "",
                                                    inv.fromName,
                                                    inv.fromAvatar
                                                )
                                            }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SocialUserAvatar(name = inv.fromName, avatar = inv.fromAvatar, size = 42.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = inv.roomName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = "From ${inv.fromName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.textMuted
                                            )
                                            Icon(Icons.Rounded.Timer, null, tint = tokens.accent, modifier = Modifier.size(13.dp))
                                            Text(
                                                text = "${remSec}s",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.accent
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { onJoinRoomInvite(inv) },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("Join", fontWeight = FontWeight.SemiBold)
                                    }
                                    IconButton(onClick = { onDismissRoomInvite(inv.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Close, "Decline", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(150.dp)) }
            }
            }
        }
        }
    }

    inspectedProfile?.let { profile ->
        UserProfileDetailSheet(
            profile = profile,
            socialState = state,
            onAddFriend = { p -> onSendFriendRequest(p.friendId, p) },
            onRemoveFriend = onRemoveFriend,
            onShowMessage = onShowMessage,
            onDismiss = { inspectedProfile = null }
        )
    }
}

@Composable
private fun FriendProfileCard(
    friend: SocialUserProfile,
    onInspectProfile: () -> Unit,
    onPlayNowPlaying: (FriendNowPlaying) -> Unit,
    onRemoveFriend: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val statusColor = presenceStatusColor(friend.effectiveStatus)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onInspectProfile),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SocialUserAvatar(
                name = friend.displayName,
                avatar = friend.avatar,
                size = 46.dp,
                status = friend.effectiveStatus
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = "${friend.effectiveStatus.label} • ${friend.friendId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }
            FilledTonalButton(
                onClick = onRemoveFriend,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = tokens.surfaceHighest,
                    contentColor = tokens.textSecondary
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Remove", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }

        if (friend.isInAnotherRoomVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.accent.copy(alpha = 0.12f))
                    .border(0.75.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Group, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "In room: ${friend.activeRoomName.ifBlank { friend.activeRoomCode }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if ((friend.effectiveStatus == FriendPresenceStatus.ONLINE || friend.effectiveStatus == FriendPresenceStatus.DND) && friend.nowPlaying != null) {
            val np = friend.nowPlaying
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.background.copy(alpha = 0.55f))
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(12.dp))
                    .pressableScale(0.98f)
                    .clickable { onPlayNowPlaying(np) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumArt(
                    artworkUri = np.artworkUrl,
                    seed = "${np.title}-${np.artist}",
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(42.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = np.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = buildString {
                        append(np.artist)
                        val ctxLabel = when {
                            np.contextTitle.isNotBlank() && np.contextType != "SONG" ->
                                "${np.contextType.lowercase().replaceFirstChar { it.uppercase() }}: ${np.contextTitle}"
                            np.album.isNotBlank() && !np.album.equals("YouTube Music", ignoreCase = true) ->
                                np.album
                            else -> ""
                        }
                        if (ctxLabel.isNotBlank()) append(" • $ctxLabel")
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, "Play song", tint = tokens.onAccent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

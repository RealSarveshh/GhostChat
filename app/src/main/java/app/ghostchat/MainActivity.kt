package app.ghostchat

import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Intent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.CubicBezierEasing
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.core.view.WindowCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ghostchat.data.NativeChatState
import app.ghostchat.data.Screen
import app.ghostchat.viewmodel.ChatViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Bg get() = theme.bg
private val Panel get() = theme.panel
private val PanelElevated get() = theme.elevated
private val Mint get() = theme.accent
private val TextMain get() = theme.text
private val Muted get() = theme.text.copy(alpha = 0.65f)
private val Danger get() = theme.error
private val Round get() = RoundedCornerShape(theme.corner.dp)
private val Pill get() = RoundedCornerShape(theme.headerCorner.dp)
private val timers = listOf(0 to "Off", 10 to "10 sec", 60 to "1 min", 3600 to "1 hour")

class MainActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.lastPathSegment?.let { invite = it }
    }

    // An invite waits here until the app is unlocked.
    private var invite by mutableStateOf<String?>(null)

    override fun onStart() { super.onStart(); AppLock.onStart() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) AppLock.onStop() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE)
        AppLock.init(this)
        Couple.init(this)
        if (savedInstanceState == null) invite = intent.data?.lastPathSegment
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        app.ghostchat.theme = themes.firstOrNull { it.name == prefs.getString("theme", null) } ?: themes.first()
        setContent {
            val base = if (app.ghostchat.theme.light) lightColorScheme() else darkColorScheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = app.ghostchat.theme.light
                    isAppearanceLightNavigationBars = app.ghostchat.theme.light
                }
            }
            MaterialTheme(
                colorScheme = base.copy(primary = Mint, onPrimary = Bg, background = Bg, surface = Panel,
                    onSurface = TextMain, onSurfaceVariant = Muted, surfaceContainerHigh = PanelElevated,
                    secondary = Mint, onSecondary = Bg, secondaryContainer = Panel, onSecondaryContainer = TextMain,
                    primaryContainer = Panel, onPrimaryContainer = TextMain, surfaceVariant = Panel,
                    surfaceContainer = PanelElevated, surfaceContainerHighest = Panel,
                    outline = Muted, outlineVariant = app.ghostchat.theme.line, error = app.ghostchat.theme.error),
                typography = typography(app.ghostchat.theme.font)
            ) {
                if (AppLock.locked) LockScreen() else {
                    LaunchedEffect(invite) { invite?.let { page = null; vm.openInvite(it); invite = null } }
                    GhostChatScreen(vm)
                }
            }
        }
    }
}

@Composable
fun GhostChatScreen(vm: ChatViewModel) {
    val state by vm.state.collectAsState()
    BackHandler(enabled = state.screen != Screen.HOME || state.busy) { vm.leaveRoom() }
    Surface(Modifier.fillMaxSize(), color = Bg, contentColor = TextMain) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            AnimatedContent(
                targetState = if (state.screen != Screen.HOME) "chat" else page ?: "home",
                transitionSpec = {
                    fun depth(key: String) = when (key) { "home" -> 0; "chat", "settings", "rooms" -> 1; else -> 2 }
                    val dir = if (depth(targetState) >= depth(initialState)) 1 else -1
                    val enter = tween<IntOffset>(240, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
                    val exit = tween<IntOffset>(160, easing = CubicBezierEasing(0.3f, 0f, 1f, 1f))
                    (slideInHorizontally(enter) { dir * it / 4 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(exit) { -dir * it / 4 } + fadeOut(tween(160)))
                },
                label = "screen"
            ) { key ->
                when (key) {
                    "chat" -> CoupleChat(state, vm)
                    "rooms" -> RoomsPage(state, vm)
                    "home" -> Home(state, vm)
                    else -> SettingsPages(key, vm::refreshSaved)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Home: a swipeable Join / New-room pager behind a pill segmented control
// ---------------------------------------------------------------------------


// ---------------------------------------------------------------------------
// Chat: a floating pill header that shrinks on scroll, a "more" button that
// grows into a push-over options panel and
// swipe-right-anywhere to leave the room.
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chat(state: NativeChatState, vm: ChatViewModel, coupleOn: Boolean,
    onCouple: ((Boolean) -> Unit)?, onAttach: (() -> Unit)?) {
    val host = state.screen == Screen.HOST
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var panelOpen by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.lastIndex)
    }
    fun copy() = clipboard.setText(AnnotatedString(state.roomCode.orEmpty()))
    fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, vm.inviteBase + state.roomCode)
        context.startActivity(Intent.createChooser(send, "Share invite"))
    }
    val timer = timers.firstOrNull { it.first == state.deleteAfter }?.second ?: "${state.deleteAfter} sec"
    val collapsed by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 60 } }
    val pushScale by animateFloatAsState(if (panelOpen) 0.94f else 1f, label = "pushScale")
    val pushOffset by animateFloatAsState(if (panelOpen) -50f else 0f, label = "pushOffset")

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer {
                    scaleX = pushScale; scaleY = pushScale
                    translationX = dragX.value + pushOffset
                    alpha = 1f - (dragX.value / 600f).coerceIn(0f, 0.5f)
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragX.value > 260f) vm.leaveRoom()
                            else scope.launch { dragX.animateTo(0f, spring()) }
                        },
                        onDragCancel = { scope.launch { dragX.animateTo(0f) } }
                    ) { change, amount ->
                        change.consume()
                        scope.launch { dragX.snapTo((dragX.value + amount).coerceIn(0f, 500f)) }
                    }
                }
        ) {
            ChatTopPill(
                state = state, collapsed = collapsed, timer = timer,
                onBack = vm::leaveRoom, onMore = { panelOpen = true }
            )
            Spacer(Modifier.height(12.dp))
            if (state.messages.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(painterResource(R.drawable.ic_ghost), null, Modifier.size(48.dp), tint = Mint)
                    Spacer(Modifier.height(16.dp))
                    Text(if (state.connected) "Say hello!" else state.status, color = Muted, textAlign = TextAlign.Center)
                    if (host && !state.connected) {
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = ::share, shape = Round) { Text("Share invite link") }
                        TextButton(onClick = ::copy) { Text("Copy code") }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                    contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.messages, key = { it.id }) { msg ->
                        MessageItem(msg.text, msg.self)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            InputRow(state = state, onAttach = onAttach, input = input, onInputChange = { input = it },
                onSend = { vm.sendMessage(input); input = "" })
        }

        AnimatedVisibility(visible = panelOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .pointerInput(Unit) { detectTapGestures { panelOpen = false } }
            )
        }
        AnimatedVisibility(
            visible = panelOpen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            RoomOptionsPanel(
                state = state, host = host, coupleOn = coupleOn, onCouple = onCouple,
                onCopy = { copy(); panelOpen = false },
                onShare = { share(); panelOpen = false },
                onSetDeleteAfter = { vm.setDeleteAfter(it) },
                onLeave = { panelOpen = false; vm.leaveRoom() },
                onClose = { panelOpen = false }
            )
        }
    }
}

@Composable
private fun MessageItem(text: String, self: Boolean) {
    if (theme.messages == MessageStyle.TERMINAL) {
        Text((if (self) "you> " else "peer> ") + text, color = if (self) Mint else TextMain, fontSize = 15.sp)
        return
    }
    val block = theme.messages == MessageStyle.BLOCK
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (self) Arrangement.End else Arrangement.Start) {
        Surface(color = if (self) Mint else Panel, contentColor = if (self) Bg else TextMain, shape = Round,
            modifier = if (block) Modifier.fillMaxWidth(0.92f) else Modifier.widthIn(max = 280.dp)) {
            Text(text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }
}

/** Floating pill header: collapses its status line once the message list scrolls. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatTopPill(
    state: NativeChatState,
    collapsed: Boolean,
    timer: String,
    onBack: () -> Unit,
    onMore: () -> Unit
) {
    val vPad by animateDpAsState(if (collapsed) 8.dp else 14.dp, label = "pillPad")
    val elevation by animateDpAsState(if (collapsed) 1.dp else 8.dp, label = "pillElev")
    Surface(shape = Pill, color = Panel, shadowElevation = elevation, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = vPad), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Icon(lu(R.drawable.lu_arrow_left), "Back")
            }
            Column(Modifier.weight(1f).padding(start = 2.dp)) {
                Text(state.roomCode.orEmpty(), fontSize = 16.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                AnimatedVisibility(visible = !collapsed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (state.connected) Mint else Muted)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            (if (state.connected) "Connected" else "Waiting for peer") +
                                if (state.deleteAfter > 0) " · Deletes after $timer" else "",
                            color = Muted, fontSize = 12.sp
                        )
                    }
                }
            }
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMore),
                contentAlignment = Alignment.Center
            ) {
                Icon(lu(R.drawable.lu_ellipsis_vertical), "More options")
            }
        }
    }
}

/** The "more" button grown into a push-over panel of room options. */
@Composable
private fun RoomOptionsPanel(
    state: NativeChatState,
    host: Boolean,
    coupleOn: Boolean,
    onCouple: ((Boolean) -> Unit)?,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSetDeleteAfter: (Int) -> Unit,
    onLeave: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = PanelElevated, contentColor = TextMain,
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        modifier = Modifier.fillMaxHeight().widthIn(max = 300.dp)
    ) {
        Column(Modifier.fillMaxHeight().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Room options", fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(lu(R.drawable.lu_x), "Close") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Couple mode", fontSize = 15.sp)
                    Subtitle(if (onCouple != null) "Only for this room" else "Needs a Forever room")
                }
                Switch(coupleOn, onCheckedChange = onCouple, enabled = onCouple != null)
            }
            Spacer(Modifier.height(16.dp))
            // While the host waits on an empty chat, these are already on the main screen.
            if (!(host && !state.connected && state.messages.isEmpty())) {
                OptionRow("Copy code", lu(R.drawable.lu_copy), onCopy)
                OptionRow("Share invite link", lu(R.drawable.lu_share_2), onShare)
            }
            if (host) {
                Spacer(Modifier.height(16.dp))
                Text("Self-delete after", color = Muted, fontSize = 12.sp)
                timers.forEach { (seconds, label) ->
                    OptionRow(label, if (seconds == state.deleteAfter) lu(R.drawable.lu_check) else null) { onSetDeleteAfter(seconds) }
                }
            }
            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = Muted.copy(alpha = 0.2f))
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
                Text(if (!host) "Leave room" else if (state.permanent) "Go offline" else "Close room", color = Danger)
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, icon: ImageVector?, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp)) else Spacer(Modifier.width(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InputRow(state: NativeChatState, onAttach: (() -> Unit)?, input: String, onInputChange: (String) -> Unit, onSend: () -> Unit) {
    val enabled = state.connected && input.isNotBlank()
    val scale by animateFloatAsState(
        if (enabled) 1f else 0.9f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "sendScale"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onAttach != null) IconButton(onClick = onAttach) { Icon(lu(R.drawable.lu_paperclip), "Couple menu") }
        OutlinedTextField(input, onInputChange, enabled = state.connected, shape = Round, maxLines = 4,
            placeholder = { Text(if (state.connected) "Message" else "Waiting for peer…") }, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onSend, enabled = enabled, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Mint, disabledContainerColor = Panel,
                contentColor = Bg, disabledContentColor = Muted
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(56.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        ) {
            Icon(lu(R.drawable.lu_send), "Send")
        }
    }
}

/** Chat plus the per-room couple switch and its attachment-style menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoupleChat(state: NativeChatState, vm: ChatViewModel) {
    val code = state.roomCode
    val host = state.screen == Screen.HOST
    val context = LocalContext.current
    var section by remember(code) { mutableStateOf<String?>(null) }
    var menu by remember(code) { mutableStateOf(false) }
    val version = Couple.version
    val on = code != null && remember(code, version) { Couple.isOn(code) }
    val allowed = code != null && ((host && state.permanent) || Couple.invite != null ||
        remember(code, version) { Couple.data(code).key.isNotEmpty() })
    val current = section
    if (current != null && code != null) { CoupleScreen(code, host, current, vm::sendMessage) { section = null }; return }
    Chat(state, vm, on, if (allowed && code != null) { { value: Boolean -> Couple.setOn(code, value, host) } } else null,
        if (on) { { menu = true } } else null)
    if (menu && code != null) ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = theme.elevated) {
        val items = listOf(
            Triple("ping", "Thinking of you", R.drawable.lu_heart), Triple("music", "Listen together", R.drawable.lu_music),
            Triple("list", "Shared list", R.drawable.lu_list),
            Triple("games", "Mini games", R.drawable.lu_game), Triple("daily", "Mood", R.drawable.lu_smile),
            Triple("days", "Our dates", R.drawable.lu_calendar),
            Triple("photo", if (Couple.photo != null) "New photo" else "Photo", R.drawable.lu_camera),
            Triple("us", "Us", R.drawable.lu_settings))
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            items.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (id, label, icon) ->
                        Column(Modifier.weight(1f).clickable {
                            menu = false
                            if (id == "ping") android.widget.Toast.makeText(context,
                                if (Couple.ping()) "Sent" else "Partner not connected", android.widget.Toast.LENGTH_SHORT).show()
                            else section = id
                        }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(shape = CircleShape, color = theme.panel) { Icon(lu(icon), null, Modifier.padding(16.dp), tint = theme.accent) }
                            Text(label, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

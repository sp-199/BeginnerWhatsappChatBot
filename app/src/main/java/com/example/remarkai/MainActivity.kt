package com.example.remarkai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.remarkai.ui.theme.RemarkAITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.min

// -----------------------
// DATA MODEL + STATUS
// -----------------------
enum class MsgStatus { SENT, DELIVERED, SEEN }

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val timestamp: String = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
    val showTyping: Boolean = false,
    val isSystem: Boolean = false,
    val status: MsgStatus? = null
)

// -----------------------
// MAIN ACTIVITY
// -----------------------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RemarkAITheme {
                WhatsAppChatbotScreen(
                    contactName = "სასურველი ბიზნესი",
                    userName = "სანდრო",
                    time = "15:30",
                    backgroundResId = R.drawable.pxfuel,
                    botAvatarRes = R.drawable.bot_avatar,
                    userAvatarRes = R.drawable.user_avatar,
                    callIconRes = R.drawable.audio_call_icon,
                    videoCallIconRes = R.drawable.video_call_icon
                )
            }
        }
    }
}

// -----------------------
// MAIN CHAT UI + LOGIC
// -----------------------
@Composable
fun WhatsAppChatbotScreen(
    contactName: String,
    userName: String,
    time: String,
    backgroundResId: Int,
    botAvatarRes: Int,
    userAvatarRes: Int,
    callIconRes: Int,
    videoCallIconRes: Int
) {
    val messages = remember { mutableStateListOf<ChatMessage>() }
    val coroutine = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var userInput by remember { mutableStateOf("") }
    var waitingForOption by remember { mutableStateOf(true) }
    var conversationStage by remember { mutableStateOf("initial") }

    // UI state: profile screen open
    var showProfile by remember { mutableStateOf(false) }

    // Header collapse state derived from list scroll
    val collapseFraction by remember {
        derivedStateOf {
            val offset = listState.firstVisibleItemScrollOffset + listState.firstVisibleItemIndex * 50
            min(1f, offset / 400f) // adjust sensitivity
        }
    }

    // Helper: insert a system "unread" separator when bot adds a message (if last item isn't system)
//    fun maybeInsertUnreadSeparator() {
//        if (messages.isNotEmpty() && messages.last().isSystem.not()) {
//            // Add small separator before next bot message to indicate new messages (only once)
//            messages.add(ChatMessage(text = "🟣 ახალი შეტყობინებები", isUser = false, isSystem = true))
//        }
//    }

    // BOT SEND: adds typing indicator, optional unread separator handling
    suspend fun botSend(text: String, nextStage: String, markUnread: Boolean = true) {
        // If markUnread true and user is not at bottom, insert separator
//        if (markUnread) maybeInsertUnreadSeparator()

        messages.add(ChatMessage("", isUser = false, showTyping = true))
        delay(700)
        // remove typing
        messages.removeLast()
        // add the real bot message
        messages.add(ChatMessage(text = text, isUser = false))
        conversationStage = nextStage
        waitingForOption = true
        delay(150)
        // auto-scroll
        listState.animateScrollToItem(messages.size - 1)
    }

    // Template commands accessible at any time
    fun handleTemplateCommands(input: String): Boolean {
        val normalized = input.lowercase()
        return when {
            "დრო" in normalized -> {
                messages.add(ChatMessage("თქვენი ჯავშნის დროა: $time ⏰", false))
                true
            }
            "ჯავშ" in normalized || "ვიზიტ" in normalized -> {
                messages.add(ChatMessage("თქვენ გაქვთ ჯავშანი $time-ზე, $contactName-თან. 💬", false))
                true
            }
            else -> false
        }
    }

    // Auto-tick updater: when user message is added, schedule delivered/seen updates
    fun scheduleTicks(index: Int) {
        coroutine.launch {
            delay(300) // delivered
            if (index < messages.size && messages[index].isUser) {
                messages[index] = messages[index].copy(status = MsgStatus.DELIVERED)
            }
            delay(1200) // seen (1.5s total)
            if (index < messages.size && messages[index].isUser) {
                messages[index] = messages[index].copy(status = MsgStatus.SEEN)
            }
        }
    }

    // Initial bot message
    LaunchedEffect(Unit) {
        botSend(
            "გამარჯობა $userName 👋\nდღეს გაქვთ ჯავშანი $time-ზე $contactName-თან.\nგთხოვთ დაადასტუროთ თქვენი ვიზიტი.",
            "askConfirm",
            markUnread = false
        )
    }

    // Scaffold with header (collapsible) and bottom input
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            ChatInputBar(
                userInput = userInput,
                onInputChange = { userInput = it },
                onSend = {
                    if (userInput.isBlank()) return@ChatInputBar

                    val input = userInput
                    userInput = ""

                    // Add user message with initial SENT status
                    messages.add(ChatMessage(input, isUser = true, status = MsgStatus.SENT))
                    val msgIndex = messages.lastIndex
                    // schedule tick updates
                    scheduleTicks(msgIndex)

                    waitingForOption = false

                    coroutine.launch {
                        delay(300)
                        // Check template commands first
                        if (handleTemplateCommands(input)) return@launch

                        // Normal flow response
                        when (conversationStage) {
                            "askConfirm" ->
                                botSend("გთხოვთ აირჩიოთ ერთ-ერთი ზემოთ მოცემული ოპცია ⬆️", "askConfirm")
                            "selectTime" ->
                                botSend("გთხოვთ აირჩიოთ სასურველი დრო ⏰", "selectTime")
                            "askReminder" ->
                                botSend("გთხოვთ აირჩიოთ ერთ-ერთი ზემოთ მოცემული ოპცია ⬆️", "askReminder")
                            "doneFinal" ->
                                messages.add(ChatMessage("თუ გსურთ სხვა ინფორმაციის ნახვა — გამოიყენეთ ფრაზები: „დრო“, „ჯავშანი“, „ვიზიტი“ 💬", false))
                        }
                    }
                }
            )
        }
    ) { padding ->

        // Background image
        Image(
            painter = painterResource(backgroundResId),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 70.dp),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize()) {

            Column(modifier = Modifier.fillMaxSize().padding(top = 50.dp)) {

                // -------------------------
                // COLLAPSIBLE HEADER
                // -------------------------
                val maxHeight = 72.dp
                val minHeight = 52.dp
                val headerHeight = with(LocalDensity.current) {
                    // interpolate dp by collapseFraction
                    val mhPx = maxHeight.toPx()
                    val nhPx = minHeight.toPx()
                    val hPx = mhPx - (mhPx - nhPx) * collapseFraction
                    hPx.toDp()
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight)
                        .background(Color(0xFF075E54))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Avatar left (clickable -> open profile)
                    Image(
                        painter = painterResource(botAvatarRes),
                        contentDescription = "Bot Avatar",
                        modifier = Modifier
                            .size((40 - 8 * collapseFraction).dp)
                            .clip(CircleShape)
                            .border(1.dp, Color.White, CircleShape)
                            .padding(2.dp)
                            .clickable { showProfile = true }
                    )

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = contactName,
                            color = Color.White,
                            fontSize = (18 - 2 * collapseFraction).sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "online",
                            color = Color(0xFFC6F7D0),
                            fontSize = (12 - 1 * collapseFraction).sp
                        )
                    }

                    // Video call icon
                    IconButton(
                        onClick = { /* TODO: implement video call action */ },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(videoCallIconRes),
                            contentDescription = "Video call",
                            tint = Color.White,
                            modifier = Modifier.size(50.dp)
                        )
                    }

                    // Call icon
                    IconButton(
                        onClick = { /* TODO: implement call action */ },
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            painter = painterResource(callIconRes),
                            contentDescription = "Call",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // -------------------------
                // MESSAGES LIST
                // -------------------------
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                )
                {
                    itemsIndexed(messages) { index, msg ->
                        // Render system separator differently
                        if (msg.isSystem) {
                            SystemSeparator(text = msg.text)
                        } else {
                            ChatBubbleWithMeta(
                                message = msg,
                                botAvatar = botAvatarRes,
                                userAvatar = userAvatarRes
                            )
                        }

                        // Show quick options if last bot message and waiting
                        if (!msg.isUser && waitingForOption && index == messages.lastIndex) {
                            ChatOptions(
                                stage = conversationStage,
                                onOptionSelected = { option ->
                                    waitingForOption = false
                                    // Add user's choice with ticks and schedule ticks
                                    messages.add(ChatMessage(option, isUser = true, status = MsgStatus.SENT))
                                    val idx = messages.lastIndex
                                    scheduleTicks(idx)

                                    coroutine.launch {
                                        delay(400)
                                        when (conversationStage) {
                                            "askConfirm" -> when (option) {
                                                "ვადასტურებ" ->
                                                    botSend("დადასტურებულია ✅", "doneFinal")
                                                "ვაუქმებ" ->
                                                    botSend("ჯავშანი გაუქმებულია ❌", "doneFinal")
                                                "სხვა დროის არჩევა" ->
                                                    botSend("აირჩიეთ სასურველი დრო ⏰", "selectTime")
                                            }
                                            "selectTime" -> {
                                                botSend("თქვენ აირჩიეთ $option 🕒", "askReminder")
                                                delay(800)
                                                botSend("გსურთ 30 წუთით ადრე შეგახსენოთ? 🔔", "askReminder")
                                            }
                                            "askReminder" -> botSend("თქვენი ჯავშანი წარმატებით განახლდა 💚", "doneFinal")
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // -------------------------
            // PROFILE SCREEN (simple modal)
            // -------------------------
            if (showProfile) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f)),
                    color = Color.Transparent
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Large avatar
                                Image(
                                    painter = painterResource(botAvatarRes),
                                    contentDescription = "Profile Avatar",
                                    modifier = Modifier
                                        .size(120.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, Color.Gray, CircleShape)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(contactName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("ბიზნეს ანგარიში • საკონტაქტო ინფორმაცია", color = Color.Gray)
                                Spacer(Modifier.height(16.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    IconButton(onClick = { /* call */ }) {
                                        Icon(painter = painterResource(callIconRes), contentDescription = "Call")
                                    }
                                    IconButton(onClick = { /* video */ }) {
                                        Icon(painter = painterResource(videoCallIconRes), contentDescription = "Video")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { showProfile = false }) {
                                    Text("დახურვა")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------
// SYSTEM SEPARATOR
// -----------------------
@Composable
fun SystemSeparator(text: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .background(Color.LightGray.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(text = text, color = Color.DarkGray, fontSize = 12.sp)
        }
    }
}

// -----------------------
// CHAT BUBBLES (with ticks)
// -----------------------
@Composable
fun ChatBubbleWithMeta(
    message: ChatMessage,
    botAvatar: Int,
    userAvatar: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!message.isUser) {
            Image(
                painter = painterResource(botAvatar),
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.Gray, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Column(horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start) {
            if (message.showTyping) {
                TypingIndicatorBubble()
            } else {
                Box(
                    modifier = Modifier
                        .background(
                            if (message.isUser) Color(0xFFDCF8C6) else Color(0xFFE7FFDB),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp)
                        .animateContentSize()
                ) {
                    Text(message.text, fontSize = 16.sp)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = message.timestamp,
                    fontSize = 11.sp,
                    color = Color.Gray
                )

                if (message.isUser) {
                    Spacer(modifier = Modifier.width(6.dp))
                    // ticks
                    when (message.status) {
                        MsgStatus.SENT -> Text("✓", color = Color.Gray, fontSize = 12.sp)
                        MsgStatus.DELIVERED -> Text("✓✓", color = Color.Gray, fontSize = 12.sp)
                        MsgStatus.SEEN -> Text("✓✓", color = Color(0xFF34B7F1), fontSize = 12.sp)
                        null -> {}
                    }
                }
            }
        }

        if (message.isUser) {
            Spacer(modifier = Modifier.width(6.dp))
            Image(
                painter = painterResource(userAvatar),
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.Gray, CircleShape)
            )
        }
    }
}

// -----------------------
// TYPING INDICATOR
// -----------------------
@Composable
fun TypingIndicatorBubble() {
    val d1 = remember { Animatable(0f) }
    val d2 = remember { Animatable(0f) }
    val d3 = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            d1.animateTo(1f, tween(250, easing = LinearEasing)); d1.snapTo(0f)
            d2.animateTo(1f, tween(250, easing = LinearEasing)); d2.snapTo(0f)
            d3.animateTo(1f, tween(250, easing = LinearEasing)); d3.snapTo(0f)
        }
    }

    Row(
        modifier = Modifier
            .background(Color(0xFFE7FFDB), RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Dot(d1.value)
        Dot(d2.value)
        Dot(d3.value)
    }
}

@Composable
fun Dot(scale: Float) {
    Box(
        modifier = Modifier
            .size((6 + scale * 3).dp)
            .background(Color.Gray, CircleShape)
    )
}

// -----------------------
// OPTIONS
// -----------------------
@Composable
fun ChatOptions(stage: String, onOptionSelected: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (stage) {
            "askConfirm" -> {
                ChatOptionButton("ვადასტურებ", onOptionSelected)
                ChatOptionButton("ვაუქმებ", onOptionSelected)
                ChatOptionButton("სხვა დროის არჩევა", onOptionSelected)
            }
            "selectTime" -> {
                listOf("15:00", "16:00", "17:00").forEach {
                    ChatOptionButton(it, onOptionSelected)
                }
            }
            "askReminder" -> {
                ChatOptionButton("დიახ", onOptionSelected)
                ChatOptionButton("არა", onOptionSelected)
            }
        }
    }
}

@Composable
fun ChatOptionButton(text: String, onClick: (String) -> Unit) {
    Button(
        onClick = { onClick(text) },
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF075E54)),
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text, color = Color.White)
    }
}

// -----------------------
// INPUT BAR
// -----------------------
@Composable
fun ChatInputBar(
    userInput: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFEFEFEF))
            .padding(8.dp)
            .imePadding(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextField(
            value = userInput,
            onValueChange = onInputChange,
            placeholder = { Text("Type a message…") },
            modifier = Modifier.weight(1f),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() })
        )

        Spacer(modifier = Modifier.width(8.dp))

        Button(onClick = onSend) {
            Text("Send")
        }
    }
}
//დრო
//ვიზიტი
//ჯავშანი
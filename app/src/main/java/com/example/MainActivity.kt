package com.example

import android.content.Context
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ChatMessage
import com.example.data.UserMemory
import com.example.ui.ArhanViewModel
import com.example.ui.SpeechState
import com.example.ui.ThemeController
import com.example.ui.VisualMode
import com.example.ui.components.GlowOrb
import com.example.ui.components.MarkdownText
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {

    private var speechRecognizer: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val arhanViewModel: ArhanViewModel = viewModel()
                    ArhanDashboard(viewModel = arhanViewModel, activity = this)
                }
            }
        }
    }

    // Speech Recognition Helper integration
    fun startListening(onResult: (String) -> Unit, onStateChange: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is not fully configured on this node.", Toast.LENGTH_SHORT).show()
            return
        }

        runOnUiThread {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }

                speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        onStateChange("Listening...")
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        onStateChange("Processing response...")
                    }
                    override fun onError(error: Int) {
                        Log.e("ArhanAI", "Speech Recognition Error: $error")
                        onStateChange("Recognition idle")
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull() ?: ""
                        if (text.isNotEmpty()) {
                            onResult(text)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e("ArhanAI", "Failed to start speech listener", e)
            }
        }
    }

    fun stopSpeechRecognitionCombined() {
        runOnUiThread {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (e: Exception) {
                // Ignore silent cleanup
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSpeechRecognitionCombined()
    }
}

@Composable
fun ArhanDashboard(viewModel: ArhanViewModel, activity: MainActivity) {
    val visualMode by viewModel.currentVisualMode.collectAsState()
    val speechState by viewModel.speechState.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val isThinking by viewModel.isThinking.collectAsState()
    val isApiKeyMissing by viewModel.isApiKeyMissing.collectAsState()
    val brainMode by viewModel.brainMode.collectAsState()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf("Chat") }
    var showConfigDrawer by remember { mutableStateOf(false) }

    // Floating Backdrop coordinates and offsets for animated particles
    val transition = rememberInfiniteTransition(label = "stars")
    val starsPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(40000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            ArhanBottomDock(activeTab = activeTab, coreColor = visualMode.coreColor) { targetTab ->
                activeTab = targetTab
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(visualMode.darkBackground)
        ) {
            // 1. Interactive Starfield Canvas backdrop
            val glowBrush = ThemeController.animatedBackgroundGlow(visualMode.glowColor, 0.08f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = 28
                val randomSeed = 1024L
                val r = Random(randomSeed)
                val width = size.width
                val height = size.height

                for (i in 0 until count) {
                    val baseX = r.nextFloat() * width
                    val baseY = r.nextFloat() * height
                    val speed = 0.1f + r.nextFloat() * 0.5f

                    val currentY = (baseY + (starsPhase * speed)) % height
                    val sizeRadius = 1.dp.toPx() + r.nextFloat() * 2.dp.toPx()

                    drawCircle(
                        color = visualMode.coreColor.copy(alpha = 0.2f + (0.3f * r.nextFloat())),
                        radius = sizeRadius,
                        center = Offset(baseX, currentY)
                    )
                }

                // Smooth radial glowing flare in center
                drawCircle(
                    brush = glowBrush,
                    radius = width.coerceAtMost(height) * 0.7f,
                    center = Offset(width / 2f, height / 2f)
                )
            }

            // 2. Main Content Area
            Column(modifier = Modifier.fillMaxSize()) {
                // Futuristic Header Bar
                ArhanHeaderBar(
                    visualMode = visualMode,
                    brainMode = brainMode,
                    onDeleteHistory = { viewModel.clearHistory() },
                    onOpenConfig = { showConfigDrawer = !showConfigDrawer }
                )

                // API Key missing banner
                if (isApiKeyMissing) {
                    ApiKeyWarningBanner(visualMode = visualMode)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(280)) + slideInVertically { it / 14 } togetherWith
                                    fadeOut(animationSpec = tween(200))
                        },
                        label = "tab_transition"
                    ) { currentScreen ->
                        when (currentScreen) {
                            "Chat" -> ChatPanel(
                                messages = messages,
                                isThinking = isThinking,
                                visualMode = visualMode,
                                onSendMessage = { txt, cat -> viewModel.sendMessage(txt, cat) }
                            )

                            "Voice" -> VoicePanel(
                                state = speechState,
                                visualMode = visualMode,
                                viewModel = viewModel,
                                activity = activity
                            )

                            "Memory" -> MemoryPanel(
                                memories = memories,
                                visualMode = visualMode,
                                onAddMemory = { k, v -> viewModel.saveMemoryItem(k, v) },
                                onDeleteMemory = { k -> viewModel.deleteMemoryItem(k) },
                                onClearAll = { viewModel.clearAllMemories() }
                            )

                            "Education" -> EducationPanel(
                                visualMode = visualMode,
                                onSelectPrompt = { promptText, studySubject ->
                                    activeTab = "Chat"
                                    viewModel.sendMessage(promptText, studySubject)
                                }
                            )
                        }
                    }
                }
            }

            // High Tech Config Overlay Drawer Module
            if (showConfigDrawer) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable { showConfigDrawer = false }
                ) {
                    // Drawer container
                    Card(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.7f)
                            .border(1.dp, visualMode.coreColor.copy(alpha = 0.3f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .graphicsLayer { clip = true }
                            .clickable(enabled = false) {}, // Prevent click propagation
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C0E18)),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    ) {
                        ConfigMatrixPanel(
                            visualMode = visualMode,
                            brainMode = brainMode,
                            viewModel = viewModel,
                            onClose = { showConfigDrawer = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArhanHeaderBar(
    visualMode: VisualMode,
    brainMode: String,
    onDeleteHistory: () -> Unit,
    onOpenConfig: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .border(1.dp, visualMode.coreColor.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .background(Color(0xFF03050C).copy(alpha = 0.75f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(visualMode.coreColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ARHAN CORE",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = if (brainMode.contains("pro")) "PRO ENGINE ACTIVE" else "FLASH SYMP-LINK ACTIVE",
                color = visualMode.coreColor.copy(alpha = 0.8f),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = onDeleteHistory,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear logs history",
                    tint = Color.LightGray.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onOpenConfig,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Build,
                    contentDescription = "Open configuration settings",
                    tint = visualMode.coreColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ApiKeyWarningBanner(visualMode: VisualMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(Color(0xFF2C1E18).copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = "Api Key status indicator error",
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Using local simulation fallback. Insert your GEMINI_API_KEY inside the Secrets panel of AI Studio to grant Arhan full cosmic brains.",
            color = Color(0xFFFDE68A),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun ChatPanel(
    messages: List<ChatMessage>,
    isThinking: Boolean,
    visualMode: VisualMode,
    onSendMessage: (String, String) -> Unit
) {
    val listState = rememberLazyListState()
    var draftPrompt by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()

    // Slide history to final item upon message ingestion
    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (messages.isEmpty() && !isThinking) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyChatCard(visualMode = visualMode) { text ->
                    draftPrompt = text
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp)
            ) {
                items(messages) { msg ->
                    ChatBubble(message = msg, visualMode = visualMode)
                }

                if (isThinking) {
                    item {
                        ThinkingBubbleIndicator(visualMode = visualMode)
                    }
                }
            }
        }

        // Subtopic category quick filters
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp, top = 2.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val categoricTags = listOf("General", "Math Solver", "Science", "Coding Workspace", "GK Quiz")
            items(categoricTags) { tag ->
                AssistTag(tag = tag, coreColor = visualMode.coreColor) {
                    draftPrompt = when (tag) {
                        "Math Solver" -> "Solve this equations step-by-step: 2x^2 + 5x - 3 = 0"
                        "Science" -> "Explain the difference between Nuclear Fission and Fusion simply."
                        "Coding Workspace" -> "Write a Javascript snippet to validate email with regex."
                        "GK Quiz" -> "Give me a quick 3-question trivia challenge about ancient history!"
                        else -> "Suggest a technical project topic!"
                    }
                }
            }
        }

        // Input Terminal row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draftPrompt,
                onValueChange = { draftPrompt = it },
                placeholder = {
                    Text(
                        "Transmit instructions to Arhan...",
                        color = Color.LightGray.copy(alpha = 0.5f),
                        fontSize = 14.sp
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, visualMode.coreColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp)),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF090B10).copy(alpha = 0.85f),
                    unfocusedContainerColor = Color(0xFF090B10).copy(alpha = 0.65f),
                    focusedBorderColor = visualMode.coreColor,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                maxLines = 4,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
            )

            FloatingActionButton(
                onClick = {
                    if (draftPrompt.trim().isNotEmpty()) {
                        onSendMessage(draftPrompt, "General")
                        draftPrompt = ""
                    }
                },
                containerColor = visualMode.coreColor,
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier.size(50.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Submit instruction",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyChatCard(visualMode: VisualMode, onQuoteClick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .border(1.dp, visualMode.coreColor.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .background(Color(0xFF04060C).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(visualMode.coreColor.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Home,
                contentDescription = "Communication initial icon",
                tint = visualMode.coreColor,
                modifier = Modifier.size(30.dp)
            )
        }

        Text(
            text = "Welcome to Arhan Core Terminal",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            textAlign = TextAlign.Center
        )

        Text(
            text = "I am ready to compute NCERT answers, write code compilers, trigger text-to-speech feedback, or commit facts to memory.",
            color = Color.LightGray,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
        )

        Divider(color = Color.Gray.copy(alpha = 0.2f))

        Text(
            text = "FAST MACROS - TAP TO TRANSLATE",
            color = visualMode.glowColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            fontFamily = FontFamily.Monospace
        )

        val commands = listOf(
            "Class 10 Math proof of Pythagoras Theorem",
            "Write Javascript function to debounce events",
            "My name is Gudduraj, I code in Python"
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            commands.forEach { cmd ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onQuoteClick(cmd) },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0D101C).copy(alpha = 0.8f)),
                    border = borderStroke(0.5.dp, visualMode.coreColor.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Preset action bolt icon",
                            tint = visualMode.glowColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = cmd,
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            maxLines = 1,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatBubble(message: ChatMessage, visualMode: VisualMode) {
    val isUser = message.role == "user"
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val shape = if (isUser) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    val bubbleBg = if (isUser) {
        visualMode.coreColor.copy(alpha = 0.15f)
    } else {
        Color(0xFF0E1220).copy(alpha = 0.85f)
    }

    val borderStrokeColor = if (isUser) {
        visualMode.coreColor.copy(alpha = 0.45f)
    } else {
        visualMode.glowColor.copy(alpha = 0.15f)
    }

    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = formatter.format(Date(message.timestamp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalAlignment = alignment
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(1.dp, borderStrokeColor, shape),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = bubbleBg)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Sender status indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "OPERATOR" else "ARHAN SYNAPSE",
                        color = if (isUser) visualMode.coreColor else visualMode.glowColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = formattedTime,
                        color = Color.Gray,
                        fontSize = 9.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                MarkdownText(
                    text = message.message,
                    textColor = Color.White,
                    accentColor = visualMode.coreColor
                )
            }
        }
    }
}

@Composable
fun ThinkingBubbleIndicator(visualMode: VisualMode) {
    val infiniteTransition = rememberInfiniteTransition(label = "thought")
    val dotAlpha1 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(animation = tween(600, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "dot1"
    )
    val dotAlpha2 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(animation = tween(600, delayMillis = 200, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "dot2"
    )
    val dotAlpha3 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(animation = tween(600, delayMillis = 400, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "dot3"
    )

    Row(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .background(Color(0xFF0B0D15), RoundedCornerShape(12.dp))
            .border(1.2.dp, visualMode.coreColor.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Compiling Synapses",
            color = Color.LightGray,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(visualMode.coreColor.copy(alpha = dotAlpha1)))
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(visualMode.coreColor.copy(alpha = dotAlpha2)))
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(visualMode.coreColor.copy(alpha = dotAlpha3)))
    }
}

@Composable
fun AssistTag(tag: String, coreColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .border(0.5.dp, coreColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .background(coreColor.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = tag,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun VoicePanel(
    state: SpeechState,
    visualMode: VisualMode,
    viewModel: ArhanViewModel,
    activity: MainActivity
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var transcriptionLog by remember { mutableStateOf("Ready to receive vocal commands.") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "VOCAL TELE-LINK NETWORK",
            color = Color.LightGray,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        // Floating Dynamic Orb
        GlowOrb(
            state = state,
            coreColor = visualMode.coreColor,
            glowColor = visualMode.glowColor,
            onClick = {
                if (state == SpeechState.SPEAKING) {
                    viewModel.stopSpeaking()
                } else if (!isRecording) {
                    isRecording = true
                    transcriptionLog = "Listening for audio frequencies..."
                    activity.startListening(
                        onResult = { text ->
                            isRecording = false
                            transcriptionLog = "Voice prompt accepted: \"$text\""
                            viewModel.sendMessage(text, "Voice Assistant")
                        },
                        onStateChange = { status ->
                            transcriptionLog = status
                        }
                    )
                } else {
                    isRecording = false
                    transcriptionLog = "Audio link paused."
                    activity.stopSpeechRecognitionCombined()
                }
            }
        )

        // Interactive status caption box
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, visualMode.coreColor.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF070912).copy(alpha = 0.8f))
        ) {
            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = when (state) {
                        SpeechState.IDLE -> if (isRecording) "RECORDING LINK ACTIVE" else "VOCAL IDLE"
                        SpeechState.LISTENING -> "HEARING INCOMING AUDIO"
                        SpeechState.THINKING -> "CRUNCHING DIGITAL RESPONSE"
                        SpeechState.SPEAKING -> "TRANSMITTING VOCAL WAVES"
                    },
                    color = visualMode.coreColor,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = transcriptionLog,
                    color = Color.White,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }

        // Voice simulator quick triggers (Allows manual demo in isolated environments)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "SIMULATE INTEGRATED VOICE PHRASES",
                color = Color.LightGray.copy(alpha = 0.6f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val voiceDirects = listOf(
                    "My name is Gudduraj, speak out loud!" to "My name is Gudduraj",
                    "Explain Physics of light reflections" to "Explain refraction and Light reflection in NCERT styles"
                )

                voiceDirects.forEach { pair ->
                    Button(
                        onClick = {
                            viewModel.setVoiceFeedback(true)
                            transcriptionLog = "Mock user prompt: \"${pair.second}\""
                            viewModel.triggerSimulatedVoiceHearing(pair.second)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF13172E)),
                        border = borderStroke(0.5.dp, visualMode.coreColor.copy(alpha = 0.3f)),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(6.dp)
                    ) {
                        Text(
                            text = pair.first,
                            color = Color.White,
                            fontSize = 10.sp,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MemoryPanel(
    memories: List<UserMemory>,
    visualMode: VisualMode,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var rawKey by remember { mutableStateOf("") }
    var rawValue by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "ARHAN LOCAL MEMORY MATRIX",
            color = Color.LightGray,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )

        // Manual record injector
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, visualMode.coreColor.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF090A11).copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "INJECT NEURAL FACT",
                    color = visualMode.coreColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rawKey,
                        onValueChange = { rawKey = it },
                        placeholder = { Text("Memory Key (e.g. Hobby)", fontSize = 11.sp, color = Color.Gray) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = visualMode.coreColor,
                            unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
                    )

                    OutlinedTextField(
                        value = rawValue,
                        onValueChange = { rawValue = it },
                        placeholder = { Text("Memory Value", fontSize = 11.sp, color = Color.Gray) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = visualMode.coreColor,
                            unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
                    )
                }

                Button(
                    onClick = {
                        if (rawKey.trim().isNotEmpty() && rawValue.trim().isNotEmpty()) {
                            onAddMemory(rawKey.trim(), rawValue.trim())
                            rawKey = ""
                            rawValue = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = visualMode.coreColor),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Submit key memory",
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Inject into Memory core", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // List memories
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "COMMITTED FACTS (${memories.size})",
                color = visualMode.glowColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            if (memories.isNotEmpty()) {
                Text(
                    text = "CLEAR DATABASE",
                    color = Color.Red.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClearAll() }
                )
            }
        }

        if (memories.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Arhan's memory banks are currently clean. Tell the bot 'My name is Gudduraj' or 'I live on the Moon' to automatically commit neural nodes.",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(memories) { mem ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1221).copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                            .border(1.dp, visualMode.coreColor.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mem.key.uppercase(),
                                color = visualMode.coreColor,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = mem.value,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        IconButton(
                            onClick = { onDeleteMemory(mem.key) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Erase target entry key",
                                tint = Color.Gray,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EducationPanel(
    visualMode: VisualMode,
    onSelectPrompt: (String, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "NCERT EDUCATION MODULES",
            color = Color.LightGray,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )

        val educationBoards = listOf(
            EducationBoardItem(
                subject = "Mathematics Solver",
                icon = Icons.Default.Add,
                description = "Algebra, calculus, geometry theories and arithmetic logic solver.",
                prompts = listOf(
                    "State and explain the Quadratic Formula with an example.",
                    "Solve step-by-step: 3y + 9 = 24",
                    "Explain the concept of Arithmetic Progressions (AP)."
                )
            ),
            EducationBoardItem(
                subject = "Science Lab",
                icon = Icons.Default.Info,
                description = "Physics equations, periodic chemistry details, and biology structures.",
                prompts = listOf(
                    "Explain Mendeleev's periodic table rules.",
                    "Draft definitions of Ohm's Law and its mathematical formulas.",
                    "What are raw differences of Arteries and Veins?"
                )
            ),
            EducationBoardItem(
                subject = "Social Studies & History",
                icon = Icons.Default.List,
                description = "History summaries, geographic topologies, and economics outlines.",
                prompts = listOf(
                    "Provide summary notes of the French Revolution for Class 10.",
                    "What are primary objectives of India's Five Year Plans?",
                    "Distinguish between renewable and non-renewable energy resources."
                )
            )
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(educationBoards) { board ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, visualMode.coreColor.copy(alpha = 0.15f), RoundedCornerShape(14.dp)),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF080B15).copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(visualMode.coreColor.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = board.icon,
                                    contentDescription = "Module illustrative icon",
                                    tint = visualMode.coreColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = board.subject,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = board.description,
                                    color = Color.Gray,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "PREBUILT SOLVERS (TAP LINK)",
                            color = visualMode.glowColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        board.prompts.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(Color(0xFF0F1325), RoundedCornerShape(8.dp))
                                    .clickable { onSelectPrompt(p, board.subject) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Trigger link",
                                    tint = visualMode.coreColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = p,
                                    color = Color.LightGray,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class EducationBoardItem(
    val subject: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val description: String,
    val prompts: List<String>
)

@Composable
fun ConfigMatrixPanel(
    visualMode: VisualMode,
    brainMode: String,
    viewModel: ArhanViewModel,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "NEURAL SHADER SYNAPSE CONTROLLER",
                color = Color.White,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Minimize drawer",
                    tint = Color.LightGray
                )
            }
        }

        Divider(color = Color.Gray.copy(alpha = 0.2f))

        // Brain Engine Switcher
        Text(
            text = "SELECT ADVANCED COGNITIVE MODEL",
            color = visualMode.coreColor,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val engines = listOf(
                "gemini-3.5-flash" to "FLASH v1.0",
                "gemini-3.1-pro-preview" to "PRO CORE"
            )

            engines.forEach { pair ->
                val active = brainMode == pair.first
                Button(
                    onClick = { viewModel.setBrainMode(pair.first) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) visualMode.coreColor else Color(0xFF151829)
                    ),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    Text(
                        text = pair.second,
                        color = if (active) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Custom Visual preset colors (The 50+ moving animated configurations presets selection)
        Text(
            text = "SELECT THEME SHADER PROTOCOL",
            color = visualMode.coreColor,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(VisualMode.values().toList()) { mode ->
                val active = visualMode == mode
                Box(
                    modifier = Modifier
                        .border(
                            1.5.dp,
                            if (active) Color.White else mode.coreColor.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp)
                        )
                        .background(mode.darkBackground, RoundedCornerShape(8.dp))
                        .clickable { viewModel.setVisualMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = mode.displayName,
                        color = if (active) Color.White else Color.Gray,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // TTS Pitch & Speed controllers
        Text(
            text = "VOCAL CHIP SYSTEM MODULATION",
            color = visualMode.coreColor,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141727), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Voice Feedbacks Speeches", color = Color.White, fontSize = 12.sp)
            Switch(
                checked = viewModel.isVoiceEnabled(),
                onCheckedChange = { viewModel.setVoiceFeedback(it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = visualMode.coreColor
                )
            )
        }

        // Sliders
        if (viewModel.isVoiceEnabled()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Vocal Speeches Pitch: ${String.format("%.2f", viewModel.speechPitch.value)}",
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = viewModel.speechPitch.value,
                        onValueChange = { viewModel.speechPitch.value = it },
                        valueRange = 0.5f..1.8f,
                        modifier = Modifier.width(180.dp),
                        colors = SliderDefaults.colors(thumbColor = visualMode.coreColor, activeTrackColor = visualMode.coreColor)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Declamations Speed: ${String.format("%.2f", viewModel.speechSpeed.value)}",
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = viewModel.speechSpeed.value,
                        onValueChange = { viewModel.speechSpeed.value = it },
                        valueRange = 0.5f..1.8f,
                        modifier = Modifier.width(180.dp),
                        colors = SliderDefaults.colors(thumbColor = visualMode.coreColor, activeTrackColor = visualMode.coreColor)
                    )
                }
            }
        }
    }
}

@Composable
fun ArhanBottomDock(
    activeTab: String,
    coreColor: Color,
    onTabSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(64.dp)
            .background(Color(0xFF03050B))
            .border(0.5.dp, Color.Gray.copy(alpha = 0.15f)),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val menuItems = listOf(
            MenuDocItem("Chat", Icons.Default.Home),
            MenuDocItem("Voice", Icons.Default.Notifications),
            MenuDocItem("Memory", Icons.Default.Person),
            MenuDocItem("Education", Icons.Default.List)
        )

        menuItems.forEach { item ->
            val isActive = activeTab == item.tabName
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onTabSelected(item.tabName) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = "Tab menu redirection icon",
                    tint = if (isActive) coreColor else Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.tabName,
                    color = if (isActive) Color.White else Color.Gray,
                    fontSize = 10.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }
    }
}

data class MenuDocItem(
    val tabName: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

// Helper to clean helper expressions of borderStroke
fun borderStroke(width: androidx.compose.ui.unit.Dp, color: Color) = androidx.compose.foundation.BorderStroke(width, color)

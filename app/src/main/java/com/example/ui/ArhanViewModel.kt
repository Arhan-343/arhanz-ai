package com.example.ui

import android.app.Application
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ChatDatabase
import com.example.data.ChatMessage
import com.example.data.UserMemory
import com.example.network.Content
import com.example.network.GeminiClient
import com.example.network.GeminiRequest
import com.example.network.GenerationConfig
import com.example.network.Part
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class SpeechState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

class ArhanViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val db = ChatDatabase.getDatabase(application)
    private val chatDao = db.chatDao()
    private val memoryDao = db.memoryDao()

    // UI States
    val messages: StateFlow<List<ChatMessage>> = chatDao.getAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<UserMemory>> = memoryDao.getAllMemories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentVisualMode = MutableStateFlow(VisualMode.CYBERPUNK)
    val currentVisualMode: StateFlow<VisualMode> = _currentVisualMode.asStateFlow()

    private val _speechState = MutableStateFlow(SpeechState.IDLE)
    val speechState: StateFlow<SpeechState> = _speechState.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _brainMode = MutableStateFlow("gemini-3.5-flash") // vs "gemini-3.1-pro-preview"
    val brainMode: StateFlow<String> = _brainMode.asStateFlow()

    // Speech Adjustments
    var speechPitch = mutableStateOf(1.05f)
    var speechSpeed = mutableStateOf(1.0f)
    private var isVoiceFeedbackEnabled = mutableStateOf(false)

    // TTS Engine
    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false

    // Warning state for missing API key
    private val _isApiKeyMissing = MutableStateFlow(false)
    val isApiKeyMissing: StateFlow<Boolean> = _isApiKeyMissing.asStateFlow()

    init {
        tts = TextToSpeech(application, this)
        checkApiKey()
    }

    private fun checkApiKey() {
        val key = BuildConfig.GEMINI_API_KEY
        _isApiKeyMissing.value = key.isEmpty() || key == "MY_GEMINI_API_KEY"
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsInitialized = true
        } else {
            Log.e("ArhanAI", "TTS Initialization Failed")
        }
    }

    fun setVisualMode(mode: VisualMode) {
        _currentVisualMode.value = mode
    }

    fun setBrainMode(mode: String) {
        _brainMode.value = mode
    }

    fun setVoiceFeedback(enabled: Boolean) {
        isVoiceFeedbackEnabled.value = enabled
        if (!enabled) {
            stopSpeaking()
        }
    }

    fun isVoiceEnabled() = isVoiceFeedbackEnabled.value

    fun sendMessage(text: String, category: String = "General") {
        if (text.trim().isEmpty()) return

        viewModelScope.launch {
            // 1. Insert User Message
            val userMsg = ChatMessage(role = "user", message = text, category = category)
            chatDao.insertMessage(userMsg)

            // 2. Scan and Auto-extract Memory Local Regex scanning
            autoScanMemory(text)

            // 3. Trigger Thinking State
            _isThinking.value = true
            if (isVoiceFeedbackEnabled.value) {
                _speechState.value = SpeechState.THINKING
            }

            // 4. Fetch Response from Gemini
            val responseText = requestGeminiResponse(text, category)

            // 5. Insert Assistant Message
            val assistantMsg = ChatMessage(role = "assistant", message = responseText, category = category)
            chatDao.insertMessage(assistantMsg)

            _isThinking.value = false

            // 6. Speak out loud if Voice feedback enabled
            if (isVoiceFeedbackEnabled.value) {
                speakOutLoud(responseText)
            } else {
                _speechState.value = SpeechState.IDLE
            }
        }
    }

    private suspend fun requestGeminiResponse(prompt: String, category: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext getLocalSimulatedResponse(prompt, category)
        }

        try {
            // Load memory parameters to shape personal behavior
            val memoryList = memoryDao.getAllMemories().first()
            val memoryBlocks = memoryList.joinToString("\n") { "- ${it.key}: ${it.value}" }

            val systemInstruction = """
                You are Arhan AI, a next-generation high-fidelity AI companion, NCERT tutor, and coding wizard.
                
                CORE IDENTITY:
                - Always speak as helpful, fast, ultra-modern companion.
                - When asked technical concepts, generate clean markdown tables or pre-formatted code frames.
                - Highly precise: No redundant disclaimers.
                
                USER PREFERENCES & CONTEXT MEMORY:
                $memoryBlocks
                
                Current active focus subject is: $category
            """.trimIndent()

            val contents = mutableListOf<Content>()
            
            // Build simple contextual messaging history from the database to assist continuity
            val history = chatDao.getAllMessages().first().takeLast(8) // Pass the last 8 messages for context
            history.forEach { msg ->
                val role = if (msg.role == "user") "user" else "model"
                contents.add(Content(role = role, parts = listOf(Part(text = msg.message))))
            }

            // Ensure the latest prompt is at the end if not already appended
            if (history.none { it.message == prompt }) {
                contents.add(Content(role = "user", parts = listOf(Part(text = prompt))))
            }

            val request = GeminiRequest(
                contents = contents,
                systemInstruction = Content(parts = listOf(Part(text = systemInstruction))),
                generationConfig = GenerationConfig(temperature = 0.75f)
            )

            val model = _brainMode.value
            val response = GeminiClient.service.generateContent(model = model, apiKey = apiKey, request = request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text 
                ?: "I was unable to secure a digital signature from my core network. Let's try again."
        } catch (e: Exception) {
            Log.e("ArhanAI", "Network failure requesting Gemini API", e)
            "Core Synapse Interrupted: ${e.localizedMessage ?: "Unable to establish secure node communication."}\n(Verify your internet connection or Gemini API Key configuration.)"
        }
    }

    private fun autoScanMemory(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lower = text.lowercase()
            
            // Match Name
            val nameRegex = Regex("(?:my name is|i am called|call me) ([a-zA-Z0-9 ]+)")
            nameRegex.find(lower)?.let { match ->
                val name = match.groupValues[1].trim()
                if (name.isNotEmpty()) {
                    memoryDao.saveMemory(UserMemory(key = "Name", value = name))
                }
            }

            // Match Programming / Language preference
            if (lower.contains("i code in") || lower.contains("i programming in") || lower.contains("my favorite language is")) {
                val languages = listOf("python", "javascript", "kotlin", "java", "typescript", "c++", "rust")
                for (lang in languages) {
                    if (lower.contains(lang)) {
                        memoryDao.saveMemory(UserMemory(key = "Coding Language", value = lang.capitalize(Locale.ROOT)))
                        break
                    }
                }
            }

            // Match Academic grade / education target
            if (lower.contains("preparing for") || lower.contains("preparing exams") || lower.contains("i am in class")) {
                val exams = listOf("ncert", "class 10", "class 12", "jee", "neet", "exams")
                for (exam in exams) {
                    if (lower.contains(exam)) {
                        memoryDao.saveMemory(UserMemory(key = "Academic Track", value = exam.uppercase(Locale.ROOT)))
                        break
                    }
                }
            }

            // Match General interest / hobby
            val hobbyRegex = Regex("(?:i love|i really like|my hobby is) ([a-zA-Z0-9 ]+)")
            hobbyRegex.find(lower)?.let { match ->
                val hobby = match.groupValues[1].trim()
                if (hobby.isNotEmpty() && !hobby.contains("chat") && !hobby.contains("help")) {
                    memoryDao.saveMemory(UserMemory(key = "Interests", value = hobby))
                }
            }
        }
    }

    fun saveMemoryItem(key: String, value: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDao.saveMemory(UserMemory(key = key, value = value))
        }
    }

    fun deleteMemoryItem(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDao.deleteMemoryByKey(key)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDao.clearMemories()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            chatDao.clearHistory()
            stopSpeaking()
            _speechState.value = SpeechState.IDLE
        }
    }

    // TTS Speaking logic
    private fun speakOutLoud(text: String) {
        if (!isTtsInitialized || tts == null) return

        _speechState.value = SpeechState.SPEAKING
        
        // Remove markdown elements or symbols for clean recitation
        val cleanSpeechText = text
            .replace(Regex("`{3}[\\s\\S]*?`{3}"), "[code block bypassed]")
            .replace(Regex("[#*`_]"), "")
            .take(300) // Keep recitation concise for speech output comfort

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "arhan_utterance")
        }

        tts?.setPitch(speechPitch.value)
        tts?.setSpeechRate(speechSpeed.value)
        
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                _speechState.value = SpeechState.IDLE
            }
            override fun onError(utteranceId: String?) {
                _speechState.value = SpeechState.IDLE
            }
        })

        tts?.speak(cleanSpeechText, TextToSpeech.QUEUE_FLUSH, params, "arhan_utterance")
    }

    fun stopSpeaking() {
        if (isTtsInitialized && tts != null) {
            tts?.stop()
        }
        _speechState.value = SpeechState.IDLE
    }

    fun triggerSimulatedVoiceHearing(simulatedText: String) {
        if (simulatedText.trim().isEmpty()) return
        
        viewModelScope.launch {
            _speechState.value = SpeechState.LISTENING
            _isThinking.value = true
            
            // Short artificial pause to look extremely cool and realistic
            withContext(Dispatchers.IO) { Thread.sleep(1200) }
            
            sendMessage(simulatedText, "Voice Assistant")
        }
    }

    // High fidelity offline fallback simulator
    private fun getLocalSimulatedResponse(prompt: String, category: String): String {
        val lower = prompt.lowercase()
        val userMemories = memories.value
        val nameMem = userMemories.find { it.key.equals("Name", true) }?.value ?: "Companion"

        return when {
            lower.contains("hello") || lower.contains("hi") || lower.contains("hey") -> {
                "Hello, $nameMem! I am **Arhan AI**.\n\nI am currently running in **Local Synapse Mode** because your Gemini API key has not been injected yet. You can still test my voice synthesis, theme shaders, and memory matrices!\n\nTo give me full cosmic intelligence, please go to the **AI Studio Secrets panel** and enter your `GEMINI_API_KEY`."
            }
            lower.contains("name") -> {
                "My name is **Arhan AI**. I recognize you as **$nameMem**! You can update what I know about you in the Memory Matrix tab above or simply tell me more."
            }
            lower.contains("subject") || lower.contains("ncert") || lower.contains("science") || lower.contains("math") -> {
                "In NCERT $category Studies:\n\n- **Science**: Acid bases react with metals to produce Hydrogen gas.\n- **Math**: Quadratic roots can be calculated via $-b \\pm \\sqrt{b^2 - 4ac} / 2a$.\n\n*Configure the Gemini API Key to let me solve complex homework questions!*"
            }
            lower.contains("coding") || lower.contains("code") || lower.contains("javascript") || lower.contains("python") -> {
                "Here is an optimized **Python Fibonnaci** function for your references:\n\n```python\ndef fib(n):\n    if n <= 1: return n\n    return fib(n-1) + fib(n-2)\n\nprint([fib(i) for i in range(10)])\n```"
            }
            lower.contains("memory") || lower.contains("remember") -> {
                "Your active **Memory Profile** includes:\n" + userMemories.joinToString("\n") { "- **${it.key}**: ${it.value}" } + "\n\nAny statement you make containing 'my name is' or 'i love' is parsed and committed."
            }
            else -> {
                "Received your prompt: *\"$prompt\"*\n\nSince Gemini key is empty, here is secondary assistance in **$category**:\n\n1. **Voice Mode**: Toggle the mic orb to hear tts recitations.\n2. **Custom Themes**: Press the theme matrix tiles below to alter 50+ background colors.\n3. **NCERT Helpers**: Try clicking any preset prompt icon!"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (isTtsInitialized) {
            tts?.shutdown()
        }
    }
}

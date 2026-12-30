
package com.astap.beta

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.*
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        setContent {
            AstapApp()
        }
    }
}

data class Message(
    val text: String,
    val user: Boolean,
    val imagePath: String? = null
)

data class ChatData(
    val id: String,
    val title: String,
    val messages: List<Message>
)

data class ThemeColors(
    val background: Color,
    val panel: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val bubble: Color
)

fun getTheme(name: String): ThemeColors {
    return when (name) {
        "Новогодняя" -> ThemeColors(
            Color(0xFF080D1B),
            Color(0xFF121D31),
            Color.White,
            Color(0xFF9EADC5),
            Color(0xFF80C8FF),
            Color(0xFF1A2A43)
        )

        "Белая" -> ThemeColors(
            Color(0xFFF4F2FA),
            Color.White,
            Color(0xFF171323),
            Color(0xFF777184),
            Color(0xFF7545C8),
            Color(0xFFEAE5F4)
        )

        "Чёрно-белая" -> ThemeColors(
            Color.Black,
            Color(0xFF171717),
            Color.White,
            Color(0xFFBDBDBD),
            Color(0xFF999999),
            Color(0xFF242424)
        )

        else -> ThemeColors(
            Color(0xFF0D0A16),
            Color(0xFF191426),
            Color.White,
            Color(0xFFAAA2B8),
            Color(0xFFAC75FF),
            Color(0xFF241D34)
        )
    }
}

fun createChat(): ChatData {
    return ChatData(
        UUID.randomUUID().toString(),
        "Новый чат",
        listOf(
            Message(
                "Привет! Я ASTAP BETA 💜 Чем могу помочь?",
                false
            )
        )
    )
}

fun loadChats(context: Context): List<ChatData> {
    return try {
        val prefs = context.getSharedPreferences(
            "astap",
            Context.MODE_PRIVATE
        )

        val array = JSONArray(
            prefs.getString("saved_chats", "[]") ?: "[]"
        )

        val result = mutableListOf<ChatData>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val messageArray = obj.optJSONArray("messages") ?: JSONArray()
            val messages = mutableListOf<Message>()

            for (j in 0 until messageArray.length()) {
                val m = messageArray.getJSONObject(j)

                messages.add(
                    Message(
                        m.optString("text"),
                        m.optBoolean("user"),
                        m.optString("imagePath").takeIf {
                            it.isNotBlank()
                        }
                    )
                )
            }

            result.add(
                ChatData(
                    obj.optString("id", UUID.randomUUID().toString()),
                    obj.optString("title", "Чат"),
                    messages
                )
            )
        }

        result
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveChats(
    context: Context,
    chats: List<ChatData>,
    currentId: String
) {
    try {
        val array = JSONArray()

        chats.forEach { chat ->
            val messages = JSONArray()

            chat.messages.forEach { message ->
                messages.put(
                    JSONObject()
                        .put("text", message.text)
                        .put("user", message.user)
                        .put("imagePath", message.imagePath ?: "")
                )
            }

            array.put(
                JSONObject()
                    .put("id", chat.id)
                    .put("title", chat.title)
                    .put("messages", messages)
            )
        }

        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
            .edit()
            .putString("saved_chats", array.toString())
            .putString("current_chat_id", currentId)
            .apply()
    } catch (_: Exception) {
    }
}

fun copyImage(context: Context, uri: Uri): String? {
    return try {
        val folder = File(context.filesDir, "astap_photos")
        folder.mkdirs()

        val target = File(
            folder,
            "${UUID.randomUUID()}.jpg"
        )

        val input = if (uri.scheme == "file") {
            File(uri.path!!).inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        } ?: return null

        input.use { source ->
            target.outputStream().use { output ->
                source.copyTo(output)
            }
        }

        target.absolutePath
    } catch (_: Exception) {
        null
    }
}

fun cleanMathText(input: String): String {
    var result = input

    val replacements = mapOf(
        "\\angle" to "∠",
        "\\measuredangle" to "∠",
        "\\degree" to "°",
        "\\circ" to "°",
        "\\times" to "×",
        "\\cdot" to "·",
        "\\pi" to "π",
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\theta" to "θ",
        "\\neq" to "≠",
        "\\leq" to "≤",
        "\\geq" to "≥",
        "\\approx" to "≈",
        "\\infty" to "∞",
        "\\pm" to "±",
        "\\rightarrow" to "→",
        "\\to" to "→"
    )

    replacements.forEach { (from, to) ->
        result = result.replace(from, to)
    }

    result = result
        .replace("\\(", "")
        .replace("\\)", "")
        .replace("\\[", "")
        .replace("\\]", "")
        .replace("\\,", " ")
        .replace("\\;", " ")
        .replace("\\!", "")
        .replace("$", "")
        .replace("\\text{", "")
        .replace("\\mathrm{", "")
        .replace("\\mathbf{", "")
        .replace(Regex("""\\[a-zA-Z]+"""), "")
        .replace("{", "")
        .replace("}", "")

    result = result.replace(
        Regex("""[ \t]+"""),
        " "
    )

    result = result.replace(
        Regex("""\n[ \t]+"""),
        "\n"
    )

    result = result.replace(
        Regex("""\n{3,}"""),
        "\n\n"
    )

    return result.trim()
}

suspend fun askGroq(
    apiKey: String,
    oldMessages: List<Message>,
    question: String,
    imagePath: String?
): String = withContext(Dispatchers.IO) {

    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    val systemPrompt = """
Ты — ASTAP BETA, умный ИИ-помощник.

ОБЩЕНИЕ:
- Отвечай на русском языке.
- Будь дружелюбным, внимательным и понятным.
- Учитывай предыдущие сообщения этого чата.
- Понимай короткие уточнения вроде "почему?", "а дальше?",
  "объясни второй шаг", "а это как?" по истории разговора.
- Не заставляй пользователя повторять уже сказанное.
- Если контекста недостаточно, задай уточняющий вопрос.
- Разделяй длинные ответы на абзацы.

МАТЕМАТИКА:
- Объясняй решение пошагово.
- Показывай формулы и подстановку.
- Проверяй вычисления.
- Не пропускай важные шаги.

ГЕОМЕТРИЯ:
Если нужен чертёж, добавляй в конец ответа блок:

[[DRAWING]]
{"shapes":[
{"type":"line","points":[[15,80],[50,15]]},
{"type":"line","points":[[50,15],[85,80]]},
{"type":"line","points":[[85,80],[15,80]]},
{"type":"text","at":[10,85],"value":"A"},
{"type":"text","at":[50,10],"value":"B"},
{"type":"text","at":[88,85],"value":"C"}
]}
[[/DRAWING]]

Координаты от 0 до 100.
Типы: line, polyline, polygon, circle, point, text, angle, axes.
JSON должен быть корректным.
Для обычных вопросов чертёж не добавляй.

ФОТО:
- Внимательно анализируй приложенные фотографии.
- Если изображение нечёткое, попроси прислать его ещё раз.
- Не выдумывай детали, которых не видно.

Не выдумывай факты. Если не уверен, скажи об этом.
""".trimIndent()

    val history = JSONArray()

    history.put(
        JSONObject()
            .put("role", "system")
            .put("content", systemPrompt)
    )

    // Передаём предыдущие сообщения текущего чата.
    // Последнее сообщение добавляется ниже отдельно.
    oldMessages.takeLast(30).forEach { message ->

        val previousContent = if (message.imagePath != null) {
            message.text +
                "\n[В предыдущем сообщении пользователь прикреплял фотографию.]"
        } else {
            message.text
        }

        history.put(
            JSONObject()
                .put(
                    "role",
                    if (message.user) "user" else "assistant"
                )
                .put("content", previousContent)
        )
    }

    val latestContent: Any = if (imagePath != null) {
        val bytes = File(imagePath).readBytes()
        val encoded = Base64.encodeToString(
            bytes,
            Base64.NO_WRAP
        )

        JSONArray()
            .put(
                JSONObject()
                    .put("type", "text")
                    .put("text", question)
            )
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put(
                            "url",
                            "data:image/jpeg;base64,$encoded"
                        )
                    )
            )
    } else {
        question
    }

    history.put(
        JSONObject()
            .put("role", "user")
            .put("content", latestContent)
    )

    val model = if (imagePath != null) {
        "qwen/qwen3.8-27b"
    } else {
        "openai/gpt-oss-120b"
    }

    val json = JSONObject()
        .put("model", model)
        .put("messages", history)
        .put("temperature", 0.5)
        .put("max_tokens", 4096)

    val request = Request.Builder()
        .url("https://api.groq.com/openai/v1/chat/completions")
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("Content-Type", "application/json")
        .post(
            json.toString().toRequestBody(
                "application/json".toMediaType()
            )
        )
        .build()

    client.newCall(request).execute().use { response ->

        val responseBody = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            throw Exception(
                "Groq API ${response.code}: $responseBody"
            )
        }

        val result = JSONObject(responseBody)
        val choices = result.optJSONArray("choices")
            ?: throw Exception("Groq не вернул ответ")

        if (choices.length() == 0) {
            throw Exception("Пустой ответ Groq")
        }

        val answer = choices
            .getJSONObject(0)
            .getJSONObject("message")
            .optString("content", "")

        if (answer.isBlank()) {
            throw Exception("Модель вернула пустой ответ")
        }

        answer
    }
}

@Composable
fun AstapApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
    }

    val chats = remember {
        mutableStateListOf<ChatData>().apply {
            addAll(loadChats(context))
        }
    }

    if (chats.isEmpty()) {
        chats.add(createChat())
    }

    var currentId by remember {
        mutableStateOf(
            prefs.getString("current_chat_id", null)
                ?.takeIf { id -> chats.any { it.id == id } }
                ?: chats.first().id
        )
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }

    var themeName by remember {
        mutableStateOf(
            prefs.getString("theme", "Чёрная") ?: "Чёрная"
        )
    }

    var prompt by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<String?>(null) }
    var previewPath by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()
    val colors = getTheme(themeName)

    val currentChat = chats.firstOrNull {
        it.id == currentId
    } ?: chats.first()

    val currentMessages = currentChat.messages

    fun persist() {
        saveChats(context, chats.toList(), currentId)
    }

    fun updateChat(updated: ChatData) {
        val index = chats.indexOfFirst {
            it.id == updated.id
        }

        if (index >= 0) {
            chats[index] = updated
            persist()
        }
    }

    fun newChat() {
        val chat = createChat()
        chats.add(0, chat)
        currentId = chat.id
        prompt = ""
        selectedImage = null
        showSettings = false
        persist()
    }

    fun deleteChat(id: String) {
        chats.removeAll { it.id == id }

        if (chats.isEmpty()) {
            val chat = createChat()
            chats.add(chat)
            currentId = chat.id
        } else if (currentId == id) {
            currentId = chats.first().id
        }

        persist()
    }

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImage = copyImage(context, uri)
            if (selectedImage == null) {
                errorMessage = "Не удалось открыть фотографию"
            }
        }
    }

    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            try {
                val folder = File(context.filesDir, "astap_photos")
                folder.mkdirs()
                val file = File(folder, "${UUID.randomUUID()}.jpg")

                file.outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
                }

                selectedImage = file.absolutePath
            } catch (e: Exception) {
                errorMessage = "Не удалось сохранить фотографию"
            }
        }
    }

    fun sendMessage() {
        val question = prompt.trim()
        val image = selectedImage

        if (loading || (question.isEmpty() && image == null)) return

        if (apiKey.isBlank()) {
            showSettings = true
            errorMessage = "Сначала добавь API-ключ Groq в настройках."
            return
        }

        val chatId = currentId
        val oldMessages = chats.firstOrNull {
            it.id == chatId
        }?.messages ?: emptyList()

        val actualQuestion = question.ifBlank {
            "Что изображено на этой фотографии? Объясни подробно."
        }

        val userMessage = Message(
            actualQuestion,
            true,
            image
        )

        val newTitle = if (
            currentChat.title == "Новый чат" &&
            question.isNotBlank()
        ) {
            question.take(35)
        } else {
            currentChat.title
        }

        updateChat(
            currentChat.copy(
                title = newTitle,
                messages = oldMessages + userMessage
            )
        )

        prompt = ""
        selectedImage = null
        loading = true

        scope.launch {
            val answer = try {
                withContext(Dispatchers.IO) {
                    askGroq(
                        apiKey = apiKey.trim(),
                        oldMessages = oldMessages,
                        question = actualQuestion,
                        imagePath = image
                    )
                }
            } catch (e: Exception) {
                "Ошибка: ${e.message ?: "Не удалось получить ответ"}"
            }

            val latest = chats.firstOrNull {
                it.id == chatId
            }

            if (latest != null) {
                updateChat(
                    latest.copy(
                        messages = latest.messages + Message(
                            answer,
                            false
                        )
                    )
                )
            }

            loading = false
        }
    }

    LaunchedEffect(currentId, currentMessages.size, loading) {
        if (currentMessages.isNotEmpty()) {
            val last = currentMessages.size - 1 +
                if (loading) 1 else 0

            listState.animateScrollToItem(last)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.panel,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(310.dp)
            ) {
                Spacer(Modifier.height(20.dp))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(43.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            null,
                            tint = colors.accent
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            "ASTAP BETA",
                            color = colors.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "Твой AI-помощник",
                            color = colors.secondary,
                            fontSize = 11.sp
                        )
                    }

                    IconButton(onClick = {
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(
                            Icons.Default.Close,
                            null,
                            tint = colors.text
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Button(
                    onClick = {
                        newChat()
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent
                    )
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Новый чат", fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    "ИСТОРИЯ",
                    color = colors.secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(
                        horizontal = 20.dp,
                        vertical = 8.dp
                    )
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(chats.toList(), key = { it.id }) { chat ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    if (chat.id == currentId && !showSettings)
                                        colors.accent.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    currentId = chat.id
                                    showSettings = false
                                    prompt = ""
                                    selectedImage = null
                                    persist()
                                    scope.launch { drawerState.close() }
                                }
                                .padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.ChatBubbleOutline,
                                null,
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp)
                            )

                            Spacer(Modifier.width(10.dp))

                            Text(
                                chat.title,
                                color = colors.text,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                                fontSize = 13.sp
                            )

                            IconButton(
                                onClick = {
                                    deleteChat(chat.id)
                                },
                                modifier = Modifier.size(35.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    "Удалить",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = colors.secondary.copy(alpha = 0.2f)
                )

                NavigationDrawerItem(
                    label = {
                        Text("Настройки", color = colors.text)
                    },
                    selected = showSettings,
                    onClick = {
                        showSettings = true
                        scope.launch { drawerState.close() }
                    },
                    icon = {
                        Icon(
                            Icons.Default.Settings,
                            null,
                            tint = colors.accent
                        )
                    },
                    modifier = Modifier.padding(12.dp)
                )

                Spacer(Modifier.height(12.dp))
            }
        }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            if (themeName == "Новогодняя") {
                Snowfall(
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                )
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp)
            ) {
                // Верхняя панель
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        colors.accent,
                                        colors.accent.copy(alpha = 0.45f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            null,
                            tint = Color.White,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    Spacer(Modifier.width(11.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            "ASTAP BETA",
                            color = colors.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            if (showSettings) "Настройки"
                            else currentChat.title,
                            color = colors.secondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = { newChat() },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.panel)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            "Новый чат",
                            tint = colors.accent
                        )
                    }

                    Spacer(Modifier.width(5.dp))

                    IconButton(
                        onClick = {
                            scope.launch { drawerState.open() }
                        },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.panel)
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            "Меню",
                            tint = colors.accent
                        )
                    }
                }

                if (showSettings) {
                    SettingsScreen(
                        colors = colors,
                        apiKey = apiKey,
                        themeName = themeName,
                        onKeyChange = { apiKey = it },
                        onSaveKey = {
                            prefs.edit()
                                .putString("api_key", apiKey.trim())
                                .apply()
                        },
                        onThemeChange = {
                            themeName = it
                            prefs.edit()
                                .putString("theme", it)
                                .apply()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(17.dp),
                            contentPadding = PaddingValues(
                                top = 12.dp,
                                bottom = 20.dp
                            )
                        ) {
                            itemsIndexed(currentMessages) { _, message ->
                                MessageBubble(
                                    message = message,
                                    colors = colors,
                                    onPhotoClick = {
                                        previewPath = it
                                    }
                                )
                            }

                            if (loading) {
                                item {
                                    TypingIndicator(colors)
                                }
                            }
                        }

                        if (currentMessages.size > 3) {
                            FloatingActionButton(
                                onClick = {
                                    scope.launch {
                                        val last = currentMessages.size - 1 +
                                            if (loading) 1 else 0
                                        if (last >= 0) {
                                            listState.animateScrollToItem(last)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(43.dp),
                                containerColor = colors.panel,
                                contentColor = colors.accent,
                                shape = CircleShape
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    "Вниз"
                                )
                            }
                        }
                    }

                    // Предпросмотр фотографии
                    selectedImage?.let { path ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.panel)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val bitmap = remember(path) {
                                BitmapFactory.decodeFile(path)
                            }

                            if (bitmap != null) {
                                Image(
                                    bitmap.asImageBitmap(),
                                    null,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            Text(
                                "Фото прикреплено",
                                color = colors.text,
                                modifier = Modifier.weight(1f),
                                fontSize = 13.sp
                            )

                            IconButton(onClick = {
                                selectedImage = null
                            }) {
                                Icon(
                                    Icons.Default.Close,
                                    null,
                                    tint = colors.secondary
                                )
                            }
                        }
                    }

                    // Современное поле ввода
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(25.dp))
                            .background(colors.panel)
                            .border(
                                1.dp,
                                colors.accent.copy(alpha = 0.28f),
                                RoundedCornerShape(25.dp)
                            )
                            .padding(5.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = { camera.launch(null) },
                            modifier = Modifier.size(43.dp)
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                "Камера",
                                tint = colors.accent
                            )
                        }

                        IconButton(
                            onClick = { gallery.launch("image/*") },
                            modifier = Modifier.size(43.dp)
                        ) {
                            Icon(
                                Icons.Default.AddPhotoAlternate,
                                "Галерея",
                                tint = colors.accent
                            )
                        }

                        BasicTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 43.dp, max = 125.dp)
                                .padding(
                                    horizontal = 8.dp,
                                    vertical = 12.dp
                                ),
                            textStyle = TextStyle(
                                color = colors.text,
                                fontSize = 15.sp,
                                lineHeight = 21.sp
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            maxLines = 5,
                            decorationBox = { inner ->
                                Box {
                                    if (prompt.isEmpty()) {
                                        Text(
                                            "Спроси что-нибудь...",
                                            color = colors.secondary,
                                            fontSize = 14.sp
                                        )
                                    }
                                    inner()
                                }
                            }
                        )

                        IconButton(
                            onClick = { sendMessage() },
                            enabled = !loading,
                            modifier = Modifier
                                .padding(2.dp)
                                .size(43.dp)
                                .clip(CircleShape)
                                .background(
                                    if (loading) colors.secondary
                                    else colors.accent
                                )
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                "Отправить",
                                tint = Color.White
                            )
                        }
                    }

                    Text(
                        "ASTAP может ошибаться. Проверяй важную информацию.",
                        color = colors.secondary,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 7.dp, bottom = 5.dp)
                    )
                }
            }
        }
    }

    if (errorMessage.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { errorMessage = "" },
            containerColor = colors.panel,
            title = {
                Text("ASTAP", color = colors.text)
            },
            text = {
                Text(errorMessage, color = colors.text)
            },
            confirmButton = {
                TextButton(onClick = {
                    errorMessage = ""
                }) {
                    Text("Понятно", color = colors.accent)
                }
            }
        )
    }

    previewPath?.let { path ->
        Dialog(onDismissRequest = { previewPath = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .clickable { previewPath = null },
                contentAlignment = Alignment.Center
            ) {
                val bitmap = remember(path) {
                    BitmapFactory.decodeFile(path)
                }

                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        "Просмотр фотографии",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    colors: ThemeColors,
    apiKey: String,
    themeName: String,
    onKeyChange: (String) -> Unit,
    onSaveKey: () -> Unit,
    onThemeChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        Text(
            "Оформление",
            color = colors.text,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(7.dp))

        Text(
            "Выбери стиль ASTAP",
            color = colors.secondary,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(15.dp))

        listOf(
            "Чёрная",
            "Новогодняя",
            "Белая",
            "Чёрно-белая"
        ).forEach { name ->
            val preview = getTheme(name)

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 9.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(preview.panel)
                    .border(
                        if (themeName == name) 2.dp else 1.dp,
                        if (themeName == name) colors.accent
                        else colors.secondary.copy(alpha = 0.2f),
                        RoundedCornerShape(17.dp)
                    )
                    .clickable { onThemeChange(name) }
                    .padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(33.dp)
                        .clip(CircleShape)
                        .background(preview.background)
                )

                Spacer(Modifier.width(12.dp))

                Text(
                    name,
                    color = preview.text,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Medium
                )

                if (themeName == name) {
                    Icon(
                        Icons.Default.CheckCircle,
                        null,
                        tint = colors.accent
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "Подключение Groq",
            color = colors.text,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = onKeyChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Groq API Key") },
            placeholder = { Text("Вставь API-ключ") },
            singleLine = true,
            visualTransformation =
                androidx.compose.ui.text.input.PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.text,
                unfocusedTextColor = colors.text,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.secondary,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.secondary
            )
        )

        Spacer(Modifier.height(12.dp))

        Button(
            onClick = onSaveKey,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent
            )
        ) {
            Icon(Icons.Default.Save, null)
            Spacer(Modifier.width(8.dp))
            Text("Сохранить API-ключ")
        }

        Spacer(Modifier.height(12.dp))

        Text(
            "API-ключ хранится на этом устройстве. Не публикуй его в открытом доступе.",
            color = colors.secondary,
            fontSize = 12.sp
        )
    }
}

@Composable
fun TypingIndicator(colors: ThemeColors) {
    val transition = rememberInfiniteTransition(label = "typing")

    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typingAlpha"
    )

    Row(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.bubble)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.AutoAwesome,
            null,
            tint = colors.accent.copy(alpha = alpha),
            modifier = Modifier.size(18.dp)
        )

        Spacer(Modifier.width(10.dp))

        Text(
            "ASTAP думает...",
            color = colors.secondary,
            fontSize = 13.sp
        )
    }
}

@Composable
fun MessageBubble(
    message: Message,
    colors: ThemeColors,
    onPhotoClick: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.user)
            Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!message.user) {
            Box(
                Modifier
                    .padding(end = 7.dp, bottom = 3.dp)
                    .size(29.dp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    null,
                    tint = colors.accent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Column(
            Modifier
                .widthIn(max = 315.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 21.dp,
                        topEnd = 21.dp,
                        bottomStart = if (message.user) 21.dp else 6.dp,
                        bottomEnd = if (message.user) 6.dp else 21.dp
                    )
                )
                .background(
                    if (message.user) colors.accent else colors.bubble
                )
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            message.imagePath?.let { path ->
                val bitmap = remember(path) {
                    BitmapFactory.decodeFile(path)
                }

                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        "Фото",
                        modifier = Modifier
                            .widthIn(max = 250.dp)
                            .heightIn(max = 230.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { onPhotoClick(path) },
                        contentScale = ContentScale.Crop
                    )
                }
            }

            if (message.text.isNotBlank()) {
                MessageText(
                    text = message.text,
                    color = if (message.user) Color.White else colors.text,
                    accent = colors.accent
                )
            }
        }
    }
}

@Composable
fun MessageText(
    text: String,
    color: Color,
    accent: Color
) {
    val regex = Regex(
        """\[\[DRAWING\]\]([\s\S]*?)\[\[/DRAWING\]\]"""
    )

    val matches = regex.findAll(text).toList()

    if (matches.isEmpty()) {
        Text(
            cleanMathText(text),
            color = color,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var cursor = 0

        matches.forEach { match ->
            val before = text.substring(cursor, match.range.first)

            if (before.isNotBlank()) {
                Text(
                    cleanMathText(before),
                    color = color,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }

            GeometryDrawing(
                json = match.groupValues[1].trim(),
                accent = accent
            )

            cursor = match.range.last + 1
        }

        val after = text.substring(cursor)

        if (after.isNotBlank()) {
            Text(
                cleanMathText(after),
                color = color,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
fun GeometryDrawing(
    json: String,
    accent: Color
) {
    val shapes = remember(json) {
        try {
            JSONObject(json).optJSONArray("shapes") ?: JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.08f))
            .border(
                1.dp,
                accent.copy(alpha = 0.25f),
                RoundedCornerShape(16.dp)
            )
            .padding(10.dp)
    ) {
        Text(
            "Геометрический чертёж",
            color = accent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            val unit = min(size.width, size.height) / 100f
            val offsetX = (size.width - 100f * unit) / 2f
            val offsetY = (size.height - 100f * unit) / 2f

            fun position(x: Float, y: Float) = Offset(
                offsetX + x.coerceIn(0f, 100f) * unit,
                offsetY + y.coerceIn(0f, 100f) * unit
            )

            val stroke = Stroke(width = 1.6f)
            val paint = accent

            for (i in 0 until shapes.length()) {
                val shape = shapes.optJSONObject(i) ?: continue
                val type = shape.optString("type").lowercase()

                when (type) {
                    "line", "polyline", "polygon" -> {
                        val points = shape.optJSONArray("points")
                            ?: continue

                        if (points.length() < 2) continue

                        val coordinates = mutableListOf<Offset>()

                        for (j in 0 until points.length()) {
                            val p = points.optJSONArray(j) ?: continue
                            if (p.length() >= 2) {
                                coordinates.add(
                                    position(
                                        p.optDouble(0, 50.0).toFloat(),
                                        p.optDouble(1, 50.0).toFloat()
                                    )
                                )
                            }
                        }

                        if (coordinates.size >= 2) {
                            val path = Path()
                            path.moveTo(
                                coordinates[0].x,
                                coordinates[0].y
                            )

                            coordinates.drop(1).forEach {
                                path.lineTo(it.x, it.y)
                            }

                            if (type == "polygon") path.close()

                            drawPath(
                                path,
                                paint,
                                style = stroke
                            )
                        }
                    }

                    "circle" -> {
                        val center = shape.optJSONArray("center")
                        if (center != null && center.length() >= 2) {
                            val radius = shape.optDouble(
                                "radius",
                                20.0
                            ).toFloat().coerceIn(1f, 48f) * unit

                            drawCircle(
                                paint,
                                radius,
                                position(
                                    center.optDouble(0, 50.0).toFloat(),
                                    center.optDouble(1, 50.0).toFloat()
                                ),
                                style = stroke
                            )
                        }
                    }

                    "point" -> {
                        val at = shape.optJSONArray("at")
                        if (at != null && at.length() >= 2) {
                            drawCircle(
                                paint,
                                3.dp.toPx(),
                                position(
                                    at.optDouble(0, 50.0).toFloat(),
                                    at.optDouble(1, 50.0).toFloat()
                                )
                            )
                        }
                    }

                    "text" -> {
                        val at = shape.optJSONArray("at")
                        if (at != null && at.length() >= 2) {
                            drawContext.canvas.nativeCanvas.drawText(
                                shape.optString("value"),
                                position(
                                    at.optDouble(0, 50.0).toFloat(),
                                    at.optDouble(1, 50.0).toFloat()
                                ).x,
                                position(
                                    at.optDouble(0, 50.0).toFloat(),
                                    at.optDouble(1, 50.0).toFloat()
                                ).y,
                                android.graphics.Paint(
                                    android.graphics.Paint.ANTI_ALIAS_FLAG
                                ).apply {
                                    color = accent.toArgb()
                                    textSize = 15.dp.toPx()
                                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                                }
                            )
                        }
                    }

                    "axes" -> {
                        drawLine(
                            paint,
                            position(10f, 88f),
                            position(92f, 88f),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        drawLine(
                            paint,
                            position(12f, 92f),
                            position(12f, 8f),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }

                    "angle" -> {
                        val center = shape.optJSONArray("center")
                        if (center != null && center.length() >= 2) {
                            val cx = center.optDouble(0, 50.0).toFloat()
                            val cy = center.optDouble(1, 50.0).toFloat()
                            val radius = shape.optDouble(
                                "radius",
                                10.0
                            ).toFloat().coerceIn(2f, 30f)

                            val start = shape.optDouble(
                                "startAngle",
                                0.0
                            ).toFloat()

                            val sweep = shape.optDouble(
                                "sweepAngle",
                                45.0
                            ).toFloat().coerceIn(-360f, 360f)

                            val topLeft = position(
                                cx - radius,
                                cy - radius
                            )

                            val diameter = radius * 2f * unit

                            drawArc(
                                color = paint,
                                startAngle = start,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = androidx.compose.ui.geometry.Size(
                                    diameter,
                                    diameter
                                ),
                                style = stroke
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Snowfall(modifier: Modifier = Modifier) {
    val flakes = remember {
        List(75) {
            SnowFlake(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 2.5f + 1f,
                speed = Random.nextFloat() * 0.55f + 0.25f,
                drift = Random.nextFloat() * 25f + 8f
            )
        }
    }

    var time by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos {
                time += 0.016f
            }
        }
    }

    Canvas(modifier) {
        flakes.forEachIndexed { index, flake ->
            val y = (
                flake.y + time * flake.speed * 0.12f
            ) % 1f

            val x = (
                flake.x * size.width +
                    sin(time * 0.8f + index) * flake.drift
            ).coerceIn(0f, size.width)

            drawCircle(
                color = Color.White.copy(
                    alpha = 0.35f + (flake.radius / 5f)
                ),
                radius = flake.radius,
                center = Offset(x, y * size.height)
            )
        }
    }
}

data class SnowFlake(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val drift: Float
)

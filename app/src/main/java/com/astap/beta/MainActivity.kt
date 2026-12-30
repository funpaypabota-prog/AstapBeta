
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AstapApp() }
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

fun getTheme(name: String) = when (name) {
    "Новогодняя" -> ThemeColors(
        Color(0xFF080B17), Color(0xFF171D30),
        Color.White, Color(0xFFB5C1D8),
        Color(0xFF91C8FF), Color(0xFF1B2940)
    )
    "Белая" -> ThemeColors(
        Color(0xFFF4F2FA), Color.White,
        Color(0xFF171323), Color(0xFF777184),
        Color(0xFF7545C8), Color(0xFFEAE5F4)
    )
    "Чёрно-белая" -> ThemeColors(
        Color(0xFF777777), Color(0xFF333333),
        Color.White, Color(0xFFDDDDDD),
        Color.White, Color(0xFF555555)
    )
    else -> ThemeColors(
        Color(0xFF100D19), Color(0xFF1D1928),
        Color.White, Color(0xFFAAA2B8),
        Color(0xFFAD7BFF), Color(0xFF252130)
    )
}

fun createChat() = ChatData(
    UUID.randomUUID().toString(),
    "Новый чат",
    listOf(Message("Привет! Я ASTAP BETA 💜 Чем помогу?", false))
)

fun loadChats(context: Context): List<ChatData> {
    return try {
        val prefs = context.getSharedPreferences("astap", Context.MODE_PRIVATE)
        val array = JSONArray(prefs.getString("saved_chats", "[]") ?: "[]")
        val result = mutableListOf<ChatData>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val messageArray = obj.getJSONArray("messages")
            val messages = mutableListOf<Message>()

            for (j in 0 until messageArray.length()) {
                val m = messageArray.getJSONObject(j)
                messages.add(
                    Message(
                        m.optString("text"),
                        m.optBoolean("user"),
                        m.optString("imagePath").takeIf { it.isNotBlank() }
                    )
                )
            }

            result.add(
                ChatData(
                    obj.getString("id"),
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

fun saveChats(context: Context, chats: List<ChatData>, currentId: String) {
    val array = JSONArray()

    chats.forEach { chat ->
        val messageArray = JSONArray()
        chat.messages.forEach { msg ->
            messageArray.put(
                JSONObject()
                    .put("text", msg.text)
                    .put("user", msg.user)
                    .put("imagePath", msg.imagePath ?: "")
            )
        }

        array.put(
            JSONObject()
                .put("id", chat.id)
                .put("title", chat.title)
                .put("messages", messageArray)
        )
    }

    context.getSharedPreferences("astap", Context.MODE_PRIVATE)
        .edit()
        .putString("saved_chats", array.toString())
        .putString("current_chat_id", currentId)
        .apply()
}

fun copyImage(context: Context, uri: Uri): String? {
    return try {
        val folder = File(context.filesDir, "astap_photos")
        folder.mkdirs()
        val target = File(folder, "${UUID.randomUUID()}.jpg")

        val input = if (uri.scheme == "file") {
            File(uri.path!!).inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        } ?: return null

        input.use { source ->
            target.outputStream().use { output -> source.copyTo(output) }
        }
        target.absolutePath
    } catch (e: Exception) {
        null
    }
}

@Composable
fun AstapApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }
    var themeName by remember {
        mutableStateOf(prefs.getString("theme", "Чёрная") ?: "Чёрная")
    }

    val colors = getTheme(themeName)

    val initialChats = remember {
        loadChats(context).ifEmpty { listOf(createChat()) }
    }

    val chats = remember {
        mutableStateListOf<ChatData>().apply { addAll(initialChats) }
    }

    var currentId by remember {
        mutableStateOf(
            prefs.getString("current_chat_id", null)
                ?.takeIf { id -> initialChats.any { it.id == id } }
                ?: initialChats.first().id
        )
    }

    var prompt by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var previewPath by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()

    fun persist() {
        saveChats(context, chats.toList(), currentId)
    }

    fun updateChatMessages(
        chatId: String,
        newMessages: List<Message>,
        newTitle: String? = null
    ) {
        val index = chats.indexOfFirst { it.id == chatId }
        if (index >= 0) {
            chats[index] = chats[index].copy(
                messages = newMessages,
                title = newTitle ?: chats[index].title
            )
            persist()
        }
    }

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> selectedImage = uri }

    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val folder = File(context.cacheDir, "camera")
            folder.mkdirs()
            val file = File(folder, "${UUID.randomUUID()}.jpg")
            file.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            selectedImage = Uri.fromFile(file)
        }
    }

    val currentMessages = chats.firstOrNull {
        it.id == currentId
    }?.messages ?: emptyList()

    val showDownButton by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 250
        }
    }

    LaunchedEffect(currentId, currentMessages.size, loading) {
        if (currentMessages.isNotEmpty()) {
            listState.animateScrollToItem(
                currentMessages.size - 1 + if (loading) 1 else 0
            )
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.panel,
                modifier = Modifier.width(310.dp)
            ) {
                Spacer(Modifier.height(18.dp))

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "ASTAP BETA",
                        color = colors.text,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = {
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(Icons.Default.Close, null, tint = colors.text)
                    }
                }

                Spacer(Modifier.height(12.dp))

                NavigationDrawerItem(
                    label = { Text("Новый чат") },
                    selected = false,
                    onClick = {
                        val chat = createChat()
                        chats.add(0, chat)
                        currentId = chat.id
                        showSettings = false
                        prompt = ""
                        selectedImage = null
                        persist()
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Default.Add, null) },
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = colors.accent.copy(alpha = 0.15f),
                        unselectedTextColor = colors.text,
                        unselectedIconColor = colors.accent
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(Modifier.height(18.dp))

                Text(
                    "ТВОИ ЧАТЫ",
                    color = colors.secondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )

                LazyColumn(Modifier.weight(1f)) {
                    items(chats, key = { it.id }) { chat ->
                        NavigationDrawerItem(
                            label = {
                                Text(chat.title, maxLines = 1, color = colors.text)
                            },
                            selected = chat.id == currentId && !showSettings,
                            onClick = {
                                currentId = chat.id
                                showSettings = false
                                prompt = ""
                                selectedImage = null
                                persist()
                                scope.launch { drawerState.close() }
                            },
                            icon = {
                                Icon(Icons.Default.ChatBubbleOutline, null)
                            },
                            badge = {
                                IconButton(onClick = {
                                    if (chats.size > 1) {
                                        chats.removeAll { it.id == chat.id }
                                        if (currentId == chat.id) {
                                            currentId = chats.first().id
                                        }
                                    } else {
                                        val replacement = createChat()
                                        chats.clear()
                                        chats.add(replacement)
                                        currentId = replacement.id
                                    }
                                    persist()
                                }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        "Удалить чат",
                                        tint = colors.secondary
                                    )
                                }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = colors.accent.copy(alpha = 0.18f),
                                unselectedContainerColor = Color.Transparent,
                                selectedTextColor = colors.text,
                                unselectedTextColor = colors.text,
                                selectedIconColor = colors.accent,
                                unselectedIconColor = colors.secondary
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }

                Divider(color = colors.secondary.copy(alpha = 0.3f))

                NavigationDrawerItem(
                    label = { Text("Настройки", color = colors.text) },
                    selected = showSettings,
                    onClick = {
                        showSettings = true
                        scope.launch { drawerState.close() }
                    },
                    icon = {
                        Icon(Icons.Default.Settings, null, tint = colors.accent)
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
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(43.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                null,
                                tint = colors.accent,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        Spacer(Modifier.width(10.dp))

                        Column {
                            Text(
                                "ASTAP BETA",
                                color = colors.text,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                if (showSettings) "Настройки"
                                else chats.firstOrNull { it.id == currentId }?.title ?: "Чат",
                                color = colors.secondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(colors.panel)
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            "Меню",
                            tint = colors.accent,
                            modifier = Modifier.size(27.dp)
                        )
                    }
                }

                if (showSettings) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            "Оформление",
                            color = colors.accent,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(12.dp))

                        listOf(
                            "Новогодняя",
                            "Чёрная",
                            "Белая",
                            "Чёрно-белая"
                        ).forEach { name ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 9.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(getTheme(name).panel)
                                    .border(
                                        if (themeName == name) 2.dp else 1.dp,
                                        if (themeName == name) colors.accent
                                        else Color.Gray.copy(alpha = 0.3f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .clickable {
                                        themeName = name
                                        prefs.edit().putString("theme", name).apply()
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    name,
                                    color = getTheme(name).text,
                                    modifier = Modifier.weight(1f)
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

                        Spacer(Modifier.height(22.dp))

                        Text(
                            "Подключение Groq",
                            color = colors.accent,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Groq API Key") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.secondary,
                                focusedLabelColor = colors.accent,
                                unfocusedLabelColor = colors.secondary
                            )
                        )

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = {
                                prefs.edit()
                                    .putString("api_key", apiKey.trim())
                                    .apply()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent
                            ),
                            shape = RoundedCornerShape(15.dp)
                        ) {
                            Text("Сохранить ключ", color = Color.White)
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Ключ хранится на этом устройстве. Не публикуй APK с личным ключом.",
                            color = colors.secondary,
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(15.dp),
                            contentPadding = PaddingValues(
                                top = 12.dp,
                                bottom = 18.dp
                            )
                        ) {
                            itemsIndexed(currentMessages) { index, message ->
                                MessageBubble(
                                    message = message,
                                    colors = colors,
                                    onPhotoClick = { previewPath = it }
                                )
                            }

                            if (loading) {
                                item {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(colors.bubble)
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(17.dp),
                                            color = colors.accent,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "ASTAP думает...",
                                            color = colors.secondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showDownButton && !showSettings,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 8.dp, bottom = 12.dp),
                            enter = fadeIn() + scaleIn(),
                            exit = fadeOut() + scaleOut()
                        ) {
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
                                modifier = Modifier.size(48.dp),
                                containerColor = colors.accent,
                                contentColor = Color.White,
                                shape = CircleShape
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    "Вниз",
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    selectedImage?.let {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 7.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.panel)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Image,
                                null,
                                tint = colors.accent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Фото прикреплено",
                                color = colors.text,
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { selectedImage = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    "Убрать фото",
                                    tint = colors.secondary
                                )
                            }
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(25.dp))
                            .background(colors.panel)
                            .border(
                                1.dp,
                                colors.accent.copy(alpha = 0.22f),
                                RoundedCornerShape(25.dp)
                            )
                            .padding(horizontal = 5.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { camera.launch(null) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                "Камера",
                                tint = colors.accent
                            )
                        }

                        IconButton(
                            onClick = { gallery.launch("image/*") },
                            modifier = Modifier.size(42.dp)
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
                                .padding(horizontal = 9.dp, vertical = 12.dp),
                            textStyle = TextStyle(
                                color = colors.text,
                                fontSize = 15.sp
                            ),
                            maxLines = 5,
                            decorationBox = { inner ->
                                Box {
                                    if (prompt.isEmpty()) {
                                        Text(
                                            "Напиши ASTAP...",
                                            color = colors.secondary,
                                            fontSize = 14.sp
                                        )
                                    }
                                    inner()
                                }
                            }
                        )

                        IconButton(
                            enabled = !loading,
                            onClick = {
                                val question = prompt.trim()
                                val photoUri = selectedImage
                                val sendingChatId = currentId

                                if (question.isNotEmpty() || photoUri != null) {
                                    prompt = ""
                                    selectedImage = null

                                    val imagePath = photoUri?.let {
                                        copyImage(context, it)
                                    }

                                    val actualQuestion = question.ifBlank {
                                        "Что изображено на этой фотографии? Объясни подробно."
                                    }

                                    val oldMessages = chats.firstOrNull {
                                        it.id == sendingChatId
                                    }?.messages ?: emptyList()

                                    val newMessages = oldMessages + Message(
                                        actualQuestion,
                                        true,
                                        imagePath
                                    )

                                    val oldTitle = chats.firstOrNull {
                                        it.id == sendingChatId
                                    }?.title ?: "Новый чат"

                                    val newTitle = if (
                                        oldTitle == "Новый чат" &&
                                        question.isNotBlank()
                                    ) question.take(28) else oldTitle

                                    updateChatMessages(
                                        sendingChatId,
                                        newMessages,
                                        newTitle
                                    )

                                    if (apiKey.isBlank()) {
                                        updateChatMessages(
                                            sendingChatId,
                                            newMessages + Message(
                                                "Добавь Groq API Key в настройках.",
                                                false
                                            ),
                                            newTitle
                                        )
                                    } else {
                                        loading = true
                                        val requestKey = apiKey.trim()

                                        scope.launch {
                                            val answer = withContext(Dispatchers.IO) {
                                                try {
                                                    val client = OkHttpClient()

                                                    val content: Any =
                                                        if (imagePath != null) {
                                                            val bytes = File(imagePath).readBytes()
                                                            val encoded = Base64.encodeToString(
                                                                bytes,
                                                                Base64.NO_WRAP
                                                            )

                                                            JSONArray()
                                                                .put(
                                                                    JSONObject()
                                                                        .put("type", "text")
                                                                        .put("text", actualQuestion)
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
                                                            actualQuestion
                                                        }

                                                    val history = JSONArray()
                                                    history.put(
                                                        JSONObject()
                                                            .put("role", "system")
                                                            .put(
                                                                "content",
                                                                """
                                                                Ты ASTAP BETA — дружелюбный и умный помощник.
                                                                Отвечай красиво, понятно и по существу.
                                                                Если пользователь прислал контрольную или задачу по геометрии:
                                                                1. Внимательно распознай условие и рисунок.
                                                                2. Объясни решение пошагово.
                                                                3. Используй обозначения углов: ∠ABC, ∠A, 90°.
                                                                4. Если нужен треугольник, обязательно добавь отдельную строку в формате:
                                                                [[TRIANGLE:A,B,C]]
                                                                Вместо A,B,C подставь обозначения вершин.
                                                                5. После рисунка объясни, что на нём изображено.
                                                                Не выдумывай данные, которых нет в задании.
                                                                Если фото нечёткое, попроси прислать его ещё раз.
                                                                """.trimIndent()
                                                            )
                                                    )
                                                    history.put(
                                                        JSONObject()
                                                            .put("role", "user")
                                                            .put("content", content)
                                                    )

                                                    val model = if (imagePath != null)
                                                        "qwen/qwen3.8-27b"
                                                    else
                                                        "openai/gpt-oss-120b"

                                                    val json = JSONObject()
                                                        .put("model", model)
                                                        .put("messages", history)

                                                    val request = Request.Builder()
                                                        .url("https://api.groq.com/openai/v1/chat/completions")
                                                        .addHeader(
                                                            "Authorization",
                                                            "Bearer $requestKey"
                                                        )
                                                        .post(
                                                            json.toString().toRequestBody(
                                                                "application/json".toMediaType()
                                                            )
                                                        )
                                                        .build()

                                                    client.newCall(request).execute().use { response ->
                                                        val body = response.body?.string() ?: ""
                                                        if (!response.isSuccessful) {
                                                            "Ошибка Groq ${response.code}: $body"
                                                        } else {
                                                            JSONObject(body)
                                                                .getJSONArray("choices")
                                                                .getJSONObject(0)
                                                                .getJSONObject("message")
                                                                .getString("content")
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    "Ошибка: ${e.message}"
                                                }
                                            }

                                            val latest = chats.firstOrNull {
                                                it.id == sendingChatId
                                            }?.messages ?: emptyList()

                                            updateChatMessages(
                                                sendingChatId,
                                                latest + Message(answer, false)
                                            )
                                            loading = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(43.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                "Отправить",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        "ASTAP может ошибаться. Проверяй важную информацию.",
                        color = colors.secondary,
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }

            if (themeName == "Новогодняя") {
                Snowfall(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 65.dp)
                )
            }
        }
    }

    previewPath?.let { path ->
        Dialog(onDismissRequest = { previewPath = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black)
                    .clickable { previewPath = null },
                contentAlignment = Alignment.Center
            ) {
                val bitmap = remember(path) {
                    BitmapFactory.decodeFile(path)
                }
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Фото",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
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
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 21.dp,
                        topEnd = 21.dp,
                        bottomStart = if (message.user) 21.dp else 6.dp,
                        bottomEnd = if (message.user) 6.dp else 21.dp
                    )
                )
                .background(if (message.user) colors.accent else colors.bubble)
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            message.imagePath?.let { path ->
                ChatPhoto(path) { onPhotoClick(path) }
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
    val lines = text.lines()

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { line ->
            val triangle = Regex(
                """\[\[TRIANGLE:([^,\]]+),([^,\]]+),([^\]]+)]]"""
            ).find(line.trim())

            if (triangle != null) {
                val a = triangle.groupValues[1].trim()
                val b = triangle.groupValues[2].trim()
                val c = triangle.groupValues[3].trim()

                TriangleDiagram(a, b, c, accent)
            } else if (line.isNotBlank()) {
                Text(
                    line,
                    color = color,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }
        }
    }
}

@Composable
fun TriangleDiagram(
    a: String,
    b: String,
    c: String,
    accent: Color
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(accent.copy(alpha = 0.09f))
            .padding(10.dp)
    ) {
        Text(
            "Геометрическая схема",
            color = accent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(155.dp)
        ) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()

            Canvas(Modifier.fillMaxSize()) {
                val p1 = Offset(size.width * 0.15f, size.height * 0.85f)
                val p2 = Offset(size.width * 0.50f, size.height * 0.12f)
                val p3 = Offset(size.width * 0.86f, size.height * 0.85f)

                drawLine(accent, p1, p2, 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accent, p2, p3, 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accent, p3, p1, 4.dp.toPx(), cap = StrokeCap.Round)

                listOf(p1, p2, p3).forEach {
                    drawCircle(Color.White, 5.dp.toPx(), it)
                    drawCircle(accent, 4.dp.toPx(), it)
                }
            }

            Text(
                a,
                color = accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = maxWidth * 0.08f, bottom = 3.dp)
            )
            Text(
                b,
                color = accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            Text(
                c,
                color = accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = maxWidth * 0.08f, bottom = 3.dp)
            )
        }
    }
}

@Composable
fun Snowfall(modifier: Modifier = Modifier) {
    val flakes = remember {
        List(65) {
            Triple(
                Random.nextFloat(),
                Random.nextFloat(),
                Random.nextFloat() * 3f + 1.5f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "snow")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 8500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "snowfall"
    )

    Canvas(modifier) {
        flakes.forEachIndexed { index, flake ->
            val x = flake.first * size.width +
                kotlin.math.sin((progress * 6.28f + index).toDouble()).toFloat() * 12f
            val y = ((flake.second + progress) % 1f) * size.height
            val radius = flake.third

            drawCircle(
                color = Color.White.copy(alpha = 0.65f),
                radius = radius,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
fun ChatPhoto(
    path: String,
    onClick: () -> Unit
) {
    val bitmap = remember(path) {
        BitmapFactory.decodeFile(path)
    }

    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Фото в сообщении",
            modifier = Modifier
                .widthIn(max = 245.dp)
                .heightIn(max = 230.dp)
                .clip(RoundedCornerShape(15.dp))
                .clickable { onClick() },
            contentScale = ContentScale.Crop
        )
    }
}

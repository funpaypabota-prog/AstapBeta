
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
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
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
        Color(0xFF080808), Color(0xFF202020),
        Color.White, Color(0xFFBDBDBD),
        Color.White, Color(0xFF303030)
    )
    "Белая" -> ThemeColors(
        Color(0xFFF4F4F7), Color.White,
        Color(0xFF171717), Color(0xFF777777),
        Color(0xFF7250D5), Color(0xFFE7E2F2)
    )
    "Чёрно-белая" -> ThemeColors(
        Color(0xFF777777), Color(0xFF333333),
        Color.White, Color(0xFFDDDDDD),
        Color.White, Color(0xFF555555)
    )
    else -> ThemeColors(
        Color.Black, Color(0xFF171717),
        Color.White, Color(0xFFAAAAAA),
        Color(0xFF9B5CFF), Color(0xFF252525)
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

fun saveChats(
    context: Context,
    chats: List<ChatData>,
    currentId: String
) {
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
            target.outputStream().use { output ->
                source.copyTo(output)
            }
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
        mutableStateListOf<ChatData>().apply {
            addAll(initialChats)
        }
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

    fun persist() {
        saveChats(context, chats.toList(), currentId)
    }

    fun updateMessages(
        newMessages: List<Message>,
        newTitle: String? = null
    ) {
        val index = chats.indexOfFirst { it.id == currentId }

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
    ) { uri ->
        selectedImage = uri
    }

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
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    IconButton(
                        onClick = {
                            scope.launch { drawerState.close() }
                        }
                    ) {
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
                    icon = {
                        Icon(Icons.Default.Add, null)
                    },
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
                                Text(
                                    chat.title,
                                    maxLines = 1,
                                    color = colors.text
                                )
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
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .padding(horizontal = 14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "ASTAP BETA",
                        color = colors.text,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text(
                        if (showSettings) "Настройки"
                        else chats.firstOrNull { it.id == currentId }?.title ?: "Чат",
                        color = colors.secondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch { drawerState.open() }
                    },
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
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "Оформление",
                        color = colors.accent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    listOf(
                        "Новогодняя",
                        "Чёрная",
                        "Белая",
                        "Чёрно-белая"
                    ).forEach { name ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(getTheme(name).panel)
                                .border(
                                    if (themeName == name) 2.dp else 1.dp,
                                    if (themeName == name) colors.accent
                                    else Color.Gray.copy(alpha = 0.3f),
                                    RoundedCornerShape(15.dp)
                                )
                                .clickable {
                                    themeName = name
                                    prefs.edit().putString("theme", name).apply()
                                }
                                .padding(15.dp),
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

                    Spacer(Modifier.height(20.dp))

                    Text(
                        "Подключение Groq",
                        color = colors.accent,
                        fontSize = 17.sp,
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

                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = {
                            prefs.edit()
                                .putString("api_key", apiKey.trim())
                                .apply()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent
                        )
                    ) {
                        Text(
                            "Сохранить ключ",
                            color = if (themeName == "Белая") Color.White else Color.Black
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        "Ключ хранится на этом устройстве. Не публикуй APK с личным ключом.",
                        color = colors.secondary,
                        fontSize = 11.sp
                    )
                }
            } else {
                val currentMessages = chats.firstOrNull {
                    it.id == currentId
                }?.messages ?: emptyList()

                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(currentMessages) { message ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.user)
                                Arrangement.End else Arrangement.Start
                        ) {
                            Column(
                                Modifier
                                    .widthIn(max = 300.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (message.user) colors.accent
                                        else colors.bubble
                                    )
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                message.imagePath?.let { path ->
                                    ChatPhoto(path) {
                                        previewPath = path
                                    }
                                }

                                Text(
                                    message.text,
                                    color = if (message.user && themeName == "Белая")
                                        Color.White
                                    else if (message.user && themeName == "Новогодняя")
                                        Color.Black
                                    else colors.text,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }

                    if (loading) {
                        item {
                            Text("ASTAP думает...", color = colors.accent)
                        }
                    }
                }

                selectedImage?.let {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📷 Фото добавлено", color = colors.accent)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { selectedImage = null }) {
                            Text("Убрать")
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.panel)
                        .padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { camera.launch(null) }) {
                        Icon(Icons.Default.CameraAlt, null, tint = colors.accent)
                    }

                    IconButton(onClick = { gallery.launch("image/*") }) {
                        Icon(Icons.Default.Image, null, tint = colors.accent)
                    }

                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.weight(1f).padding(9.dp),
                        textStyle = TextStyle(
                            color = colors.text,
                            fontSize = 14.sp
                        ),
                        decorationBox = { inner ->
                            if (prompt.isEmpty()) {
                                Text(
                                    "Напиши сообщение...",
                                    color = colors.secondary
                                )
                            }
                            inner()
                        }
                    )

                    IconButton(
                        enabled = !loading,
                        onClick = {
                            val question = prompt.trim()
                            val photoUri = selectedImage

                            if (question.isNotEmpty() || photoUri != null) {
                                prompt = ""
                                selectedImage = null

                                val imagePath = photoUri?.let {
                                    copyImage(context, it)
                                }

                                val actualQuestion =
                                    question.ifBlank { "Что изображено на этой фотографии?" }

                                val oldMessages = chats.firstOrNull {
                                    it.id == currentId
                                }?.messages ?: emptyList()

                                val newMessages = oldMessages + Message(
                                    actualQuestion,
                                    true,
                                    imagePath
                                )

                                val oldTitle = chats.firstOrNull {
                                    it.id == currentId
                                }?.title ?: "Новый чат"

                                val newTitle = if (
                                    oldTitle == "Новый чат" &&
                                    question.isNotBlank()
                                ) {
                                    question.take(28)
                                } else oldTitle

                                updateMessages(newMessages, newTitle)

                                if (apiKey.isBlank()) {
                                    updateMessages(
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
                                                            "Ты ASTAP BETA. Отвечай понятно, дружелюбно и подробно. Если прислали фото задания, реши его и объясни решение."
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
                                                    .addHeader("Authorization", "Bearer $requestKey")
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
                                            it.id == currentId
                                        }?.messages ?: emptyList()

                                        updateMessages(latest + Message(answer, false))
                                        loading = false
                                    }
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Send,
                            null,
                            tint = colors.accent
                        )
                    }
                }

                Spacer(Modifier.height(5.dp))

                Text(
                    "AI может ошибаться. Проверяй важную информацию.",
                    color = colors.secondary,
                    fontSize = 10.sp
                )
            }

            Spacer(Modifier.height(10.dp))
        }
    }

    previewPath?.let { path ->
        Dialog(onDismissRequest = { previewPath = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f)
                    .clip(RoundedCornerShape(18.dp))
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
                .widthIn(max = 240.dp)
                .heightIn(max = 220.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onClick() },
            contentScale = ContentScale.Crop
        )
    }
}

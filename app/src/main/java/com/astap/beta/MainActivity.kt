package com.astap.beta

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint as NativePaint
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.*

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
        Color(0xFF080B17),
        Color(0xFF171D30),
        Color.White,
        Color(0xFFB5C1D8),
        Color(0xFF91C8FF),
        Color(0xFF1B2940)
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
        Color(0xFF777777),
        Color(0xFF242424)
    )

    else -> ThemeColors(
        Color(0xFF100D19),
        Color(0xFF1D1928),
        Color.White,
        Color(0xFFAAA2B8),
        Color(0xFFAD7BFF),
        Color(0xFF252130)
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
            target.outputStream().use { output ->
                source.copyTo(output)
            }
        }

        target.absolutePath
    } catch (e: Exception) {
        null
    }
}

fun cleanMathText(input: String): String {
    var result = input

    result = result
        .replace("\\(", "")
        .replace("\\)", "")
        .replace("\\[", "")
        .replace("\\]", "")
        .replace("\\angle", "∠")
        .replace("\\measuredangle", "∠")
        .replace("\\degree", "°")
        .replace("\\circ", "°")
        .replace("\\times", "×")
        .replace("\\cdot", "·")
        .replace("\\pi", "π")
        .replace("\\alpha", "α")
        .replace("\\beta", "β")
        .replace("\\gamma", "γ")
        .replace("\\theta", "θ")
        .replace("\\neq", "≠")
        .replace("\\leq", "≤")
        .replace("\\geq", "≥")
        .replace("\\approx", "≈")
        .replace("\\infty", "∞")
        .replace("\\sqrt", "√")
        .replace("\\pm", "±")
        .replace("\\rightarrow", "→")
        .replace("\\to", "→")
        .replace("\\text{", "")
        .replace("\\mathrm{", "")
        .replace("\\mathbf{", "")
        .replace("\\,", " ")
        .replace("\\;", " ")
        .replace("\\!", "")
        .replace("$", "")

    result = result.replace(Regex("""\\[a-zA-Z]+"""), "")
    result = result.replace("{", "").replace("}", "")
    result = result.replace(Regex("""[ \t]+"""), " ")
    result = result.replace(Regex("""\n[ \t]+"""), "\n")
    result = result.replace(Regex("""\n{3,}"""), "\n\n")

    return result.trim()
}

fun readDrawingPoints(array: JSONArray?): List<Pair<Float, Float>> {
    if (array == null) return emptyList()

    val result = mutableListOf<Pair<Float, Float>>()

    for (i in 0 until array.length()) {
        val point = array.optJSONArray(i) ?: continue
        if (point.length() < 2) continue

        result.add(
            Pair(
                point.optDouble(0, 0.0).toFloat(),
                point.optDouble(1, 0.0).toFloat()
            )
        )
    }

    return result
}
@Composable
fun AstapApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs = remember {
        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
    }

    var chats by remember {
        mutableStateOf(loadChats(context))
    }

    var currentChatId by remember {
        mutableStateOf(
            prefs.getString("current_chat_id", null)
                ?: chats.firstOrNull()?.id
                ?: ""
        )
    }

    if (chats.isEmpty()) {
        val chat = createChat()
        chats = listOf(chat)
        currentChatId = chat.id
    }

    var themeName by remember {
        mutableStateOf(prefs.getString("theme", "Фиолетовая") ?: "Фиолетовая")
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }

    var inputText by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<String?>(null) }
    var attachedImage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf("") }

    val colors = getTheme(themeName)

    val currentChat = chats.firstOrNull { it.id == currentChatId }
        ?: chats.first()

    fun updateChat(updated: ChatData) {
        chats = chats.map {
            if (it.id == updated.id) updated else it
        }
        saveChats(context, chats, currentChatId)
    }

    fun newChat() {
        val chat = createChat()
        chats = chats + chat
        currentChatId = chat.id
        inputText = ""
        attachedImage = null
        drawerOpen = false
        saveChats(context, chats, currentChatId)
    }

    fun deleteChat(chatId: String) {
        chats = chats.filterNot { it.id == chatId }

        if (chats.isEmpty()) {
            val chat = createChat()
            chats = listOf(chat)
            currentChatId = chat.id
        } else if (currentChatId == chatId) {
            currentChatId = chats.first().id
        }

        saveChats(context, chats, currentChatId)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            attachedImage = copyImage(context, uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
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

                attachedImage = file.absolutePath
            } catch (e: Exception) {
                errorMessage = "Не удалось сохранить фотографию"
            }
        }
    }

    fun sendMessage() {
        val question = inputText.trim()
        val imagePath = attachedImage

        if (question.isEmpty() && imagePath == null) return
        if (sending) return

        if (apiKey.isBlank()) {
            errorMessage = "Сначала добавь API-ключ Groq в настройках"
            settingsOpen = true
            return
        }

        val userMessage = Message(
            question.ifBlank { "Что изображено на этой фотографии?" },
            true,
            imagePath
        )

        val oldMessages = currentChat.messages

        val updatedMessages = oldMessages + userMessage

        val updatedChat = currentChat.copy(
            title = if (oldMessages.size <= 1 && question.isNotBlank()) {
                question.take(35)
            } else {
                currentChat.title
            },
            messages = updatedMessages
        )

        updateChat(updatedChat)

        inputText = ""
        attachedImage = null
        sending = true
        errorMessage = ""

        scope.launch {
            try {
                val answer = withContext(Dispatchers.IO) {
                    askGroq(
                        apiKey = apiKey,
                        oldMessages = oldMessages,
                        actualQuestion = userMessage.text,
                        imagePath = imagePath
                    )
                }

                val latestChat = chats.firstOrNull {
                    it.id == currentChatId
                }

                if (latestChat != null) {
                    updateChat(
                        latestChat.copy(
                            messages = latestChat.messages +
                                Message(answer, false)
                        )
                    )
                }
            } catch (e: Exception) {
                val latestChat = chats.firstOrNull {
                    it.id == currentChatId
                }

                if (latestChat != null) {
                    updateChat(
                        latestChat.copy(
                            messages = latestChat.messages +
                                Message(
                                    "Ошибка: ${e.message ?: "неизвестная ошибка"}",
                                    false
                                )
                        )
                    )
                }
            } finally {
                sending = false
            }
        }
    }

    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.panel)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        drawerOpen = true
                    }) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "Меню",
                            tint = colors.text
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "ASTAP BETA",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )

                        Text(
                            currentChat.title,
                            color = colors.secondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    IconButton(onClick = {
                        settingsOpen = true
                    }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Настройки",
                            tint = colors.text
                        )
                    }

                    IconButton(onClick = {
                        newChat()
                    }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Новый чат",
                            tint = colors.text
                        )
                    }
                }

                val listState = rememberLazyListState()

                LaunchedEffect(currentChat.messages.size) {
                    if (currentChat.messages.isNotEmpty()) {
                        listState.animateScrollToItem(
                            currentChat.messages.lastIndex
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(
                        horizontal = 12.dp,
                        vertical = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(currentChat.messages) { _, message ->
                        MessageBubble(
                            message = message,
                            colors = colors,
                            onImageClick = {
                                previewImage = it
                            }
                        )
                    }

                    if (sending) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp
                                )

                                Spacer(Modifier.width(10.dp))

                                Text(
                                    "ASTAP думает...",
                                    color = colors.secondary
                                )
                            }
                        }
                    }
                }

                if (attachedImage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = BitmapFactory.decodeFile(
                                attachedImage
                            ).asImageBitmap(),
                            contentDescription = "Фото",
                            modifier = Modifier
                                .size(65.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    previewImage = attachedImage
                                },
                            contentScale = ContentScale.Crop
                        )

                        IconButton(onClick = {
                            attachedImage = null
                        }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Убрать фото",
                                tint = colors.text
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.panel)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        galleryLauncher.launch("image/*")
                    }) {
                        Icon(
                            Icons.Default.Image,
                            contentDescription = "Галерея",
                            tint = colors.accent
                        )
                    }

                    IconButton(onClick = {
                        cameraLauncher.launch(null)
                    }) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Камера",
                            tint = colors.accent
                        )
                    }

                    BasicTextField(
                        value = inputText,
                        onValueChange = {
                            inputText = it
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        textStyle = TextStyle(
                            color = colors.text,
                            fontSize = 15.sp
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        decorationBox = { innerTextField ->
                            Box {
                                if (inputText.isEmpty()) {
                                    Text(
                                        "Напиши сообщение...",
                                        color = colors.secondary,
                                        fontSize = 15.sp
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    IconButton(
                        onClick = {
                            sendMessage()
                        },
                        enabled = !sending
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = "Отправить",
                            tint = if (sending) {
                                colors.secondary
                            } else {
                                colors.accent
                            }
                        )
                    }
                }
            }

            if (drawerOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.82f)
                            .background(colors.panel)
                            .padding(14.dp)
                    ) {
                        Text(
                            "ASTAP BETA",
                            color = colors.text,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(18.dp))

                        Button(
                            onClick = { newChat() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent
                            )
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Новый чат")
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            "История чатов",
                            color = colors.secondary,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier.weight(1f)
                        ) {
                            items(chats.reversed()) { chat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (chat.id == currentChatId) {
                                                colors.bubble
                                            } else {
                                                Color.Transparent
                                            }
                                        )
                                        .clickable {
                                            currentChatId = chat.id
                                            drawerOpen = false
                                            saveChats(
                                                context,
                                                chats,
                                                currentChatId
                                            )
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Chat,
                                        contentDescription = null,
                                        tint = colors.accent
                                    )

                                    Spacer(Modifier.width(8.dp))

                                    Text(
                                        chat.title,
                                        color = colors.text,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )

                                    IconButton(
                                        onClick = {
                                            deleteChat(chat.id)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Удалить",
                                            tint = colors.secondary
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                settingsOpen = true
                                drawerOpen = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Настройки")
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                drawerOpen = false
                            }
                    )
                }
            }

            if (settingsOpen) {
                SettingsDialog(
                    colors = colors,
                    themeName = themeName,
                    apiKey = apiKey,
                    onThemeChange = {
                        themeName = it
                        prefs.edit().putString("theme", it).apply()
                    },
                    onApiKeyChange = {
                        apiKey = it
                        prefs.edit().putString("api_key", it).apply()
                    },
                    onClose = {
                        settingsOpen = false
                    }
                )
            }

            if (previewImage != null) {
                ImagePreviewDialog(
                    path = previewImage!!,
                    onClose = {
                        previewImage = null
                    }
                )
            }

            if (errorMessage.isNotBlank()) {
                AlertDialog(
                    onDismissRequest = {
                        errorMessage = ""
                    },
                    title = {
                        Text("ASTAP")
                    },
                    text = {
                        Text(errorMessage)
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            errorMessage = ""
                        }) {
                            Text("ОК")
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: Message,
    colors: ThemeColors,
    onImageClick: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.user) {
            Arrangement.End
        } else {
            Arrangement.Start
        }
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (message.user) colors.bubble else colors.panel
                )
                .padding(12.dp)
        ) {
            if (!message.user) {
                Text(
                    "ASTAP",
                    color = colors.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(5.dp))
            }

            if (message.imagePath != null) {
                val bitmap = remember(message.imagePath) {
                    BitmapFactory.decodeFile(message.imagePath)
                }

                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Прикреплённое фото",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onImageClick(message.imagePath)
                            },
                        contentScale = ContentScale.Crop
                    )

                    Spacer(Modifier.height(7.dp))
                }
            }

            Text(
                cleanMathText(message.text),
                color = colors.text,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
fun SettingsDialog(
    colors: ThemeColors,
    themeName: String,
    apiKey: String,
    onThemeChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onClose: () -> Unit
) {
    var keyText by remember(apiKey) {
        mutableStateOf(apiKey)
    }

    var selectedTheme by remember(themeName) {
        mutableStateOf(themeName)
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = colors.panel,
        title = {
            Text(
                "Настройки ASTAP",
                color = colors.text
            )
        },
        text = {
            Column {
                Text(
                    "API-ключ Groq",
                    color = colors.text,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = keyText,
                    onValueChange = {
                        keyText = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text("Вставь API-ключ")
                    },
                    visualTransformation =
                        androidx.compose.ui.text.input.PasswordVisualTransformation()
                )

                Spacer(Modifier.height(18.dp))

                Text(
                    "Тема оформления",
                    color = colors.text,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                val themes = listOf(
                    "Фиолетовая",
                    "Новогодняя",
                    "Чёрная",
                    "Белая",
                    "Чёрно-белая"
                )

                themes.forEach { theme ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTheme = theme
                            }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTheme == theme,
                            onClick = {
                                selectedTheme = theme
                            }
                        )

                        Text(
                            theme,
                            color = colors.text
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApiKeyChange(keyText.trim())
                onThemeChange(selectedTheme)
                onClose()
            }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun ImagePreviewDialog(
    path: String,
    onClose: () -> Unit
) {
    val bitmap = remember(path) {
        BitmapFactory.decodeFile(path)
    }

    Dialog(onDismissRequest = onClose) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black, RoundedCornerShape(12.dp))
                .clickable {
                    onClose()
                }
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Просмотр фотографии",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}
suspend fun askGroq(
    apiKey: String,
    oldMessages: List<Message>,
    actualQuestion: String,
    imagePath: String?
): String {

    val client = OkHttpClient.Builder()
        .callTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    val systemPrompt = """
Ты — ASTAP BETA, умный ИИ-помощник.

ОБЩЕНИЕ:
- Отвечай на русском языке, если пользователь не попросил другой язык.
- Будь дружелюбным, понятным и внимательным.
- Учитывай всю предыдущую переписку.
- Не воспринимай каждое новое сообщение как отдельный вопрос.
- Если пользователь пишет "почему?", "а дальше?", "объясни второй шаг", "а это как?" — определи, к чему относится вопрос, используя историю чата.
- Не заставляй пользователя повторять уже предоставленную информацию.
- Если контекста действительно недостаточно, задай один уточняющий вопрос.

ОБЪЯСНЕНИЯ:
- Объясняй подробно, но простыми словами.
- Разбивай большие ответы на абзацы.
- Для инструкций используй нумерованные шаги.
- Не пропускай важные промежуточные действия.
- Для сложных тем приводи понятные примеры.

МАТЕМАТИКА:
- Показывай ход решения, а не только ответ.
- Сначала записывай условие, затем формулу, подстановку и результат.
- Проверяй вычисления.
- Используй понятные математические символы.

ГЕОМЕТРИЯ:
- Если пользователь просит построить геометрический чертёж, при необходимости добавляй в конец ответа блок:
[[DRAWING]]
{"type":"line","points":[[0,0],[100,100]]}
[[/DRAWING]]
- Координаты должны быть числовыми.
- Не добавляй блок чертежа, если он не нужен.

ВАЖНО:
- Не выдумывай факты.
- Если не уверен в ответе, честно скажи об этом.
- Помни, что текущий вопрос может быть продолжением предыдущего.
""".trimIndent()

    val history = JSONArray()

    history.put(
        JSONObject()
            .put("role", "system")
            .put("content", systemPrompt)
    )

    // Передаём предыдущие сообщения, чтобы модель помнила разговор.
    // Последнее сообщение добавляется отдельно ниже.
    val contextMessages = oldMessages.takeLast(30)

    for (message in contextMessages) {
        val content = if (message.imagePath != null) {
            message.text +
                "\n[Ранее в этом чате пользователь прикреплял фотографию.]"
        } else {
            message.text
        }

        history.put(
            JSONObject()
                .put(
                    "role",
                    if (message.user) "user" else "assistant"
                )
                .put("content", content)
        )
    }

    val latestContent: Any = if (imagePath != null) {
        val bytes = File(imagePath).readBytes()
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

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
                            "data:image/jpeg;base64,$base64"
                        )
                    )
            )
    } else {
        actualQuestion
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

    val requestJson = JSONObject()
        .put("model", model)
        .put("messages", history)
        .put("temperature", 0.6)
        .put("max_tokens", 4096)

    val body = requestJson.toString()
        .toRequestBody("application/json".toMediaType())

    val request = Request.Builder()
        .url("https://api.groq.com/openai/v1/chat/completions")
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("Content-Type", "application/json")
        .post(body)
        .build()

    return withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->

            val responseText = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                throw Exception(
                    "Groq API (${response.code}): $responseText"
                )
            }

            val json = JSONObject(responseText)

            val choices = json.optJSONArray("choices")
                ?: throw Exception("Groq не вернул ответ")

            if (choices.length() == 0) {
                throw Exception("Пустой ответ от Groq")
            }

            val message = choices
                .getJSONObject(0)
                .getJSONObject("message")

            val answer = message.optString("content", "")

            if (answer.isBlank()) {
                throw Exception("Модель вернула пустой ответ")
            }

            cleanMathText(answer)
        }
    }
}

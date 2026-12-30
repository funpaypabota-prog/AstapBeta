
package com.astap.beta

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AstapApp() }
    }
}

data class Message(
    val text: String,
    val user: Boolean
)

data class SnowFlake(
    val x: Float,
    val y: Float,
    val speed: Float,
    val radius: Float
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
            Color(0xFF080808),
            Color(0xFF202020),
            Color.White,
            Color(0xFFBDBDBD),
            Color.White,
            Color(0xFF303030)
        )
        "Белая" -> ThemeColors(
            Color(0xFFF4F4F7),
            Color.White,
            Color(0xFF171717),
            Color(0xFF777777),
            Color(0xFF7250D5),
            Color(0xFFE7E2F2)
        )
        "Чёрно-белая" -> ThemeColors(
            Color(0xFF777777),
            Color(0xFF333333),
            Color.White,
            Color(0xFFDDDDDD),
            Color.White,
            Color(0xFF555555)
        )
        else -> ThemeColors(
            Color(0xFF000000),
            Color(0xFF171717),
            Color.White,
            Color(0xFFAAAAAA),
            Color(0xFF9B5CFF),
            Color(0xFF252525)
        )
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
        mutableStateOf(
            prefs.getString("theme", "Чёрная") ?: "Чёрная"
        )
    }

    val colors = getTheme(themeName)

    var tab by remember { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }

    val messages = remember {
        mutableStateListOf(
            Message("Привет! Я ASTAP BETA 💜 Чем помогу?", false)
        )
    }

    val scope = rememberCoroutineScope()

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        selectedImage = uri
    }

    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val file = java.io.File(
                context.cacheDir,
                "astap_photo.jpg"
            )
            file.outputStream().use {
                bitmap.compress(
                    android.graphics.Bitmap.CompressFormat.JPEG,
                    90,
                    it
                )
            }
            selectedImage = Uri.fromFile(file)
        }
    }

    val infinite = rememberInfiniteTransition(label = "snow")

    val snowProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (prompt.isNotEmpty()) 3500 else 7000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "snowProgress"
    )

    val snowflakes = remember {
        List(75) {
            SnowFlake(
                Random.nextFloat(),
                Random.nextFloat(),
                0.4f + Random.nextFloat() * 1.5f,
                1.2f + Random.nextFloat() * 2.2f
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(9.dp))

            // HEADER
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "ASTAP BETA",
                        color = colors.text,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Твой AI-помощник",
                        color = colors.secondary,
                        fontSize = 12.sp
                    )
                }

                Box(
                    Modifier
                        .size(43.dp)
                        .clip(CircleShape)
                        .background(colors.panel)
                        .clickable { tab = 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Settings,
                        null,
                        tint = colors.accent
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            // MAIN SCREEN
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(180)) +
                        scaleIn(initialScale = 0.96f))
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "pages"
            ) { page ->

                if (page == 0) {

                    Column(Modifier.fillMaxSize()) {

                        LazyColumn(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement =
                                Arrangement.spacedBy(12.dp),
                            contentPadding =
                                PaddingValues(vertical = 8.dp)
                        ) {
                            items(messages) { message ->

                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        if (message.user)
                                            Arrangement.End
                                        else
                                            Arrangement.Start
                                ) {
                                    Box(
                                        Modifier
                                            .widthIn(max = 300.dp)
                                            .clip(
                                                RoundedCornerShape(20.dp)
                                            )
                                            .background(
                                                if (message.user)
                                                    colors.accent
                                                else
                                                    colors.bubble
                                            )
                                            .padding(14.dp)
                                    ) {
                                        Text(
                                            message.text,
                                            color = if (
                                                themeName == "Белая" &&
                                                message.user
                                            ) Color.White else colors.text,
                                            fontSize = 15.sp
                                        )
                                    }
                                }
                            }

                            if (loading) {
                                item {
                                    Text(
                                        "ASTAP думает...",
                                        color = colors.accent
                                    )
                                }
                            }
                        }

                        if (selectedImage != null) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 5.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    "📷 Фото добавлено",
                                    color = colors.accent
                                )
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    onClick = {
                                        selectedImage = null
                                    }
                                ) {
                                    Text("Убрать")
                                }
                            }
                        }

                        // INPUT
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(colors.panel)
                                .padding(5.dp),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { camera.launch(null) }
                            ) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    null,
                                    tint = colors.accent
                                )
                            }

                            IconButton(
                                onClick = {
                                    gallery.launch("image/*")
                                }
                            ) {
                                Icon(
                                    Icons.Default.Image,
                                    null,
                                    tint = colors.accent
                                )
                            }

                            BasicTextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(9.dp),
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

                                    if (question.isNotEmpty()) {
                                        prompt = ""

                                        val photo = selectedImage
                                        selectedImage = null

                                        messages.add(
                                            Message(question, true)
                                        )

                                        if (apiKey.isBlank()) {
                                            messages.add(
                                                Message(
                                                    "Добавь Groq API Key в настройках.",
                                                    false
                                                )
                                            )
                                        } else {
                                            loading = true

                                            scope.launch {
                                                val answer =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        try {
                                                            val client =
                                                                OkHttpClient()

                                                            val content =
                                                                if (photo != null) {
                                                                    val bytes =
                                                                        context
                                                                            .contentResolver
                                                                            .openInputStream(photo)
                                                                            ?.use {
                                                                                it.readBytes()
                                                                            }
                                                                            ?: byteArrayOf()

                                                                    val encoded =
                                                                        Base64.encodeToString(
                                                                            bytes,
                                                                            Base64.NO_WRAP
                                                                        )

                                                                    JSONArray()
                                                                        .put(
                                                                            JSONObject()
                                                                                .put(
                                                                                    "type",
                                                                                    "text"
                                                                                )
                                                                                .put(
                                                                                    "text",
                                                                                    question
                                                                                )
                                                                        )
                                                                        .put(
                                                                            JSONObject()
                                                                                .put(
                                                                                    "type",
                                                                                    "image_url"
                                                                                )
                                                                                .put(
                                                                                    "image_url",
                                                                                    JSONObject()
                                                                                        .put(
                                                                                            "url",
                                                                                            "data:image/jpeg;base64,$encoded"
                                                                                        )
                                                                                )
                                                                        )
                                                                } else {
                                                                    question
                                                                }

                                                            val history =
                                                                JSONArray()

                                                            history.put(
                                                                JSONObject()
                                                                    .put(
                                                                        "role",
                                                                        "system"
                                                                    )
                                                                    .put(
                                                                        "content",
                                                                        "Ты ASTAP BETA. Отвечай понятно, дружелюбно и подробно. Если прислали фото задания, реши его и объясни решение."
                                                                    )
                                                            )

                                                            history.put(
                                                                JSONObject()
                                                                    .put(
                                                                        "role",
                                                                        "user"
                                                                    )
                                                                    .put(
                                                                        "content",
                                                                        content
                                                                    )
                                                            )

                                                            val model =
                                                                if (photo != null)
                                                                    "qwen/qwen3.8-27b"
                                                                else
                                                                    "openai/gpt-oss-120b"

                                                            val json =
                                                                JSONObject()
                                                                    .put(
                                                                        "model",
                                                                        model
                                                                    )
                                                                    .put(
                                                                        "messages",
                                                                        history
                                                                    )

                                                            val request =
                                                                Request.Builder()
                                                                    .url(
                                                                        "https://api.groq.com/openai/v1/chat/completions"
                                                                    )
                                                                    .addHeader(
                                                                        "Authorization",
                                                                        "Bearer $apiKey"
                                                                    )
                                                                    .post(
                                                                        json.toString()
                                                                            .toRequestBody(
                                                                                "application/json".toMediaType()
                                                                            )
                                                                    )
                                                                    .build()

                                                            client.newCall(
                                                                request
                                                            ).execute().use {
                                                                response ->
                                                                val body =
                                                                    response.body
                                                                        ?.string()
                                                                        ?: ""

                                                                if (!response.isSuccessful) {
                                                                    "Ошибка Groq ${response.code}: $body"
                                                                } else {
                                                                    JSONObject(body)
                                                                        .getJSONArray(
                                                                            "choices"
                                                                        )
                                                                        .getJSONObject(0)
                                                                        .getJSONObject(
                                                                            "message"
                                                                        )
                                                                        .getString(
                                                                            "content"
                                                                        )
                                                                }
                                                            }
                                                        } catch (e: Exception) {
                                                            "Ошибка: ${e.message}"
                                                        }
                                                    }

                                                messages.add(
                                                    Message(answer, false)
                                                )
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

                } else {

                    // SETTINGS
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            "Настройки",
                            color = colors.text,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(20.dp))

                        Text(
                            "Оформление приложения",
                            color = colors.accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        val themes = listOf(
                            "Новогодняя",
                            "Чёрная",
                            "Белая",
                            "Чёрно-белая"
                        )

                        themes.forEach { name ->
                            val theme = getTheme(name)

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 9.dp)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(theme.panel)
                                    .border(
                                        width = if (themeName == name)
                                            2.dp else 1.dp,
                                        color = if (themeName == name)
                                            colors.accent
                                        else
                                            Color.Gray.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(17.dp)
                                    )
                                    .clickable {
                                        themeName = name
                                        prefs.edit()
                                            .putString("theme", name)
                                            .apply()
                                    }
                                    .padding(15.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(35.dp)
                                        .clip(CircleShape)
                                        .background(theme.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (name) {
                                        "Новогодняя" -> Text("❄")
                                        "Белая" -> Text("☀")
                                        "Чёрно-белая" -> Text("◐")
                                        else -> Text("●", color = Color.White)
                                    }
                                }

                                Spacer(Modifier.width(13.dp))

                                Text(
                                    name,
                                    color = theme.text,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )

                                if (themeName == name) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        null,
                                        tint = theme.accent
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Text(
                            "Подключение Groq",
                            color = colors.accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text("Groq API Key")
                            },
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
                            )
                        ) {
                            Text(
                                "Сохранить ключ",
                                color = if (themeName == "Белая")
                                    Color.White else Color.Black
                            )
                        }

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "ASTAP BETA • Версия 3.0",
                            color = colors.secondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // NAVIGATION - RAISED HIGHER
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp, bottom = 25.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(colors.panel)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavigationBubble(
                    "Чат",
                    Icons.Default.Chat,
                    tab == 0,
                    colors
                ) {
                    tab = 0
                }

                NavigationBubble(
                    "Настройки",
                    Icons.Default.Settings,
                    tab == 1,
                    colors
                ) {
                    tab = 1
                }
            }
        }

        // NEW YEAR SNOW
        if (themeName == "Новогодняя") {
            Canvas(Modifier.fillMaxSize()) {
                val count =
                    if (prompt.isNotEmpty()) 75 else 38

                snowflakes.take(count).forEach { flake ->
                    val y =
                        ((flake.y + snowProgress * flake.speed) % 1f) *
                            size.height

                    val x =
                        flake.x * size.width +
                            kotlin.math.sin(
                                (snowProgress * 6.28f + flake.y) *
                                    2f
                            ) * 12f

                    drawCircle(
                        color = Color.White.copy(
                            alpha = 0.45f + flake.radius / 6f
                        ),
                        radius = flake.radius,
                        center = androidx.compose.ui.geometry.Offset(
                            x,
                            y
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun NavigationBubble(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    colors: ThemeColors,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (selected)
            colors.accent else colors.secondary,
        label = "navigation"
    )

    Row(
        Modifier
            .clip(CircleShape)
            .background(
                if (selected)
                    colors.accent.copy(alpha = 0.16f)
                else
                    Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )

        Spacer(Modifier.width(7.dp))

        Text(
            title,
            color = tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

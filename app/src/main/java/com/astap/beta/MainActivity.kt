
package com.astap.beta

import android.content.Context
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import android.util.Base64

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AstapApp() }
    }
}

data class Message(
    val text: String,
    val user: Boolean,
    val image: Uri? = null
)

private val bg = Color(0xFF090713)
private val panel = Color(0xFF191329)
private val violet = Color(0xFF9B5CFF)
private val blue = Color(0xFF55C7FF)
private val white = Color.White

@Composable
fun AstapApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }
    var prompt by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }

    val messages = remember {
        mutableStateListOf(
            Message("Привет! Я ASTAP BETA 💜 Чем займёмся?", false)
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

    val infinite = rememberInfiniteTransition(label = "bubbles")
    val bubble by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bubble"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Box(
            Modifier
                .offset(x = (-65).dp, y = 110.dp + bubble.dp)
                .size(190.dp)
                .background(
                    violet.copy(alpha = 0.13f),
                    CircleShape
                )
                .blur(45.dp)
        )

        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 65.dp, y = (-100).dp - bubble.dp)
                .size(210.dp)
                .background(
                    blue.copy(alpha = 0.12f),
                    CircleShape
                )
                .blur(45.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(15.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "ASTAP BETA",
                        color = white,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Твой AI-помощник",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )
                }

                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(panel)
                        .clickable {
                            tab = 1
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Settings,
                        null,
                        tint = violet
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    fadeIn(tween(160)) +
                        scaleIn(initialScale = 0.96f) togetherWith
                        fadeOut(tween(100))
                },
                label = "screen"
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
                                                    Brush.linearGradient(
                                                        listOf(
                                                            violet,
                                                            Color(0xFF5634A0)
                                                        )
                                                    )
                                                else
                                                    Brush.linearGradient(
                                                        listOf(
                                                            panel,
                                                            Color(0xFF241A38)
                                                        )
                                                    )
                                            )
                                            .padding(15.dp)
                                    ) {
                                        Text(
                                            message.text,
                                            color = white,
                                            fontSize = 15.sp
                                        )
                                    }
                                }
                            }

                            if (loading) {
                                item {
                                    Text(
                                        "ASTAP думает...",
                                        color = blue
                                    )
                                }
                            }
                        }

                        if (selectedImage != null) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    "📷 Фото добавлено",
                                    color = blue
                                )
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    onClick = {
                                        selectedImage = null
                                    }
                                ) {
                                    Text("Убрать", color = violet)
                                }
                            }
                        }

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(panel)
                                .padding(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { camera.launch(null) }
                            ) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    null,
                                    tint = blue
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
                                    tint = violet
                                )
                            }

                            BasicTextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(9.dp),
                                textStyle = TextStyle(
                                    color = white,
                                    fontSize = 14.sp
                                ),
                                decorationBox = { inner ->
                                    if (prompt.isEmpty()) {
                                        Text(
                                            "Напиши сообщение...",
                                            color = Color.Gray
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
                                            Message(
                                                question,
                                                true,
                                                photo
                                            )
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
                                                                        context.contentResolver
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
                                                                        "Ты ASTAP BETA, полезный AI-помощник. Если пользователь прислал фото задания, внимательно прочитай его и реши задание с объяснением."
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

                                                            val json =
                                                                JSONObject()
                                                                    .put(
                                                                        "model",
                                                                        if (photo != null)
                                                                            "meta-llama/llama-4-scout-17b-16e-instruct"
                                                                        else
                                                                            "openai/gpt-oss-120b"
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
                                    tint = violet
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            "AI может ошибаться. Проверяй важную информацию.",
                            color = Color.Gray,
                            fontSize = 10.sp
                        )
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(
                                rememberScrollState()
                            )
                    ) {
                        Text(
                            "Настройки",
                            color = white,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(18.dp))

                        Text(
                            "Подключение Groq",
                            color = blue,
                            fontSize = 14.sp
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Groq API Key") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = white,
                                unfocusedTextColor = white,
                                focusedBorderColor = violet,
                                unfocusedBorderColor = Color.Gray
                            )
                        )

                        Spacer(Modifier.height(12.dp))

                        Button(
                            onClick = {
                                prefs.edit()
                                    .putString("api_key", apiKey.trim())
                                    .apply()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = violet
                            )
                        ) {
                            Text("Сохранить ключ")
                        }

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "ASTAP BETA",
                            color = white,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Версия 2.0 • AI Assistant",
                            color = Color.Gray
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(panel)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavigationBubble(
                    title = "Чат",
                    icon = Icons.Default.Chat,
                    selected = tab == 0
                ) {
                    tab = 0
                }

                NavigationBubble(
                    title = "Настройки",
                    icon = Icons.Default.Settings,
                    selected = tab == 1
                ) {
                    tab = 1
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
    onClick: () -> Unit
) {
    val color by animateColorAsState(
        if (selected) violet else Color.Gray,
        label = "navColor"
    )

    Row(
        Modifier
            .clip(CircleShape)
            .background(
                if (selected)
                    violet.copy(alpha = 0.20f)
                else
                    Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 25.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            tint = color,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            color = color,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

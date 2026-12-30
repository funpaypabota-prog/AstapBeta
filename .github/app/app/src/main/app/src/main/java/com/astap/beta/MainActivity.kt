herepackage com.astap.beta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AstapApp()
        }
    }
}

@Composable
fun AstapApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astap_settings", 0)
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }
    var showSettings by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage("Привет! Я ASTAP BETA. Чем могу помочь?", false)
        )
    }

    val scope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFBB86FC),
            background = Color(0xFF100B18),
            surface = Color(0xFF1B1425)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF100B18)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "ASTAP BETA",
                            color = Color(0xFFBB86FC),
                            fontSize = 25.sp
                        )
                        Text(
                            "Твой AI-помощник",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }

                    TextButton(onClick = { showSettings = true }) {
                        Text("Настройки")
                    }
                }

                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { message ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.fromUser)
                                Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                color = if (message.fromUser)
                                    Color(0xFF58358A)
                                else
                                    Color(0xFF251C32),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.widthIn(max = 300.dp)
                            ) {
                                Text(
                                    text = message.text,
                                    color = Color.White,
                                    modifier = Modifier.padding(13.dp)
                                )
                            }
                        }
                    }

                    if (loading) {
                        item {
                            Text(
                                "ASTAP думает...",
                                color = Color(0xFFBB86FC)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Напиши сообщение...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp)
                    )

                    Spacer(Modifier.width(8.dp))

                    Button(
                        enabled = !loading && input.isNotBlank(),
                        onClick = {
                            val question = input.trim()

                            if (apiKey.isBlank()) {
                                showSettings = true
                            } else {
                                messages.add(
                                    ChatMessage(question, true)
                                )
                                input = ""
                                loading = true

                                scope.launch {
                                    try {
                                        val answer = withContext(Dispatchers.IO) {
                                            askGroq(
                                                apiKey,
                                                messages.toList()
                                            )
                                        }
                                        messages.add(
                                            ChatMessage(answer, false)
                                        )
                                    } catch (e: Exception) {
                                        messages.add(
                                            ChatMessage(
                                                "Ошибка: ${e.message ?: "Не удалось получить ответ"}",
                                                false
                                            )
                                        )
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        }
                    ) {
                        Text("➤")
                    }
                }

                Text(
                    "AI может ошибаться. Проверяй важную информацию.",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Настройки ASTAP") },
                text = {
                    Column {
                        Text("Вставь свой API-ключ Groq:")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            placeholder = { Text("gsk_...") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Ключ сохраняется на этом телефоне. Не отправляй его никому.",
                            fontSize = 12.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        prefs.edit()
                            .putString("api_key", apiKey.trim())
                            .apply()
                        showSettings = false
                    }) {
                        Text("Сохранить")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSettings = false
                    }) {
                        Text("Закрыть")
                    }
                }
            )
        }
    }
}

fun askGroq(
    apiKey: String,
    messages: List<ChatMessage>
): String {
    val client = OkHttpClient()

    val history = JSONArray()

    history.put(
        JSONObject()
            .put("role", "system")
            .put(
                "content",
                "Ты ASTAP BETA — полезный AI-помощник. Отвечай понятно и на языке пользователя."
            )
    )

    messages.takeLast(20).forEach { message ->
        history.put(
            JSONObject()
                .put(
                    "role",
                    if (message.fromUser) "user" else "assistant"
                )
                .put("content", message.text)
        )
    }

    val json = JSONObject()
        .put("model", "llama-3.3-70b-versatile")
        .put("messages", history)
        .put("temperature", 0.7)

    val body = json.toString()
        .toRequestBody("application/json".toMediaType())

    val request = Request.Builder()
        .url("https://api.groq.com/openai/v1/chat/completions")
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("Content-Type", "application/json")
        .post(body)
        .build()

    client.newCall(request).execute().use { response ->
        val result = response.body?.string() ?: ""

        if (!response.isSuccessful) {
            throw Exception("Groq ${response.code}: $result")
        }

        return JSONObject(result)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }
}


package com.astap.beta

import android.content.Context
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AstapApp()
        }
    }
}

data class ChatMessage(
    val text: String,
    val isUser: Boolean
)

@Composable
fun AstapApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astap", Context.MODE_PRIVATE)
    }

    var apiKey by remember {
        mutableStateOf(prefs.getString("api_key", "") ?: "")
    }
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage("Привет! Я ASTAP BETA. Чем могу помочь?", false)
        )
    }

    val scope = rememberCoroutineScope()

    val background = Color(0xFF100B1C)
    val purple = Color(0xFF873BCE)
    val card = Color(0xFF211631)
    val white = Color.White

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "ASTAP BETA",
                        color = white,
                        fontSize = 23.sp
                    )
                    Text(
                        "Твой AI-помощник",
                        color = Color.LightGray,
                        fontSize = 13.sp
                    )
                }

                TextButton(onClick = {
                    showSettings = true
                }) {
                    Text("Настройки", color = white)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { message ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (message.isUser)
                            Arrangement.End else Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    if (message.isUser) purple else card,
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(12.dp)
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
                            color = Color.LightGray
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(card, RoundedCornerShape(18.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(10.dp),
                    textStyle = TextStyle(
                        color = white,
                        fontSize = 15.sp
                    ),
                    decorationBox = { innerTextField ->
                        if (input.isEmpty()) {
                            Text(
                                "Напиши сообщение...",
                                color = Color.Gray
                            )
                        }
                        innerTextField()
                    }
                )

                Button(
                    onClick = {
                        val question = input.trim()

                        if (question.isNotEmpty() && !loading) {
                            messages.add(ChatMessage(question, true))
                            input = ""

                            if (apiKey.isBlank()) {
                                messages.add(
                                    ChatMessage(
                                        "Добавь Groq API Key в настройках.",
                                        false
                                    )
                                )
                            } else {
                                loading = true

                                scope.launch {
                                    val answer = withContext(Dispatchers.IO) {
                                        try {
                                            val client = OkHttpClient()

                                            val json = JSONObject().apply {
                                                put(
                                                    "model",
                                                    "openai/gpt-oss-120b"
                                                )

                                                val history = JSONArray()

                                                messages
                                                    .dropLast(1)
                                                    .takeLast(20)
                                                    .forEach { msg ->
                                                        history.put(
                                                            JSONObject().apply {
                                                                put(
                                                                    "role",
                                                                    if (msg.isUser)
                                                                        "user"
                                                                    else
                                                                        "assistant"
                                                                )
                                                                put("content", msg.text)
                                                            }
                                                        )
                                                    }

                                                history.put(
                                                    JSONObject().apply {
                                                        put("role", "user")
                                                        put("content", question)
                                                    }
                                                )

                                                put("messages", history)
                                            }

                                            val body = json.toString()
                                                .toRequestBody(
                                                    "application/json".toMediaType()
                                                )

                                            val request = Request.Builder()
                                                .url(
                                                    "https://api.groq.com/openai/v1/chat/completions"
                                                )
                                                .addHeader(
                                                    "Authorization",
                                                    "Bearer $apiKey"
                                                )
                                                .addHeader(
                                                    "Content-Type",
                                                    "application/json"
                                                )
                                                .post(body)
                                                .build()

                                            client.newCall(request).execute().use {
                                                response ->
                                                val result = response.body
                                                    ?.string() ?: ""

                                                if (!response.isSuccessful) {
                                                    "Ошибка Groq ${response.code}: $result"
                                                } else {
                                                    JSONObject(result)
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

                                    messages.add(
                                        ChatMessage(answer, false)
                                    )
                                    loading = false
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = purple
                    )
                ) {
                    Text("➤")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                "AI может ошибаться. Проверяй важную информацию.",
                color = Color.Gray,
                fontSize = 11.sp
            )
        }
    }

    if (showSettings) {
        var keyInput by remember { mutableStateOf(apiKey) }

        AlertDialog(
            onDismissRequest = {
                showSettings = false
            },
            title = {
                Text("Настройки ASTAP")
            },
            text = {
                Column {
                    Text("Groq API Key")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        placeholder = {
                            Text("Вставь API Key")
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    apiKey = keyInput.trim()
                    prefs.edit()
                        .putString("api_key", apiKey)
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
                    Text("Отмена")
                }
            }
        )
    }
}

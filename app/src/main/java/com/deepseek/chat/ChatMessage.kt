package com.deepseek.chat

data class ChatMessage(val role: String, var content: String) {
    val isUser: Boolean get() = role == "user"
}

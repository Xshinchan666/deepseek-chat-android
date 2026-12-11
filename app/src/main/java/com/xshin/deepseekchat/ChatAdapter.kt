package com.xshin.deepseekchat

import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class ChatAdapter : RecyclerView.Adapter<ChatAdapter.MessageViewHolder>() {

    private val messages = mutableListOf<ChatMessage>()

    class MessageViewHolder(val root: FrameLayout, val textView: TextView) :
        RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_message, parent, false) as FrameLayout
        val textView = view.findViewById<TextView>(R.id.tvMessage)
        return MessageViewHolder(view, textView)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val message = messages[position]
        val context = holder.itemView.context
        holder.textView.text = message.content
        val params = holder.textView.layoutParams as FrameLayout.LayoutParams
        if (message.isUser) {
            holder.textView.setBackgroundResource(R.drawable.bg_bubble_user)
            holder.textView.setTextColor(ContextCompat.getColor(context, R.color.white))
            params.gravity = Gravity.END
        } else {
            holder.textView.setBackgroundResource(R.drawable.bg_bubble_assistant)
            holder.textView.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            params.gravity = Gravity.START
        }
        holder.textView.layoutParams = params
    }

    override fun getItemCount(): Int = messages.size

    fun addMessage(message: ChatMessage) {
        messages.add(message)
        notifyItemInserted(messages.size - 1)
    }

    fun appendToLast(piece: String) {
        if (messages.isEmpty()) return
        val last = messages.last()
        last.content += piece
        notifyItemChanged(messages.size - 1)
    }

    fun getMessages(): List<ChatMessage> = messages.toList()

    fun clearAll() {
        messages.clear()
        notifyDataSetChanged()
    }
}

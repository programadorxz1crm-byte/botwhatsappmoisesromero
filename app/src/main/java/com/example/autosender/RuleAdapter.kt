package com.example.autosender

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RuleAdapter(
    private val rules: MutableList<NotificationRule>,
    private val onEdit: (NotificationRule) -> Unit,
    private val onDelete: (NotificationRule) -> Unit
) : RecyclerView.Adapter<RuleAdapter.RuleViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RuleViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_notification_rule, parent, false)
        return RuleViewHolder(view)
    }

    override fun onBindViewHolder(holder: RuleViewHolder, position: Int) {
        val rule = rules[position]
        holder.bind(rule)
    }

    override fun getItemCount() = rules.size

    inner class RuleViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val description: TextView = itemView.findViewById(R.id.text_view_rule_description)
        private val editButton: Button = itemView.findViewById(R.id.button_edit_rule)
        private val deleteButton: Button = itemView.findViewById(R.id.button_delete_rule)

        fun bind(rule: NotificationRule) {
            description.text = "- Si llega '${rule.keyword}', enviar archivo via ${rule.sendMethod}"
            editButton.setOnClickListener { onEdit(rule) }
            deleteButton.setOnClickListener { onDelete(rule) }
        }
    }
}

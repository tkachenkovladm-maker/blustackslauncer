package com.bluelauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val onClick: (View, AppInfo) -> Unit,
    private val onLong: (View, AppInfo) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private var all: List<AppInfo> = emptyList()
    private var shown: List<AppInfo> = emptyList()
    private var query = ""

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val label: TextView = v.findViewById(R.id.label)
    }

    fun submit(list: List<AppInfo>) {
        all = list
        applyFilter()
    }

    fun filter(q: String) {
        query = q.trim()
        applyFilter()
    }

    fun first(): AppInfo? = shown.firstOrNull()

    private fun applyFilter() {
        shown = if (query.isEmpty()) all else all.filter { it.label.contains(query, ignoreCase = true) }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        Springs.attachPress(v)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = shown[position]
        h.icon.setImageBitmap(app.icon)
        h.label.text = app.label
        h.itemView.setOnClickListener { onClick(h.itemView, app) }
        h.itemView.setOnLongClickListener { onLong(h.itemView, app); true }
    }

    override fun getItemCount() = shown.size
}

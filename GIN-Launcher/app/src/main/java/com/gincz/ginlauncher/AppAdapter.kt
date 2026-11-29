package com.gincz.ginlauncher

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    val apps: MutableList<AppInfo>,
    private val onAppClick: (AppInfo, Int) -> Unit,
    private val onAppLongClick: (AppInfo, Int) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    var movingPosition: Int? = null
    var isCompactMode: Boolean = false
    var isFavEditMode: Boolean = false
    var isHideEditMode: Boolean = false
    var hiddenPackages: Set<String> = emptySet()
    var globallyHiddenPackages: Set<String> = emptySet()

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    class AppViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val name: TextView = view.findViewById(R.id.appName)
        val container: View = view.findViewById(R.id.cardContainer)
        val hiddenBadge: ImageView = view.findViewById(R.id.ivHiddenBadge)
    }

    override fun getItemViewType(position: Int): Int {
        return if (isCompactMode) 1 else 0
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val layoutRes = if (viewType == 1) R.layout.item_app_compact else R.layout.item_app
        val view = LayoutInflater.from(parent.context).inflate(layoutRes, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.name.text = app.label
        holder.icon.setImageDrawable(app.icon)

        val isMoving = (movingPosition == position)

        if (isMoving) {
            holder.container.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.bg_app_item_moving)
            holder.container.scaleX = 1.15f
            holder.container.scaleY = 1.15f
            holder.container.translationZ = 12f
        } else {
            holder.container.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.bg_app_item)
            holder.container.scaleX = 1.0f
            holder.container.scaleY = 1.0f
            holder.container.translationZ = 0f
        }

        when {
            isHideEditMode -> {
                val isHidden = globallyHiddenPackages.contains(app.packageName)
                if (isHidden) {
                    holder.hiddenBadge.visibility = View.VISIBLE
                    holder.icon.colorFilter = grayscaleFilter
                    holder.icon.alpha = 0.40f
                    holder.name.alpha = 0.50f
                    holder.container.alpha = 0.65f
                } else {
                    holder.hiddenBadge.visibility = View.GONE
                    holder.icon.colorFilter = null
                    holder.icon.alpha = 1.0f
                    holder.name.alpha = 1.0f
                    holder.container.alpha = 1.0f
                }
            }
            isFavEditMode -> {
                holder.hiddenBadge.visibility = View.GONE
                val isFavorite = !hiddenPackages.contains(app.packageName)
                if (isFavorite) {
                    holder.icon.colorFilter = null
                    holder.icon.alpha = 1.0f
                    holder.name.alpha = 1.0f
                    holder.container.alpha = 1.0f
                } else {
                    holder.icon.colorFilter = grayscaleFilter
                    holder.icon.alpha = 0.35f
                    holder.name.alpha = 0.45f
                    holder.container.alpha = 0.60f
                }
            }
            else -> {
                holder.hiddenBadge.visibility = View.GONE
                holder.icon.colorFilter = null
                holder.icon.alpha = 1.0f
                holder.name.alpha = 1.0f
                holder.container.alpha = 1.0f
            }
        }

        holder.container.setOnFocusChangeListener { v, hasFocus ->
            if (movingPosition != null) {
                return@setOnFocusChangeListener
            }
            if (hasFocus) {
                val scale = if (isCompactMode) 1.12f else 1.10f
                v.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .translationZ(8f)
                    .setDuration(140)
                    .start()
            } else {
                v.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .translationZ(0f)
                    .setDuration(140)
                    .start()
            }
        }

        // Dynamically resolve app from bindingAdapterPosition to prevent stale closures after cards move
        holder.container.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION && pos in apps.indices) {
                onAppClick(apps[pos], pos)
            }
        }

        holder.container.setOnLongClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION && pos in apps.indices) {
                onAppLongClick(apps[pos], pos)
            }
            true
        }
    }

    override fun getItemCount(): Int = apps.size
}

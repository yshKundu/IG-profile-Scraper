package com.example.scraper

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.scraper.databinding.ItemPostBinding

class postsAdapter(private val onItemClick: (items) -> Unit) :
    ListAdapter<items, postsAdapter.postViewHolder>(PostDiffCallback) {

    class postViewHolder(val view: ItemPostBinding) : RecyclerView.ViewHolder(view.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): postViewHolder {
        val view = ItemPostBinding.inflate(
            LayoutInflater.from(parent.context),
            parent, false
        )
        return postViewHolder(view)
    }

    override fun onBindViewHolder(holder: postViewHolder, position: Int) {
        val currentItem = getItem(position)
        val firstMedia = currentItem.media?.firstOrNull()
        val thumbnailUrl = firstMedia?.thumbnailUrl?.ifBlank { firstMedia.url }
            ?: firstMedia?.url
            ?: ""

        holder.itemView.setOnClickListener {
            onItemClick(currentItem)
        }

        Glide.with(holder.itemView.context)
            .load(thumbnailUrl)
            .placeholder(R.drawable.ic_spy_hat_glasses)
            .error(R.drawable.ic_spy_hat_glasses)
            .into(holder.view.imgPostGridThumbnail)

        val displayMetric = currentItem.likeCount ?: currentItem.playCount
        holder.view.tvPostLikes.text = if (displayMetric != null && displayMetric > 0) {
            formatCount(displayMetric)
        } else {
            " "
        }

        holder.view.imgPostTypeBadge.apply {
            when (currentItem.type?.lowercase()) {
                "video" -> {
                    visibility = View.VISIBLE
                    setImageResource(R.drawable.ic_play)
                }
                "image", "carousel" -> {
                    visibility = View.VISIBLE
                    setImageResource(R.drawable.ic_carousel)
                }
                else -> {
                    visibility = View.GONE
                }
            }
        }
    }

    private fun formatCount(count: Int?): String {
        if (count == null || count <= 0) return "0"
        return when {
            count >= 1_000_000_000 -> String.format(java.util.Locale.US, "%.1fB", count / 1_000_000_000.0).replace(".0B", "B")
            count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
            count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1000.0).replace(".0K", "K")
            else -> count.toString()
        }
    }

    private object PostDiffCallback : DiffUtil.ItemCallback<items>() {
        override fun areItemsTheSame(oldItem: items, newItem: items): Boolean {
            return if (!oldItem.id.isNullOrBlank() && !newItem.id.isNullOrBlank()) {
                oldItem.id == newItem.id
            } else {
                oldItem == newItem
            }
        }

        override fun areContentsTheSame(oldItem: items, newItem: items): Boolean {
            return oldItem == newItem
        }
    }
}
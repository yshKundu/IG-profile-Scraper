package com.example.scraper

import android.content.Context
import android.os.Environment
import android.widget.Toast
import androidx.core.net.toUri
import android.app.DownloadManager

object MediaDownloader {
    fun download(
        context : Context,
        url : String?,
        isVideo : Boolean,
        username : String?){

        if (url.isNullOrBlank()){
            Toast.makeText(context, "Media Url is not valid", Toast.LENGTH_SHORT).show()
            return
        }

        val uri = url.trim().toUri()
        if (uri.scheme != "http" && uri.scheme != "https") {
            Toast.makeText(context, "Media URL is not valid", Toast.LENGTH_SHORT).show()
            return
        }

        val cleanedUsername = username
            ?.trim()
            ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            ?.ifBlank { "instagram_user" }
            ?: "instagram_user"
        val mediaType = if (isVideo) ".mp4" else ".jpeg"
        val mime = if (isVideo) "video/mp4" else "image/jpeg"
        val location = Environment.DIRECTORY_DOWNLOADS
        val fileName = "SCRAPED_${cleanedUsername}_${System.currentTimeMillis()}$mediaType"

        try {
            val request = DownloadManager.Request(uri)
                .setTitle(fileName)
                .setMimeType(mime)
                .addRequestHeader("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                )
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
                .setDestinationInExternalPublicDir(location, "Scraped/$fileName")

            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.enqueue(request)
            Toast.makeText(context, "Downloading...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Download failed: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
        }
    }
}
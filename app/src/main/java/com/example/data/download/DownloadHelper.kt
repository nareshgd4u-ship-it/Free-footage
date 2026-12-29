package com.example.data.download

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Log

private const val TAG = "DownloadHelper"

sealed interface DownloadStartResult {
    data class Enqueued(val downloadId: Long, val filename: String) : DownloadStartResult
    data class Blocked(val reason: String) : DownloadStartResult
}

object DownloadHelper {
    fun enqueueDownload(
        context: Context,
        url: String,
        filename: String,
        mimeTitle: String
    ): DownloadStartResult {
        return try {
            val uri = Uri.parse(url)
            if (uri.scheme != "https" && uri.scheme != "http") {
                return DownloadStartResult.Blocked("অসমর্থিত ডাউনলোড লিংক।")
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return DownloadStartResult.Blocked("ফোনের Download Manager পাওয়া যায়নি।")

            val request = DownloadManager.Request(uri)
                .setTitle(mimeTitle)
                .setDescription(filename)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)

            val id = dm.enqueue(request)
            DownloadStartResult.Enqueued(id, filename)
        } catch (e: Exception) {
            Log.e(TAG, "Direct download failed for $filename", e)
            DownloadStartResult.Blocked(
                e.localizedMessage ?: "সিস্টেম সরাসরি ডাউনলোড করতে পারেনি।"
            )
        }
    }

    fun openUrlInBrowser(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open URL in browser: $url", e)
            false
        }
    }
}

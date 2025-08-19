package com.desarrollodroide.nextcloudapps.bookmarks

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.desarrollodroide.nextcloudapps.bookmarks.ui.QuickSaveBookmarkScreen
import com.desarrollodroide.nextcloudapps.designsystem.theme.NextcloudAppsTheme

class ShareReceiverActivity : ComponentActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val sharedUrl = extractUrlFromIntent(intent)
        val sharedTitle = extractTitleFromIntent(intent)
        
        if (sharedUrl == null) {
            // No valid URL found, close the activity
            finish()
            return
        }
        
        setContent {
            NextcloudAppsTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    QuickSaveBookmarkScreen(
                        initialUrl = sharedUrl,
                        initialTitle = sharedTitle,
                        onSaved = {
                            // Show success and close
                            finish()
                        },
                        onCancel = {
                            finish()
                        }
                    )
                }
            }
        }
    }
    
    private fun extractUrlFromIntent(intent: Intent): String? {
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    extractUrlFromText(sharedText)
                } else null
            }
            Intent.ACTION_VIEW -> {
                intent.data?.toString()
            }
            else -> null
        }
    }
    
    private fun extractTitleFromIntent(intent: Intent): String? {
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: 
                intent.getStringExtra(Intent.EXTRA_TITLE)
            }
            else -> null
        }
    }
    
    private fun extractUrlFromText(text: String?): String? {
        if (text == null) return null
        
        // Try to extract URL from text using regex
        val urlPattern = Regex(
            "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=]+)",
            RegexOption.IGNORE_CASE
        )
        
        val matchResult = urlPattern.find(text)
        return matchResult?.value ?: text.takeIf { it.startsWith("http") }
    }
}

package com.creuzerm.thermalbanner.icons

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.creuzerm.thermalbanner.icons.contract.IconPluginContract
import com.creuzerm.thermalbanner.icons.data.IndexedIcon
import com.creuzerm.thermalbanner.icons.ui.CompanionApp
import com.creuzerm.thermalbanner.icons.ui.CompanionViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: CompanionViewModel by viewModels()

    private val pickZipLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importZipPack(uri)
        }
    }

    private val pickModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalModel(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isPicker = intent?.action == IconPluginContract.ACTION_PICK_ICON && callingActivity != null
        viewModel.setPickerMode(isPicker)
        if (isPicker && savedInstanceState == null) {
            viewModel.seedPickerContext(intent?.getStringExtra(IconPluginContract.EXTRA_CONTEXT_TEXT))
        }

        setContent {
            CompanionApp(
                viewModel = viewModel,
                onPickZipPack = { pickZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed")) },
                onPickCustomModel = { pickModelLauncher.launch(arrayOf("*/*")) },
                onConfirmPickedIcon = { icon -> finishWithPickedIcon(icon) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isPicker = intent.action == IconPluginContract.ACTION_PICK_ICON && callingActivity != null
        viewModel.setPickerMode(isPicker)
        if (isPicker) {
            viewModel.seedPickerContext(intent.getStringExtra(IconPluginContract.EXTRA_CONTEXT_TEXT))
        }
    }

    private fun finishWithPickedIcon(icon: IndexedIcon) {
        val encodedId = Uri.encode(icon.iconId)
        val contentUri = Uri.parse("content://${IconPluginContract.AUTHORITY}/icon/$encodedId?format=svg")
        val recStyle = icon.cached?.aiRecommendedStyle ?: icon.defaultThermalHint
        val recInvert = icon.cached?.aiRecommendedInvert ?: false

        if (callingActivity != null) {
            val resultIntent = Intent().apply {
                data = contentUri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(IconPluginContract.EXTRA_ICON_ID, icon.iconId)
                putExtra(IconPluginContract.EXTRA_DISPLAY_NAME, icon.displayName)
                putExtra(IconPluginContract.EXTRA_SOURCE_LIBRARY, icon.libraryId)
                putExtra(IconPluginContract.EXTRA_AUTHOR, icon.author)
                putExtra(IconPluginContract.EXTRA_LICENSE, icon.licenseSpdx)
                putExtra(IconPluginContract.EXTRA_SOURCE_URL, icon.sourcePageUrl)
                putExtra(IconPluginContract.EXTRA_RECOMMENDED_INVERT, recInvert)
                putExtra(IconPluginContract.EXTRA_RECOMMENDED_STYLE, recStyle)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        } else {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/svg+xml"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, icon.displayName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share ${icon.displayName} Icon"))
        }
    }
}

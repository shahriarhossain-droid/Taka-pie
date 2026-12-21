package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class AndroidFileBridge(
    private val activity: MainActivity,
    private val webView: WebView
) {
    private val chunkBuffer = ByteArrayOutputStream()

    @JavascriptInterface
    fun begin() {
        synchronized(chunkBuffer) {
            chunkBuffer.reset()
        }
    }

    @JavascriptInterface
    fun chunk(base64String: String) {
        try {
            val bytes = Base64.decode(base64String, Base64.DEFAULT)
            synchronized(chunkBuffer) {
                chunkBuffer.write(bytes)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @JavascriptInterface
    fun finish(fileName: String, mimeType: String, mode: String) {
        val bytes = synchronized(chunkBuffer) {
            chunkBuffer.toByteArray()
        }
        activity.runOnUiThread {
            activity.saveFileWithDocumentTree(fileName, mimeType, mode, bytes)
        }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingFileBytes: ByteArray? = null
    private var pendingFileName: String = ""
    private var pendingMimeType: String = ""
    private var pendingMode: String = "download"

    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null && pendingFileBytes != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                var success = false
                var error = false
                try {
                    contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(pendingFileBytes!!)
                        outputStream.flush()
                    }
                    success = true
                } catch (e: Exception) {
                    e.printStackTrace()
                    error = true
                }

                withContext(Dispatchers.Main) {
                    if (success) {
                        when (pendingMode) {
                            "share" -> shareSavedFile(uri, pendingMimeType)
                            "open" -> openSavedFile(uri, pendingMimeType)
                        }
                        webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(true, false);", null)
                    } else {
                        webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, true);", null)
                    }
                    pendingFileBytes = null
                }
            }
        } else {
            webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, false);", null)
            pendingFileBytes = null
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                fileUploadCallback?.onReceiveValue(arrayOf(uri))
            } else {
                fileUploadCallback?.onReceiveValue(null)
            }
        } else {
            fileUploadCallback?.onReceiveValue(null)
        }
        fileUploadCallback = null
    }

    fun saveFileWithDocumentTree(fileName: String, mimeType: String, mode: String, bytes: ByteArray) {
        pendingFileBytes = bytes
        pendingFileName = fileName
        pendingMimeType = mimeType
        pendingMode = mode
        try {
            createDocumentLauncher.launch(fileName)
        } catch (e: Exception) {
            e.printStackTrace()
            webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, true);", null)
            pendingFileBytes = null
        }
    }

    private fun shareSavedFile(uri: Uri, mimeType: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share File"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun openSavedFile(uri: Uri, mimeType: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    try {
                        val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "*/*"
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        filePickerLauncher.launch(intent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        fileUploadCallback?.onReceiveValue(null)
                        fileUploadCallback = null
                        return false
                    }
                    return true
                }
            }

            addJavascriptInterface(AndroidFileBridge(this@MainActivity, this), "AndroidFile")
            loadUrl("file:///android_asset/index.html")
        }

        setContentView(webView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("(function(){ return window.modalStack && window.modalStack.length > 0; })()") { result ->
                    if (result == "true") {
                        webView.evaluateJavascript("popModal()", null)
                    } else {
                        if (webView.canGoBack()) {
                            webView.goBack()
                        } else {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
        })
    }
}

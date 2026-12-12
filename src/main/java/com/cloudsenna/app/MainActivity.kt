package com.cloudsenna.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private val site = "https://starlit-horse-0f7629.netlify.app"
    private lateinit var web: WebView
    private var pick: ValueCallback<Array<Uri>>? = null
    private var pending: ByteArray? = null

    private val chooser = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pick?.onReceiveValue(if (uri == null) null else arrayOf(uri))
        pick = null
    }

    private val saver = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val data = pending
        if (uri != null && data != null) contentResolver.openOutputStream(uri)?.use { it.write(data) }
        pending = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.addJavascriptInterface(Bridge(), "Android")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame || request.url.host == Uri.parse(site).host) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(
                    """
                    window.download = async (h, n) => {
                        const b = await (await fetch(h)).blob();
                        const r = new FileReader();
                        r.onload = () => Android.save(n, r.result.split(',')[1] || '');
                        r.readAsDataURL(b);
                    };
                    var g = document.getElementById('google');
                    if (g) g.hidden = true;
                    """.trimIndent(), null
                )
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                pick?.onReceiveValue(null)
                pick = callback
                chooser.launch("*/*")
                return true
            }
        }

        onBackPressedDispatcher.addCallback(this) {
            if (web.canGoBack()) web.goBack() else finish()
        }
        web.loadUrl(site)
    }

    inner class Bridge {
        @JavascriptInterface
        fun save(name: String, base64: String) {
            runOnUiThread {
                pending = Base64.decode(base64, Base64.DEFAULT)
                saver.launch(name)
            }
        }
    }
}

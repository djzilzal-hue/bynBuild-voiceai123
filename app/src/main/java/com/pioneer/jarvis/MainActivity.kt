package com.pioneer.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.ActivityCompat
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var web: WebView
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = false
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Jarvis")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class Bridge {
        @JavascriptInterface fun startListening() {
            runOnUiThread {
                if (ActivityCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this@MainActivity,
                        arrayOf(Manifest.permission.RECORD_AUDIO), 41)
                    return@runOnUiThread
                }
                if (!SpeechRecognizer.isRecognitionAvailable(this@MainActivity)) {
                    sendToPage("onJarvisError", "خدمة التعرف على الصوت غير متاحة على هذا الجهاز")
                    return@runOnUiThread
                }
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(this@MainActivity)
                recognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { sendToPage("onJarvisStatus", "استمع إليك الآن...") }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { sendToPage("onJarvisStatus", "جارٍ فهم الأمر...") }
                    override fun onError(error: Int) { sendToPage("onJarvisError", "لم أتمكن من سماع الأمر. حاول مرة أخرى.") }
                    override fun onResults(results: Bundle?) {
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        sendToPage("onJarvisSpeech", text)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث إلى JARVIS")
                }
                recognizer?.startListening(intent)
            }
        }

        @JavascriptInterface fun speak(text: String) {
            runOnUiThread { tts?.speak(text.take(500), TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply") }
        }

        @JavascriptInterface fun execute(command: String) {
            runOnUiThread { handleCommand(command) }
        }
    }

    private fun handleCommand(raw: String) {
        val c = raw.lowercase(Locale("ar", "EG"))
        val result = when {
            c.contains("واتساب") -> launchPackage("com.whatsapp", "واتساب")
            c.contains("يوتيوب") -> launchPackage("com.google.android.youtube", "يوتيوب")
            c.contains("الكاميرا") -> openIntent(Intent("android.media.action.IMAGE_CAPTURE"), "الكاميرا")
            c.contains("الإعدادات") || c.contains("الاعدادات") -> openIntent(Intent(android.provider.Settings.ACTION_SETTINGS), "الإعدادات")
            c.contains("الواي فاي") || c.contains("wifi") -> openIntent(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS), "إعدادات الواي فاي")
            c.contains("البلوتوث") -> openIntent(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS), "إعدادات البلوتوث")
            c.contains("الرئيسية") -> { val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME); startActivity(i); "تم الرجوع للشاشة الرئيسية" }
            else -> "فهمت طلبك: $raw. هذا الأمر غير مضاف في النسخة الأولية."
        }
        sendToPage("onJarvisResult", result)
        tts?.speak(result, TextToSpeech.QUEUE_FLUSH, null, "jarvis_result")
    }

    private fun launchPackage(pkg: String, label: String): String {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        return if (i != null) { startActivity(i); "تم فتح $label" } else "التطبيق غير مثبت أو لا يمكن الوصول إليه"
    }
    private fun openIntent(i: Intent, label: String): String =
        try { startActivity(i); "تم فتح $label" } catch (_: Exception) { "تعذر فتح $label" }

    private fun sendToPage(fn: String, value: String) {
        val safe = org.json.JSONObject.quote(value)
        web.post { web.evaluateJavascript("window.$fn && window.$fn($safe)", null) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("ar")
    }
    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        web.destroy()
        super.onDestroy()
    }
}

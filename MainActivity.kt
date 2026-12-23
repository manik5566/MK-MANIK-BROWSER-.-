package com.mkvip.manikbrowser

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.mkvip.manikbrowser.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var webViews: List<WebView>
    private lateinit var containers: List<LinearLayout>
    private lateinit var slotColors: List<Int>

    private var activeIndex = 0
    private var isMaximized = false
    private var micMuted = false
    private val mainHandler = Handler(Looper.getMainLooper())

    // Opens directly on the Messenger login page so Google Play banners don't block the box
    private val defaultLoginUrl = "https://www.messenger.com/login/"
    private val messengerHomeUrl = "https://www.messenger.com/"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioOk = results[Manifest.permission.RECORD_AUDIO] == true
        if (!audioOk) {
            Toast.makeText(
                this,
                "Microphone permission is required for audio calls.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Prevent status bar & bottom navigation bar from ever cutting off the call buttons
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            insets
        }

        webViews = listOf(
            binding.webView1,
            binding.webView2,
            binding.webView3,
            binding.webView4
        )
        containers = listOf(
            binding.slotContainer1,
            binding.slotContainer2,
            binding.slotContainer3,
            binding.slotContainer4
        )
        slotColors = listOf(
            ContextCompat.getColor(this, R.color.slot_1_gold),
            ContextCompat.getColor(this, R.color.slot_2_coral),
            ContextCompat.getColor(this, R.color.slot_3_jade),
            ContextCompat.getColor(this, R.color.slot_4_indigo)
        )

        requestCallPermissions()
        configureAudioForCalls()
        setupWebViews()
        setupControls()
        updateActiveUi()
    }

    private fun configureAudioForCalls() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = true
            audioManager.isMicrophoneMute = false
        } catch (_: Throwable) {
            // Audio routing may vary by OEM
        }
    }

    private fun requestCallPermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.MODIFY_AUDIO_SETTINGS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.MODIFY_AUDIO_SETTINGS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebViews() {
        val multiProfileSupported = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if (!multiProfileSupported) {
            Toast.makeText(
                this,
                "Update Android System WebView to keep 4 separate Messenger logins.",
                Toast.LENGTH_LONG
            ).show()
        }

        webViews.forEachIndexed { index, webView ->
            val profileName = "mk_vip_slot_${index + 1}"

            if (multiProfileSupported) {
                try {
                    val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
                    WebViewCompat.setProfile(webView, profile.name)
                    profile.cookieManager.setAcceptCookie(true)
                    profile.cookieManager.setAcceptThirdPartyCookies(webView, true)
                } catch (_: Throwable) {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
                }
            } else {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
            }

            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                textZoom = 82
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = false
                userAgentString =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
            }

            webView.setInitialScale(60)

            webView.setOnTouchListener { _, _ ->
                if (activeIndex != index) {
                    activeIndex = index
                    updateActiveUi()
                }
                false
            }

            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val scheme = request.url.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView, url: String) {
                    // Fit Messenger login screen neatly inside small 2x2 panes & hide promo banners
                    injectCompactLayoutHelper(view)
                    if (index == activeIndex) {
                        val host = Uri.parse(url).host?.removePrefix("www.") ?: url
                        binding.activeSubtitle.text = "Slot ${index + 1} · $host"
                    }
                }
            }

            webView.webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    val origin = request.origin ?: return request.deny()
                    val isHttps = origin.scheme.equals("https", ignoreCase = true)
                    val allowedResources = request.resources.filter {
                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    }.toTypedArray()

                    if (isHttps && allowedResources.isNotEmpty()) {
                        runOnUiThread { request.grant(allowedResources) }
                    } else {
                        runOnUiThread { request.deny() }
                    }
                }
            }

            webView.loadUrl(defaultLoginUrl)
        }
    }

    private fun injectCompactLayoutHelper(webView: WebView) {
        val cssJs = """
            (function() {
              if (document.getElementById('mk-vip-fit')) return;
              var style = document.createElement('style');
              style.id = 'mk-vip-fit';
              style.textContent =
                'a[href*="play.google.com"], a[href*="apps.apple.com"], [data-testid="app_banner"] { display: none !important; }' +
                'input[name="email"], input[name="pass"], input[type="email"], input[type="password"] { font-size: 16px !important; padding: 10px !important; min-height: 40px !important; }' +
                'button[name="login"], button[type="submit"] { min-height: 40px !important; font-size: 15px !important; }';
              (document.head || document.documentElement).appendChild(style);
            })();
        """.trimIndent()
        webView.evaluateJavascript(cssJs, null)
    }

    private fun setupControls() {
        binding.tabSlot1.setOnClickListener { selectSlot(0) }
        binding.tabSlot2.setOnClickListener { selectSlot(1) }
        binding.tabSlot3.setOnClickListener { selectSlot(2) }
        binding.tabSlot4.setOnClickListener { selectSlot(3) }

        // Per-slot Login & Reload controls
        listOf(binding.btnLogin1, binding.btnLogin2, binding.btnLogin3, binding.btnLogin4)
            .forEachIndexed { idx, btn ->
                btn.setOnClickListener {
                    selectSlot(idx)
                    webViews[idx].loadUrl(defaultLoginUrl)
                }
            }

        listOf(binding.btnReload1, binding.btnReload2, binding.btnReload3, binding.btnReload4)
            .forEachIndexed { idx, btn ->
                btn.setOnClickListener {
                    selectSlot(idx)
                    webViews[idx].reload()
                }
            }

        binding.btnSwitch.setOnClickListener {
            selectSlot((activeIndex + 1) % webViews.size)
        }

        binding.btnBack.setOnClickListener {
            val wv = webViews[activeIndex]
            if (wv.canGoBack()) wv.goBack()
        }

        binding.btnReload.setOnClickListener {
            webViews[activeIndex].reload()
        }

        binding.btnToggleGrid.setOnClickListener {
            isMaximized = !isMaximized
            applyGridMode()
        }

        binding.urlHeaderTrigger.setOnClickListener {
            showUrlDialog()
        }

        // Instant 1-second ALL CALL join across ALL 4 slots simultaneously
        binding.btnAllCall.setOnClickListener {
            triggerAllCallInOneSecond()
        }

        binding.btnPickUp.setOnClickListener {
            unmuteForCall()
            triggerCallAction(webViews[activeIndex], "pickup")
        }

        binding.btnEndActive.setOnClickListener {
            triggerCallAction(webViews[activeIndex], "end")
        }

        binding.btnEndAll.setOnClickListener {
            webViews.forEach { wv -> triggerCallAction(wv, "end") }
            Toast.makeText(this, "Ended calls on all 4 slots", Toast.LENGTH_SHORT).show()
        }

        binding.btnMic.setOnClickListener {
            toggleMicrophone()
        }
    }

    private fun triggerAllCallInOneSecond() {
        unmuteForCall()
        // Pulse 1: instant parallel join on all 4 WebViews (0ms)
        webViews.forEach { wv -> triggerCallAction(wv, "pickup") }

        // Pulse 2: quick follow-up (350ms) for confirmation dialogs like "Join" after "Answer"
        mainHandler.postDelayed({
            webViews.forEach { wv -> triggerCallAction(wv, "pickup") }
        }, 350L)

        // Pulse 3: final catch within 1 second (800ms)
        mainHandler.postDelayed({
            webViews.forEach { wv -> triggerCallAction(wv, "pickup") }
        }, 800L)

        Toast.makeText(this, "All Call triggered on all 4 accounts!", Toast.LENGTH_SHORT).show()
    }

    private fun unmuteForCall() {
        micMuted = false
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            binding.btnMic.text = "Mic ON"
        } catch (_: Throwable) {
        }
    }

    private fun selectSlot(index: Int) {
        activeIndex = index
        updateActiveUi()
        if (isMaximized) applyGridMode()
    }

    private fun applyGridMode() {
        if (isMaximized) {
            binding.rowTop.visibility = if (activeIndex < 2) View.VISIBLE else View.GONE
            binding.rowBottom.visibility = if (activeIndex >= 2) View.VISIBLE else View.GONE
            containers.forEachIndexed { i, container ->
                container.visibility = if (i == activeIndex) View.VISIBLE else View.GONE
            }
        } else {
            binding.rowTop.visibility = View.VISIBLE
            binding.rowBottom.visibility = View.VISIBLE
            containers.forEach { it.visibility = View.VISIBLE }
        }
    }

    private fun updateActiveUi() {
        val borderColor = ContextCompat.getColor(this, R.color.obsidian_border)
        containers.forEachIndexed { i, container ->
            container.setBackgroundColor(if (i == activeIndex) slotColors[i] else borderColor)
        }
        val currentUrl = webViews[activeIndex].url ?: messengerHomeUrl
        val host = Uri.parse(currentUrl).host?.removePrefix("www.") ?: "messenger.com"
        binding.activeSubtitle.text = "Slot ${activeIndex + 1} · $host"
        binding.btnEndActive.text = "End #${activeIndex + 1}"
    }

    private fun showUrlDialog() {
        val input = EditText(this).apply {
            setText(webViews[activeIndex].url ?: defaultLoginUrl)
            hint = "https://www.messenger.com/login/"
        }
        AlertDialog.Builder(this)
            .setTitle("Open URL in Slot #${activeIndex + 1}")
            .setView(input)
            .setPositiveButton("Open") { _, _ ->
                val raw = input.text.toString().trim()
                if (raw.isEmpty()) return@setPositiveButton
                val normalized = if (raw.startsWith("http://") || raw.startsWith("https://")) {
                    raw
                } else {
                    "https://$raw"
                }
                val parsed = Uri.parse(normalized)
                if (parsed.scheme == "http" || parsed.scheme == "https") {
                    webViews[activeIndex].loadUrl(normalized)
                }
            }
            .setNeutralButton("Login Page") { _, _ ->
                webViews[activeIndex].loadUrl(defaultLoginUrl)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun triggerCallAction(webView: WebView, action: String) {
        val script = if (action == "pickup") {
            """
            (function() {
              var labels = ['answer', 'accept', 'join call', 'join', 'pick up', 'start a voice call', 'audio call'];
              var btns = Array.from(document.querySelectorAll('button, [role="button"], a[role="button"]'));
              var target = btns.find(function(b) {
                if (b.disabled || b.offsetParent === null) return false;
                var t = ((b.getAttribute('aria-label') || '') + ' ' + (b.title || '') + ' ' + (b.innerText || '')).toLowerCase();
                return labels.some(function(l) { return t.indexOf(l) !== -1; });
              });
              if (target) {
                target.click();
                return 'clicked';
              }
              return 'none';
            })();
            """.trimIndent()
        } else {
            """
            (function() {
              var labels = ['leave call', 'end call', 'hang up', 'decline', 'leave'];
              var btns = Array.from(document.querySelectorAll('button, [role="button"], a[role="button"]'));
              var target = btns.find(function(b) {
                if (b.disabled || b.offsetParent === null) return false;
                var t = ((b.getAttribute('aria-label') || '') + ' ' + (b.title || '') + ' ' + (b.innerText || '')).toLowerCase();
                return labels.some(function(l) { return t.indexOf(l) !== -1; });
              });
              if (target) {
                target.click();
                return 'clicked';
              }
              return 'none';
            })();
            """.trimIndent()
        }
        webView.evaluateJavascript(script, null)
    }

    private fun toggleMicrophone() {
        micMuted = !micMuted
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isMicrophoneMute = micMuted
        binding.btnMic.text = if (micMuted) "Muted" else "Mic ON"
        Toast.makeText(
            this,
            if (micMuted) "Microphone muted" else "Microphone active",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        webViews.forEach { it.destroy() }
        super.onDestroy()
    }
}

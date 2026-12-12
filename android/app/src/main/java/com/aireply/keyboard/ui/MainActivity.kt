package com.aireply.keyboard.ui

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.aireply.keyboard.R
import com.aireply.keyboard.data.AiReplyApiClient
import com.aireply.keyboard.data.LocalChatStore
import com.aireply.keyboard.data.PrefsManager
import com.aireply.keyboard.service.ChatNotificationListenerService
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: PrefsManager
    private lateinit var chatStore: LocalChatStore
    private lateinit var apiClient: AiReplyApiClient

    private lateinit var txtPermissionStatus: TextView
    private lateinit var txtLearningProgress: TextView
    private lateinit var switchLearningMode: SwitchMaterial
    private lateinit var switchAutoReply: SwitchMaterial
    private lateinit var editBackendUrl: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        chatStore = LocalChatStore(this)
        apiClient = AiReplyApiClient(prefs)

        txtPermissionStatus = findViewById(R.id.txtPermissionStatus)
        txtLearningProgress = findViewById(R.id.txtLearningProgress)
        switchLearningMode = findViewById(R.id.switchLearningMode)
        switchAutoReply = findViewById(R.id.switchAutoReply)
        editBackendUrl = findViewById(R.id.editBackendUrl)

        findViewById<Button>(R.id.btnOpenInstagramNotif).setOnClickListener {
            openInstagramNotificationSettings()
        }

        findViewById<Button>(R.id.btnEnableKeyboard).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<Button>(R.id.btnSelectKeyboard).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<Button>(R.id.btnNotificationAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        switchLearningMode.isChecked = prefs.learningModeEnabled
        switchLearningMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.learningModeEnabled = isChecked
        }

        switchAutoReply.isChecked = prefs.autoReplyEnabled
        switchAutoReply.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoReplyEnabled = isChecked
        }

        findViewById<Button>(R.id.btnBuildProfile).setOnClickListener {
            val pairs = chatStore.getRecentPairs(limit = 50)
            if (pairs.size < 3) {
                Toast.makeText(this, "Chat with at least 3 replies first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            scope.launch {
                val profile = apiClient.generateStyleProfile(pairs)
                if (profile != null) {
                    prefs.styleProfile = profile
                    Toast.makeText(this@MainActivity, "Style profile updated!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Could not reach backend server.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        findViewById<Button>(R.id.btnWipeData).setOnClickListener {
            chatStore.wipeAll()
            refreshStatus()
            Toast.makeText(this, "All local learned data wiped.", Toast.LENGTH_SHORT).show()
        }

        editBackendUrl.setText(prefs.backendUrl)
        findViewById<Button>(R.id.btnSaveBackend).setOnClickListener {
            prefs.backendUrl = editBackendUrl.text.toString()
            Toast.makeText(this, "Server URL saved.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val notifEnabled = isNotificationListenerEnabled()
        val igInstalled = isInstagramInstalled()
        txtPermissionStatus.text = buildString {
            append("• Notification Listener: ${if (notifEnabled) "✅ Enabled" else "❌ Not Enabled"}\n")
            append("• Instagram App: ${if (igInstalled) "✅ Installed" else "⚠️ Not Found"}")
        }

        val count = chatStore.getPairCount()
        val day = chatStore.getLearningDay()
        val ready = chatStore.isTrainingReady()
        txtLearningProgress.text = if (ready) {
            "✅ Ready! $count pairs learned locally (Day $day/3)."
        } else {
            "🧠 Learning Day $day/3 • $count/50 chat pairs captured locally."
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val cn = ComponentName(this, ChatNotificationListenerService::class.java)
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(cn.flattenToString())
    }

    private fun isInstagramInstalled(): Boolean {
        return try {
            packageManager.getPackageInfo("com.instagram.android", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun openInstagramNotificationSettings() {
        if (!isInstagramInstalled()) {
            Toast.makeText(
                this,
                "Instagram is not installed on this device yet.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, "com.instagram.android")
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}

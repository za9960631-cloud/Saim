package com.example.data

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.domain.InstalledAppInfo
import com.example.domain.ToolResult

class DeviceActionExecutor(private val context: Context) {

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun hasSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    fun getInstalledLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: SecurityException) {
            return emptyList()
        }

        return matches
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val title = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                InstalledAppInfo(label = title, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun openApp(appName: String): ToolResult {
        val query = appName.trim()
        if (query.isEmpty()) {
            return ToolResult.Error("Tell me which app you want to open.")
        }

        val key = query.lowercase()
        if (key == "settings" || key == "phone settings") {
            return launchIntentSafely(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                displayName = "Settings",
                packageName = "android.settings",
                requestedName = query
            )
        }

        val match = matchApp(key, getInstalledLaunchableApps())
            ?: return ToolResult.AppNotInstalled(query)

        val launch = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return ToolResult.AppNotInstalled(query)

        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntentSafely(
            intent = launch,
            displayName = match.label,
            packageName = match.packageName,
            requestedName = query
        )
    }

    fun sendSms(phoneNumber: String, message: String, userConfirmed: Boolean): ToolResult {
        val number = phoneNumber.trim()
        val body = message.trim()

        if (number.isEmpty() || body.isEmpty()) {
            return ToolResult.Error("I need both a phone number and a message to send an SMS.")
        }
        if (!userConfirmed) {
            return ToolResult.ConfirmationRequired(phoneNumber = number, message = body)
        }
        if (!hasSmsPermission()) {
            return ToolResult.PermissionDenied(
                permissionName = Manifest.permission.SEND_SMS,
                humanReason = "SMS permission is turned off, so I couldn't send it directly."
            )
        }

        return try {
            val manager = resolveSmsManager()
                ?: return ToolResult.Error("SMS isn't available on this device.")
            val segments = manager.divideMessage(body)
            if (segments.size > 1) {
                manager.sendMultipartTextMessage(number, null, segments, null, null)
            } else {
                manager.sendTextMessage(number, null, body, null, null)
            }
            ToolResult.SmsSent(phoneNumber = number, message = body)
        } catch (_: SecurityException) {
            ToolResult.PermissionDenied(
                permissionName = Manifest.permission.SEND_SMS,
                humanReason = "Android blocked SMS access. You can grant it or open Messages instead."
            )
        } catch (err: Exception) {
            ToolResult.Error(err.localizedMessage ?: "I couldn't send that text right now.")
        }
    }

    fun openInMessagesApp(phoneNumber: String, message: String): ToolResult {
        val uri = Uri.parse("smsto:${Uri.encode(phoneNumber.trim())}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", message.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            displayName = "Messages",
            packageName = "smsto",
            requestedName = "Messages"
        )
    }

    private fun resolveSmsManager(): SmsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

    private fun launchIntentSafely(
        intent: Intent,
        displayName: String,
        packageName: String,
        requestedName: String
    ): ToolResult = try {
        context.startActivity(intent)
        ToolResult.AppOpened(displayName = displayName, packageName = packageName)
    } catch (_: ActivityNotFoundException) {
        ToolResult.AppNotInstalled(requestedName)
    } catch (_: SecurityException) {
        ToolResult.PermissionDenied(
            permissionName = "Launch $displayName",
            humanReason = "Permission was denied when trying to open $displayName."
        )
    } catch (err: Exception) {
        ToolResult.Error(err.localizedMessage ?: "Couldn't open $displayName.")
    }

    private fun matchApp(queryLower: String, apps: List<InstalledAppInfo>): InstalledAppInfo? {
        if (apps.isEmpty()) return null
        apps.firstOrNull { it.label.lowercase() == queryLower }?.let { return it }

        val hints = synonymLookup[queryLower].orEmpty()
        hints.forEach { hint ->
            apps.firstOrNull {
                it.label.lowercase() == hint || it.label.lowercase().contains(hint)
            }?.let { return it }
        }

        apps.firstOrNull { it.label.lowercase().startsWith(queryLower) }?.let { return it }
        apps.firstOrNull { it.label.lowercase().contains(queryLower) }?.let { return it }
        if (queryLower.length >= 3) {
            apps.firstOrNull {
                it.packageName.lowercase().split('.').contains(queryLower)
            }?.let { return it }
        }
        return null
    }

    private val synonymLookup = mapOf(
        "browser" to listOf("chrome", "firefox", "edge", "brave", "browser"),
        "mail" to listOf("gmail", "outlook", "email", "mail"),
        "sms" to listOf("messages", "messaging"),
        "texts" to listOf("messages", "messaging"),
        "photos" to listOf("photos", "gallery"),
        "alarm" to listOf("clock"),
        "music" to listOf("spotify", "music")
    )
}

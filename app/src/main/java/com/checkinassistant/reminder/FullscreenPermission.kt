package com.checkinassistant.reminder

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.checkinassistant.PermissionsActivity
import com.checkinassistant.data.DiagnosticRecordLogger
import com.checkinassistant.domain.FullscreenPromptRules
import com.checkinassistant.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * v2.2.31：「全屏提醒」（USE_FULL_SCREEN_INTENT，Android 14+）被关时主动提醒。
 * 打开 App 时弹对话框；App 更新后（MY_PACKAGE_REPLACED）发一条普通通知。
 * ColorOS 的「锁屏显示」App 读不到，只给说明。
 */
internal object FullscreenPermission {
    private const val PREFS = "permission_prompts"
    private const val KEY_SNOOZED_CODE = "fullscreen_snoozed_version_code"
    private const val CHANNEL_ID = "permission_notice_v1"
    private const val NOTIFICATION_ID = 7402

    const val LOCKSCREEN_GUIDE =
        "设置 → 隐私 → 权限管理 → 权限 → 锁屏显示 → 别错过站，选「允许」。" +
            "App 更新后可能显示「允许」但实际不生效，这时先切「不允许」再切回「允许」。"

    /** Android 14 以下没有这个开关，一律当已开启。 */
    fun granted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() != false

    fun settingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
        else appDetailsIntent(context)

    private fun appDetailsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** MainActivity.onResume 调用。弹了就返回对话框，没弹返回 null。 */
    fun maybePrompt(activity: AppCompatActivity): AlertDialog? {
        val granted = granted(activity)
        if (granted) { cancelNotice(activity); return null }
        val current = AppUpdater.currentVersionCode(activity)
        val snoozed = prefs(activity).getLong(KEY_SNOOZED_CODE, 0L)
        if (!FullscreenPromptRules.shouldPrompt(granted, snoozed, current)) return null
        if (activity.isFinishing || activity.isDestroyed) return null
        val app = activity.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            DiagnosticRecordLogger.geofence(app, "FULLSCREEN_PERMISSION_OFF：打开 App 时发现全屏提醒被关闭，已弹提醒（versionCode=$current）")
        }
        val colorOs = FullscreenPromptRules.isColorOs(Build.MANUFACTURER, Build.BRAND)
        val message = "到站时不会弹出全屏提醒，只会出一条普通通知，容易错过。App 更新后系统可能自动把它关掉，请重新打开。" +
            if (colorOs) "\n\n另外，OPPO / 一加手机还需要打开「锁屏显示」：$LOCKSCREEN_GUIDE" else ""
        return AlertDialog.Builder(activity)
            .setTitle("全屏提醒被关闭了")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("去打开") { _, _ ->
                runCatching { activity.startActivity(settingsIntent(activity)) }
                    .onFailure { runCatching { activity.startActivity(appDetailsIntent(activity)) } }
            }
            .setNegativeButton("以后再说") { _, _ ->
                prefs(activity).edit().putLong(KEY_SNOOZED_CODE, current).apply()
            }
            .show()
    }

    /** BootReceiver 收到 MY_PACKAGE_REPLACED 时调用：没开就发一条普通通知，点了进权限页。 */
    suspend fun notifyIfOffAfterUpdate(context: Context) {
        val app = context.applicationContext
        if (granted(app)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            DiagnosticRecordLogger.geofence(app, "FULLSCREEN_PERMISSION_OFF：App 更新后全屏提醒被关闭；没有通知权限，未发通知")
            return
        }
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "权限提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "到站提醒需要的权限被关闭时提醒"
            }
        )
        val open = PendingIntent.getActivity(
            app, NOTIFICATION_ID,
            Intent(app, PermissionsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle("别错过站：全屏提醒被关闭了")
                .setContentText("点此打开，否则到站时只有普通通知，容易错过。")
                .setStyle(NotificationCompat.BigTextStyle().bigText("App 更新后系统把「全屏提醒」关掉了，到站时只会出普通通知，容易错过。点此打开权限页重新开启。"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
        DiagnosticRecordLogger.geofence(app, "FULLSCREEN_PERMISSION_OFF：App 更新后全屏提醒被关闭，已发通知")
    }

    private fun cancelNotice(context: Context) {
        runCatching { context.applicationContext.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }
}

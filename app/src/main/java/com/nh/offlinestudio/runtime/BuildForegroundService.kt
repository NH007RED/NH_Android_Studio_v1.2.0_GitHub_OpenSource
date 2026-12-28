package com.nh.offlinestudio.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.nh.offlinestudio.MainActivity
import com.nh.offlinestudio.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

class BuildForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var buildJob: Job? = null
    private var tickerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var animFrame = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_BUILD -> {
                cancelActiveBuild()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_BUILD -> {
                val projectDirPath = intent.getStringExtra(EXTRA_PROJECT_DIR) ?: return START_NOT_STICKY
                val projectName = intent.getStringExtra(EXTRA_PROJECT_NAME) ?: File(projectDirPath).name
                val isRelease = intent.getBooleanExtra(EXTRA_IS_RELEASE, false)
                val offlineMode = intent.getBooleanExtra(EXTRA_OFFLINE_MODE, false)
                val autoAlign = intent.getBooleanExtra(EXTRA_AUTO_ALIGN, true)

                if (buildJob?.isActive == true) {
                    return START_NOT_STICKY
                }
                startForegroundBuild(projectDirPath, projectName, isRelease, offlineMode, autoAlign)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundBuild(
        projectDirPath: String,
        projectName: String,
        isRelease: Boolean,
        offlineMode: Boolean,
        autoAlign: Boolean,
    ) {
        acquireWakeLock()
        BuildLiveState.startBuild(projectName, projectDirPath, isRelease, offlineMode)
        startForeground(NOTIF_ID_RUNNING, buildMotionNotification(BuildLiveState.state.value))

        val startMs = System.currentTimeMillis()
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (true) {
                delay(900L)
                if (!BuildLiveState.state.value.isBuilding) break
                animFrame++
                val elapsed = (System.currentTimeMillis() - startMs) / 1000f
                val snap = BuildLiveState.state.value.copy(elapsedSec = elapsed)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_ID_RUNNING, buildMotionNotification(snap))
            }
        }

        val toolchainManager = OfflineToolchainManager(applicationContext)
        val buildEngine = ProjectZipBuildEngine(applicationContext, toolchainManager)
        val keystore = ReleaseKeystoreStore(applicationContext).load()

        buildJob = serviceScope.launch {
            val result = try {
                buildEngine.runOfflineGradleBuild(
                    projectDir = File(projectDirPath),
                    isRelease = isRelease,
                    offlineMode = offlineMode,
                    autoAlignOfflineVersions = autoAlign,
                    releaseKeystore = keystore,
                    onStage = { stage, prog ->
                        val elapsed = (System.currentTimeMillis() - startMs) / 1000f
                        BuildLiveState.updateStage(stage, prog, elapsed)
                    },
                    onTask = { taskName, count ->
                        val elapsed = (System.currentTimeMillis() - startMs) / 1000f
                        BuildLiveState.updateTask(taskName, count, elapsed)
                    },
                    onLog = { line ->
                        val elapsed = (System.currentTimeMillis() - startMs) / 1000f
                        BuildLiveState.appendLog(line, elapsed)
                    },
                )
            } catch (t: Throwable) {
                val elapsed = (System.currentTimeMillis() - startMs) / 1000f
                OfflineBuildResult(
                    success = false,
                    apkFile = null,
                    durationSec = elapsed,
                    errorSummary = t.message ?: "Build cancelled or failed.",
                )
            } finally {
                tickerJob?.cancel()
                releaseWakeLock()
            }

            BuildLiveState.finishBuild(result)
            postCompletionNotification(projectName, result)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun cancelActiveBuild() {
        tickerJob?.cancel()
        buildJob?.cancel()
        releaseWakeLock()
        val elapsed = BuildLiveState.state.value.elapsedSec
        BuildLiveState.finishBuild(
            OfflineBuildResult(
                success = false,
                apkFile = null,
                durationSec = elapsed,
                errorSummary = "Build cancelled from notification.",
            )
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NHAndroidStudio::GradleBuildWakeLock").apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "NH Android Studio Builds",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shows live colourful motion pipeline progress while building APKs in background or on lock screen."
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildMotionNotification(snap: LiveBuildSnapshot): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = Intent(this, BuildForegroundService::class.java).apply {
            action = ACTION_CANCEL_BUILD
        }
        val cancelPending = PendingIntent.getService(
            this,
            101,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stageText = BuildLiveState.stageLabel(snap.buildStage)
        val pct = (snap.buildProgress * 100f).toInt().coerceIn(0, 100)
        val filePart = snap.activeFileName.ifBlank { snap.projectName }
        val taskPart = snap.activeTaskName.ifBlank { stageText }

        val rv = RemoteViews(packageName, R.layout.notification_build_motion)
        rv.setTextViewText(R.id.notif_title, "NH Android Studio • $stageText")
        rv.setTextViewText(R.id.notif_badge, "$pct% • ${"%.1f".format(snap.elapsedSec)}s")
        rv.setTextViewText(R.id.notif_subtitle, "$filePart → $taskPart")
        rv.setImageViewBitmap(
            R.id.notif_motion_strip,
            renderPipelineBitmap(
                progress = snap.buildProgress,
                activeStage = snap.buildStage.coerceIn(0, 4),
                frame = animFrame,
            ),
        )
        rv.setOnClickPendingIntent(R.id.notif_cancel_btn, cancelPending)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_nh_studio)
            .setContentTitle("NH Android Studio • $pct%")
            .setContentText("$filePart → $taskPart")
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .setCustomBigContentView(rv)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .build()
    }

    private fun postCompletionNotification(projectName: String, result: OfflineBuildResult) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            102,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (result.success) {
            "✓ Build Successful • $projectName"
        } else {
            "✕ Build Failed • $projectName"
        }
        val body = if (result.success) {
            val mb = (result.apkFile?.length() ?: 0L) / (1024.0 * 1024.0)
            "${result.apkFile?.name ?: "app.apk"} (${"%.2f".format(mb)} MB) in ${"%.1f".format(result.durationSec)}s • Tap to install"
        } else {
            result.errorSummary.ifBlank { "Tap to inspect accurate error logs" }
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_nh_studio)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPending)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_DONE, notif)
    }

    /**
     * Renders a vibrant 5-stage colourful neon pipeline strip with pulsing active node
     * and animated shimmer sweep so notifications & lock screen display motion graphics.
     */
    private fun renderPipelineBitmap(progress: Float, activeStage: Int, frame: Int): Bitmap {
        val w = 840
        val h = 88
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val stageColors = intArrayOf(
            Color.parseColor("#06B6D4"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#10B981"),
        )

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111827") }
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 18f, 18f, bgPaint)

        // Subtle animated dot grid
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        var gx = 28f
        while (gx < w - 16f) {
            canvas.drawCircle(gx, h * 0.25f, 2f, dotPaint)
            canvas.drawCircle(gx, h * 0.72f, 2f, dotPaint)
            gx += 32f
        }

        val padX = 56f
        val lineY = h * 0.42f
        val span = w - padX * 2f

        // Base track
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(padX, lineY, padX + span, lineY, trackPaint)

        // Coloured active gradient bar
        val filledEnd = padX + span * progress.coerceIn(0f, 1f)
        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                padX, 0f, padX + span, 0f,
                stageColors, null, Shader.TileMode.CLAMP,
            )
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(padX, lineY, filledEnd.coerceAtLeast(padX + 12f), lineY, gradPaint)

        // Moving energy shimmer pulse
        val pulsePhase = ((frame % 8) / 7f)
        val cometX = padX + (filledEnd - padX) * pulsePhase
        val cometPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(cometX, lineY, 6f, cometPaint)

        // 5 colourful stage nodes
        val pulseR = 19f + abs(sin(frame * 0.8)).toFloat() * 8f
        for (i in 0 until 5) {
            val nx = padX + span * (i / 4f)
            val col = stageColors[i]
            val done = i < activeStage || progress >= 0.999f
            val active = i == activeStage && progress < 0.999f

            if (active) {
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        nx, lineY, pulseR,
                        Color.argb(130, Color.red(col), Color.green(col), Color.blue(col)),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawCircle(nx, lineY, pulseR, glowPaint)
            }

            val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (done || active) col else Color.parseColor("#1E293B")
            }
            canvas.drawCircle(nx, lineY, 13f, nodePaint)

            if (!done && !active) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, Color.red(col), Color.green(col), Color.blue(col))
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                }
                canvas.drawCircle(nx, lineY, 13f, strokePaint)
            } else if (done) {
                val ck = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 3.2f
                    strokeCap = Paint.Cap.ROUND
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(nx - 5f, lineY + 1f, nx - 1.5f, lineY + 4.5f, ck)
                canvas.drawLine(nx - 1.5f, lineY + 4.5f, nx + 5.5f, lineY - 3.5f, ck)
            } else {
                canvas.drawCircle(nx, lineY, 4.5f, cometPaint)
            }
        }

        // Bottom neon progress bar
        val barRect = RectF(24f, h - 14f, w - 24f, h - 6f)
        val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F2937") }
        canvas.drawRoundRect(barRect, 4f, 4f, barBg)
        val fillW = (barRect.width() * progress.coerceIn(0f, 1f)).coerceAtLeast(10f)
        val barGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                barRect.left, 0f, barRect.right, 0f,
                stageColors, null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom), 4f, 4f, barGrad)

        return bmp
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "nh_android_studio_builds"
        const val NOTIF_ID_RUNNING = 4201
        const val NOTIF_ID_DONE = 4202
        const val ACTION_START_BUILD = "com.nh.offlinestudio.ACTION_START_BUILD"
        const val ACTION_CANCEL_BUILD = "com.nh.offlinestudio.ACTION_CANCEL_BUILD"
        const val EXTRA_PROJECT_DIR = "extra_project_dir"
        const val EXTRA_PROJECT_NAME = "extra_project_name"
        const val EXTRA_IS_RELEASE = "extra_is_release"
        const val EXTRA_OFFLINE_MODE = "extra_offline_mode"
        const val EXTRA_AUTO_ALIGN = "extra_auto_align"

        fun startBuild(
            context: Context,
            projectDirPath: String,
            projectName: String,
            isRelease: Boolean,
            offlineMode: Boolean,
            autoAlign: Boolean,
        ) {
            val intent = Intent(context, BuildForegroundService::class.java).apply {
                action = ACTION_START_BUILD
                putExtra(EXTRA_PROJECT_DIR, projectDirPath)
                putExtra(EXTRA_PROJECT_NAME, projectName)
                putExtra(EXTRA_IS_RELEASE, isRelease)
                putExtra(EXTRA_OFFLINE_MODE, offlineMode)
                putExtra(EXTRA_AUTO_ALIGN, autoAlign)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancelBuild(context: Context) {
            val intent = Intent(context, BuildForegroundService::class.java).apply {
                action = ACTION_CANCEL_BUILD
            }
            context.startService(intent)
        }
    }
}

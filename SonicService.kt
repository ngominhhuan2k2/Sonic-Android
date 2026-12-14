package com.sonic.app

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/** Giữ Sonic sống nền + thông báo điều khiển nhanh (đổi chế độ âm không cần mở app). */
class SonicService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    companion object { @Volatile var running = false }
    override fun onDestroy() { running = false; super.onDestroy() }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("sonic", "Điều khiển âm thanh", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Fx.init(this); running = true
        i?.getStringExtra("p")?.let { Fx.applyPreset(it); Fx.save() }
        ServiceCompat.startForeground(this, 1, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_STICKY
    }

    private fun act(p: String) = NotificationCompat.Action(0, p,
        PendingIntent.getService(this, p.hashCode(), Intent(this, SonicService::class.java).putExtra("p", p),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

    private fun build(): Notification = NotificationCompat.Builder(this, "sonic")
        .setSmallIcon(R.drawable.ic_sonic)
        .setContentTitle(Fx.deviceName.ifEmpty { "Sonic đang chạy" })
        .setContentText("Chế độ: ${Fx.preset}")
        .setOngoing(true).setSilent(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .addAction(act("Cân bằng")).addAction(act("Bass mạnh")).addAction(act("Giọng hát"))
        .build()
}

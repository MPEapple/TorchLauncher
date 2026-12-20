package com.torch.launcher.core.easytier

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.torch.launcher.MainActivity
import com.torch.launcher.R
import java.net.InetAddress

class EasyTierVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null
    private var running = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val config = intent?.getStringExtra(EXTRA_CONFIG) ?: return START_NOT_STICKY
                startForeground(NOTIFICATION_ID, buildNotification("正在连接联机房间"))
                startTunnel(config, intent)
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(toml: String, cfg: Intent?) {
        if (running) return
        val ip = cfg?.getStringExtra(EXTRA_IP) ?: ""
        val prefix = cfg?.getIntExtra(EXTRA_PREFIX, 24) ?: 24
        val route = cfg?.getStringExtra(EXTRA_ROUTE) ?: "10.144.0.0/16"
        val mtu = cfg?.getIntExtra(EXTRA_MTU, 1380) ?: 1380
        val builder = Builder()
            .setSession("火把联机")
            .setMtu(mtu)
            .addRoute(route.substringBefore('/'), route.substringAfter('/').toInt())
            .addDnsServer("223.5.5.5")
        val addr = runCatching { InetAddress.getByName(ip.ifBlank { "10.144.0.2" }) }.getOrNull()
        if (addr != null) builder.addAddress(addr, prefix) else builder.addAddress(ip.ifBlank { "10.144.0.2" }, prefix)
        tunnel = builder.establish()
        if (tunnel == null) {
            EasyTierStateBus.push(EasyTierState.Failed, "无法建立虚拟网卡，请检查 VPN 权限")
            stopSelf()
            return
        }
        val ok = EasyTierBridge.start(toml, tunnel!!.fd)
        if (!ok) {
            EasyTierStateBus.push(EasyTierState.Unavailable, "组网模块不可用")
            stopTunnel()
            stopSelf()
            return
        }
        running = true
        updateNotification("联机房间已连接")
    }

    private fun stopTunnel() {
        running = false
        runCatching { EasyTierBridge.stop() }
        tunnel?.use { it.close() }
        tunnel = null
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "联机房间", NotificationManager.IMPORTANCE_LOW)
                channel.description = "联机大厅虚拟网卡运行中"
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val launch = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, EasyTierVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") android.app.Notification.Builder(this)
        }
        return builder
            .setContentTitle("火把联机")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(launch)
            .setOngoing(true)
            .addAction(0, "断开", stop)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val CHANNEL_ID = "torch_lobby_vpn"
        const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.torch.launcher.easytier.STOP"
        const val EXTRA_CONFIG = "config_toml"
        const val EXTRA_IP = "virtual_ip"
        const val EXTRA_PREFIX = "prefix"
        const val EXTRA_ROUTE = "route"
        const val EXTRA_MTU = "mtu"

        fun startIntent(ctx: android.content.Context, config: EasyTierConfig): Intent =
            Intent(ctx, EasyTierVpnService::class.java)
                .putExtra(EXTRA_CONFIG, config.toToml())
                .putExtra(EXTRA_IP, config.virtualIp)
                .putExtra(EXTRA_PREFIX, config.prefixLength())
                .putExtra(EXTRA_ROUTE, config.route())
                .putExtra(EXTRA_MTU, config.mtu)

        fun stopIntent(ctx: android.content.Context): Intent =
            Intent(ctx, EasyTierVpnService::class.java).setAction(ACTION_STOP)
    }
}

package com.amni.drive.auto
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.UiModeManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import com.amni.drive.wire.CarLink
import android.os.Build
import android.os.IBinder
import com.amni.drive.AmniDriveApp
import com.amni.drive.MainActivity
import com.amni.drive.R
import com.amni.drive.config.DriveConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
class CarConnectionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var cfg = DriveConfig()
    private val gate = AutoLaunchPolicy.Gate()
    private fun opts() = AutoLaunchPolicy.Opts(cfg.autoStartOnCar, cfg.autoStartOnPower, cfg.autoStartOnBluetooth, cfg.carBtMac)
    private fun now() = android.os.SystemClock.elapsedRealtime()
    private fun connected(t: AutoLaunchPolicy.Trigger, via: String, btMac: String = "", btClass: Int = -1) {
        if (!AutoLaunchPolicy.allows(t, opts(), btMac, btClass)) return
        val go = synchronized(gate) { gate.connected(t, now()) }
        if (go) launchDrive(via)
    }
    private fun disconnected(t: AutoLaunchPolicy.Trigger) {
        synchronized(gate) { gate.disconnected(t, now()) }
    }
    private val receiver = object : BroadcastReceiver() {
        @android.annotation.SuppressLint("MissingPermission")
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> connected(AutoLaunchPolicy.Trigger.POWER, "charger")
                Intent.ACTION_POWER_DISCONNECTED -> { disconnected(AutoLaunchPolicy.Trigger.POWER); if (cfg.autoStartOnPower) onDisconnect() }
                UsbManager.ACTION_USB_ACCESSORY_ATTACHED -> {
                    val acc = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra<UsbAccessory>(UsbManager.EXTRA_ACCESSORY)
                    if (AutoLaunchPolicy.isCarAccessory(acc?.manufacturer, acc?.model)) connected(AutoLaunchPolicy.Trigger.USB_CAR, "car usb")
                }
                UsbManager.ACTION_USB_ACCESSORY_DETACHED -> disconnected(AutoLaunchPolicy.Trigger.USB_CAR)
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val mac = d?.address.orEmpty()
                    val cls = runCatching { d?.bluetoothClass?.deviceClass ?: -1 }.getOrDefault(-1)
                    connected(AutoLaunchPolicy.Trigger.BLUETOOTH, "car bluetooth", mac, cls)
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val mac = d?.address.orEmpty()
                    val cls = runCatching { d?.bluetoothClass?.deviceClass ?: -1 }.getOrDefault(-1)
                    if (AutoLaunchPolicy.allows(AutoLaunchPolicy.Trigger.BLUETOOTH, opts(), mac, cls)) { disconnected(AutoLaunchPolicy.Trigger.BLUETOOTH); onDisconnect() }
                }
            }
        }
    }
    override fun onCreate() {
        super.onCreate()
        ensureChannels()
        startForeground(NOTE_IDLE, idleNote())
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED)
            addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED) else registerReceiver(receiver, f)
        scope.launch { (application as AmniDriveApp).configStore.config.collectLatest { cfg = it } }
        // Android Auto projection is the one signal that means "this phone is really in a car".
        scope.launch {
            var was = false
            CarLink.type.collect { t ->
                val on = t == androidx.car.app.connection.CarConnection.CONNECTION_TYPE_PROJECTION
                if (on && !was) connected(AutoLaunchPolicy.Trigger.ANDROID_AUTO, "android auto")
                if (!on && was) disconnected(AutoLaunchPolicy.Trigger.ANDROID_AUTO)
                was = on
            }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { runCatching { unregisterReceiver(receiver) }; scope.cancel(); super.onDestroy() }
    @Volatile private var lastLaunchMs = 0L
    private fun launchDrive(via: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastLaunchMs != 0L && now - lastLaunchMs < LAUNCH_COOLDOWN_MS) return
        lastLaunchMs = now
        if (cfg.autoEnterCarMode) runCatching { (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).enableCarMode(0) }
        val nav = MainActivity.openNavIntent(this)
        if (android.provider.Settings.canDrawOverlays(this) && runCatching { startActivity(nav) }.isSuccess) return
        val pi = PendingIntent.getActivity(this, 42, nav, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, CH_LAUNCH)
            .setSmallIcon(R.drawable.ic_amni_drive)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Entering drive mode ($via)")
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTE_LAUNCH, note)
    }
    @android.annotation.SuppressLint("WrongConstant")
    private fun onDisconnect() {
        if (cfg.autoEnterCarMode) runCatching { (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).disableCarMode(0) }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTE_LAUNCH)
    }
    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_IDLE, "Car connect watch", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_LAUNCH, "Drive mode launch", NotificationManager.IMPORTANCE_HIGH))
    }
    private fun idleNote(): Notification = Notification.Builder(this, CH_IDLE)
        .setSmallIcon(R.drawable.ic_amni_drive)
        .setContentTitle(getString(R.string.app_name))
        .setContentText("Ready — starts on car connect")
        .setOngoing(true)
        .build()
    companion object {
        private const val CH_IDLE = "amni_car_idle"
        private const val CH_LAUNCH = "amni_car_launch"
        private const val NOTE_IDLE = 4201
        private const val NOTE_LAUNCH = 4202
        private const val LAUNCH_COOLDOWN_MS = 1800000L
        fun start(c: Context) = runCatching {
            val i = Intent(c, CarConnectionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(i) else c.startService(i)
        }
    }
}

package com.example.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import com.example.data.models.ConnectionType
import com.example.data.models.SonyCameraModel
import com.example.usb.ptp.PtpDevice
import com.example.usb.ptp.PtpSession
import com.example.usb.ptp.PtpUsbTransport
import com.example.usb.ptp.PtpException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * USB attach/detach + PTP connection manager.
 *
 * IMPORTANT: all USB and PTP I/O is blocking and MUST run on the IO dispatcher.
 * Connecting performs an OpenSession / GetDeviceInfo / SDIO handshake that can take
 * several seconds (or longer on a busy camera), so dispatching it from the main
 * thread would freeze the UI and trigger an ANR/crash. [connectToUsbDevice] is only
 * ever invoked from [scope] (Dispatchers.IO).
 */
class SonyUsbManager(private val context: Context) {

    private val usbManager: UsbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    private val _connectedDeviceName = MutableStateFlow<String?>("Sony Alpha 7 IV")
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _isConnected = MutableStateFlow(true) // Defaults to active remote
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isSimulatedMode = MutableStateFlow(true)
    val isSimulatedMode: StateFlow<Boolean> = _isSimulatedMode.asStateFlow()

    private val _detectedCameraModel = MutableStateFlow(SonyCameraModel.A7_IV)
    val detectedCameraModel: StateFlow<SonyCameraModel> = _detectedCameraModel.asStateFlow()

    private var usbConnection: UsbDeviceConnection? = null
    private var bulkInEndpoint: UsbEndpoint? = null
    private var bulkOutEndpoint: UsbEndpoint? = null

    private val _ptpSession = MutableStateFlow<PtpSession?>(null)
    val ptpSession: StateFlow<PtpSession?> = _ptpSession.asStateFlow()

    private val _ptpDevice = MutableStateFlow<PtpDevice?>(null)
    val ptpDevice: StateFlow<PtpDevice?> = _ptpDevice.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + Job())

    /** Serializes connects so a broadcast/scan can't open the device twice. */
    private var connectJob: Job? = null

    /** The last Sony/PTP device we connected to, for automatic reconnect. */
    @Volatile private var currentDevice: UsbDevice? = null

    /**
     * Serializes every PTP transaction on the session. [com.example.usb.ptp.PtpSession]
     * is NOT thread-safe, and live-view/property polling runs concurrently with user
     * commands, so all device access must go through [withPtpLock].
     */
    private val ptpMutex = Mutex()

    /** Run a blocking device operation inside the PTP mutex. */
    suspend fun <T> withPtpLock(block: suspend () -> T): T = ptpMutex.withLock { block() }

    companion object {
        const val SONY_VENDOR_ID = 0x054C
        const val ACTION_USB_PERMISSION = "com.example.sonyalpharemote.USB_PERMISSION"
        private const val TAG = "SonyUsbManager"
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            if (ACTION_USB_PERMISSION == action) {
                synchronized(this) {
                    val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                        Log.i(TAG, "USB permission granted for ${device?.productName}")
                        device?.let { connectToUsbDeviceAsync(it) }
                    } else {
                        Log.w(TAG, "USB Permission denied for device $device")
                    }
                }
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED == action) {
                Log.i(TAG, "USB device attached broadcast")
                scanForSonyDevices()
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED == action) {
                Log.i(TAG, "USB device detached broadcast")
                disconnectUsb()
            }
        }
    }

    fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        Log.i(TAG, "USB receivers registered; scanning for devices")
        scanForSonyDevices()
    }

    fun unregisterReceivers() {
        try {
            context.unregisterReceiver(usbReceiver)
            Log.i(TAG, "USB receivers unregistered")
        } catch (e: Exception) {
            // Receiver might not be registered
        }
    }

    /**
     * Graceful shutdown: close the PTP session so the camera's USB stack isn't left
     * wedged for the next connection. Called when the ViewModel is cleared.
     */
    fun shutdown() {
        unregisterReceivers()
        connectJob?.cancel()
        connectJob = null
        scope.launch {
            try {
                Log.i(TAG, "shutdown: closing PTP session")
                _ptpSession.value?.close()
            } catch (e: Exception) {
                Log.w(TAG, "shutdown: error closing session: $e")
            }
            _ptpSession.value = null
            _ptpDevice.value = null
            try {
                usbConnection?.close()
            } catch (e: Exception) {
                Log.w(TAG, "shutdown: error closing usb: $e")
            }
            usbConnection = null
        }
    }

    /**
     * Looks for a Sony / PTP device and either requests USB permission (async) or kicks
     * off a connection. Never blocks the caller; connect happens on the IO scope.
     */
    fun scanForSonyDevices(): Boolean {
        val deviceList = usbManager.deviceList
        if (deviceList.isEmpty()) {
            Log.d(TAG, "scanForSonyDevices: no USB devices attached")
            return false
        }
        for ((_, device) in deviceList) {
            val isMatch = device.vendorId == SONY_VENDOR_ID ||
                device.deviceClass == UsbConstants.USB_CLASS_STILL_IMAGE
            Log.d(TAG, "scanForSonyDevices: vid=0x${device.vendorId.toString(16)} " +
                "pid=0x${device.productId.toString(16)} product=${device.productName} " +
                "class=0x${device.deviceClass.toString(16)} match=$isMatch")
            if (isMatch) {
                if (!usbManager.hasPermission(device)) {
                    Log.i(TAG, "scanForSonyDevices: requesting USB permission for ${device.productName}")
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    // Explicit (package-scoped) intent is REQUIRED on Android 14+ (U+):
                    // an implicit Intent combined with FLAG_MUTABLE throws
                    // IllegalArgumentException and crashes the app.
                    val permissionIntent = PendingIntent.getBroadcast(
                        context,
                        0,
                        Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                        flags
                    )
                    usbManager.requestPermission(device, permissionIntent)
                } else {
                    Log.i(TAG, "scanForSonyDevices: permission granted, connecting to ${device.productName}")
                    connectToUsbDeviceAsync(device)
                    return true
                }
            }
        }
        return false
    }

    /** Launch the blocking connect routine on the IO dispatcher with retry backoff. */
    private fun connectToUsbDeviceAsync(device: UsbDevice) {
        currentDevice = device
        connectJob?.cancel()
        connectJob = scope.launch {
            var attempt = 0
            while (attempt < 3) {
                try {
                    connectToUsbDevice(device)
                    if (!_isSimulatedMode.value) return@launch // real session established
                } catch (e: Exception) {
                    Log.e(TAG, "connectToUsbDevice failed for ${device.productName}: $e", e)
                }
                attempt++
                if (attempt < 3) {
                    Log.i(TAG, "PTP connect failed; retrying #$attempt in ${3L * attempt}s " +
                        "(if camera USB is stuck, unplug & replug the cable)")
                    _isSimulatedMode.value = true
                    delay(3000L * attempt)
                } else {
                    Log.w(TAG, "PTP connect failed after $attempt attempts; " +
                        "camera USB may be stuck - please unplug & replug the cable")
                }
            }
        }
    }

    /**
     * Auto-recovery for a STALLed camera: tear down the connection and re-open the device.
     * The kernel re-runs SET_CONFIGURATION, which resets the camera's endpoints and clears
     * the halt that Android cannot clear via a public API. Returns true if a real session
     * was re-established.
     */
    fun forceReconnect(): Boolean {
        val device = currentDevice ?: return false
        Log.i(TAG, "forceReconnect: closing wedged connection and re-opening ${device.productName}")
        connectJob?.cancel()
        connectJob = null
        try {
            // Close the session with a short timeout so a wedged pipe fails fast
            // instead of blocking this call for many seconds.
            _ptpSession.value?.setTimeout(500)
            _ptpSession.value?.close()
        } catch (_: Exception) {}
        _ptpSession.value = null
        _ptpDevice.value = null
        try { usbConnection?.close() } catch (_: Exception) {}
        usbConnection = null
        return try {
            connectToUsbDevice(device)
            val ok = !_isSimulatedMode.value && _ptpSession.value != null
            Log.i(TAG, "forceReconnect: reconnected=$ok")
            ok
        } catch (e: Exception) {
            Log.e(TAG, "forceReconnect failed: $e", e)
            _isSimulatedMode.value = true
            false
        }
    }

    /**
     * Opens the device, claims the PTP bulk interface and runs the Sony handshake.
     * MUST be called from [scope] (Dispatchers.IO) — the handshake is blocking.
     */
    private fun connectToUsbDevice(device: UsbDevice) {
        Log.i(TAG, "connectToUsbDevice: ${device.deviceName} vid=0x${device.vendorId.toString(16)} " +
            "pid=0x${device.productId.toString(16)} product=${device.productName} " +
            "interfaces=${device.interfaceCount}")

        val iface = findPtpInterface(device) ?: run {
            Log.w(TAG, "connectToUsbDevice: no usable interface on ${device.productName}; falling back to simulator")
            _isSimulatedMode.value = true
            return
        }
        Log.i(TAG, "connectToUsbDevice: using interface #${iface.id} " +
            "class=0x${iface.interfaceClass.toString(16)} sub=0x${iface.interfaceSubclass.toString(16)} " +
            "protocol=0x${iface.interfaceProtocol.toString(16)} endpoints=${iface.endpointCount}")

        val connection = try {
            usbManager.openDevice(device)
        } catch (e: SecurityException) {
            Log.e(TAG, "openDevice denied for ${device.productName}", e)
            return
        }
        if (connection == null) {
            Log.w(TAG, "openDevice returned null (device busy / not accessible) for ${device.productName}")
            return
        }
        if (!connection.claimInterface(iface, true)) {
            Log.e(TAG, "claimInterface(#${iface.id}) failed for ${device.productName}")
            connection.close()
            return
        }
        usbConnection = connection
        bulkInEndpoint = null
        bulkOutEndpoint = null
        for (j in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(j)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_IN) {
                    bulkInEndpoint = ep
                    Log.d(TAG, "  bulk IN  ep#${ep.endpointNumber} maxPacket=${ep.maxPacketSize}")
                } else {
                    bulkOutEndpoint = ep
                    Log.d(TAG, "  bulk OUT ep#${ep.endpointNumber} maxPacket=${ep.maxPacketSize}")
                }
            }
        }

        val session = openPtpSession(connection, iface)
        _ptpSession.value = session
        _ptpDevice.value = session?.let { PtpDevice(it) }
        _isConnected.value = true
        _isSimulatedMode.value = session == null // fall back to sim if PTP handshake fails
        _connectedDeviceName.value = device.productName ?: "Sony Digital Camera"
        Log.i(TAG, "connectToUsbDevice: PTP session open=${session != null} " +
            "simulatedMode=${_isSimulatedMode.value}")

        // Match camera model string if available
        val name = device.productName?.lowercase() ?: ""
        val matchedModel = when {
            name.contains("7rm3") || name.contains("a7rm3") || name.contains("a7r3") || name.contains("a7r iii") || name.contains("ilce-7rm3") -> SonyCameraModel.A7R_III
            name.contains("7rm5") || name.contains("a7rm5") || name.contains("a7r5") || name.contains("a7r v") || name.contains("ilce-7rm5") -> SonyCameraModel.A7R_V
            name.contains("7rm4") || name.contains("a7rm4") || name.contains("a7r4") || name.contains("a7r iv") || name.contains("ilce-7rm4") -> SonyCameraModel.A7R_IV
            name.contains("a7r") || name.contains("ilce-7rm") -> SonyCameraModel.A7R_III
            name.contains("a7s3") || name.contains("a7s iii") || name.contains("ilce-7sm3") -> SonyCameraModel.A7S_III
            name.contains("7cm2") || name.contains("a7c2") || name.contains("a7c ii") || name.contains("ilce-7cm2") -> SonyCameraModel.A7C_II
            name.contains("7cr") || name.contains("a7cr") || name.contains("ilce-7cr") -> SonyCameraModel.A7CR
            name.contains("a7c") || name.contains("ilce-7c") -> SonyCameraModel.A7C
            name.contains("ilce-1") || name.contains("alpha 1") -> SonyCameraModel.A1
            name.contains("9m3") || name.contains("a9 iii") || name.contains("ilce-9m3") -> SonyCameraModel.A9_III
            name.contains("9m2") || name.contains("a9 ii") || name.contains("ilce-9m2") -> SonyCameraModel.A9_II
            name.contains("fx30") || name.contains("ilme-fx30") -> SonyCameraModel.FX30
            name.contains("fx3") || name.contains("ilme-fx3") -> SonyCameraModel.FX3
            name.contains("6700") || name.contains("ilce-6700") -> SonyCameraModel.A6700
            name.contains("6600") || name.contains("ilce-6600") -> SonyCameraModel.A6600
            name.contains("6400") || name.contains("ilce-6400") -> SonyCameraModel.A6400
            name.contains("zv-e10") -> SonyCameraModel.ZV_E10
            name.contains("zv-e1") -> SonyCameraModel.ZV_E1
            name.contains("rx100") -> SonyCameraModel.RX100_VII
            name.contains("7m3") || name.contains("a7m3") || name.contains("a73") || name.contains("a7 iii") || name.contains("ilce-7m3") -> SonyCameraModel.A7_III
            else -> SonyCameraModel.A7_IV
        }
        _detectedCameraModel.value = matchedModel
        Log.i(TAG, "connectToUsbDevice: matched model ${matchedModel.modelName} from productName '$name'")
    }

    /**
     * Prefer the PIMA 15740 still-image (PTP) interface; otherwise pick the first
     * interface that exposes bulk IN + OUT endpoints (Sony often puts PTP on a
     * non-zero interface). Falls back to interface #0 last.
     */
    private fun findPtpInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE) {
                Log.d(TAG, "findPtpInterface: picked PIMA still-image interface #${iface.id}")
                return iface
            }
        }
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            var hasIn = false
            var hasOut = false
            for (j in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(j)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) hasIn = true else hasOut = true
                }
            }
            if (hasIn && hasOut) {
                Log.d(TAG, "findPtpInterface: picked interface #${iface.id} with bulk IN+OUT")
                return iface
            }
        }
        if (device.interfaceCount > 0) {
            Log.d(TAG, "findPtpInterface: falling back to interface #0")
            return device.getInterface(0)
        }
        return null
    }

    fun disconnectUsb() {
        connectJob?.cancel()
        connectJob = null
        // Closing the PTP session does a blocking CloseSession transaction; never on the main thread.
        scope.launch {
            Log.i(TAG, "disconnectUsb: closing PTP session / USB connection")
            try {
                _ptpSession.value?.close()
            } catch (e: Exception) {
                Log.w(TAG, "disconnectUsb: error closing PTP session: $e")
            }
            _ptpSession.value = null
            _ptpDevice.value = null
            try {
                usbConnection?.close()
            } catch (e: Exception) {
                Log.w(TAG, "disconnectUsb: error closing connection: $e")
            }
            usbConnection = null
            bulkInEndpoint = null
            bulkOutEndpoint = null
            _isConnected.value = true
            _isSimulatedMode.value = true
            _connectedDeviceName.value = "${_detectedCameraModel.value.modelName} (模拟遥控/Simulator)"
        }
    }

    fun selectModelSimulated(model: SonyCameraModel) {
        _detectedCameraModel.value = model
        _connectedDeviceName.value = "${model.modelName} (模拟遥控)"
    }

    /**
     * Opens a PTP session over the claimed USB interface. Returns null if the interface
     * does not expose the required bulk endpoints or the PTP handshake fails. Never
     * throws: any failure falls back to simulated mode.
     */
    private fun openPtpSession(connection: UsbDeviceConnection, iface: UsbInterface): PtpSession? {
        Log.i(TAG, "openPtpSession: starting handshake on interface #${iface.id}")
        val started = System.currentTimeMillis()
        return try {
            val transport = PtpUsbTransport(connection, iface)
            val session = PtpSession(transport)
            val ok = session.sonyConnect()
            Log.i(TAG, "openPtpSession: sonyConnect ok=$ok isOpen=${session.isOpen} " +
                "elapsed=${System.currentTimeMillis() - started}ms")
            if (ok) {
                session
            } else {
                // Even if the Sony handshake failed, keep a valid PTP session open if possible.
                if (session.isOpen) session else null
            }
        } catch (e: PtpException) {
            Log.w(TAG, "openPtpSession: PtpException: ${e.message} (elapsed=${System.currentTimeMillis() - started}ms)", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "openPtpSession: interface invalid: ${e.message}", e)
            null
        } catch (e: RuntimeException) {
            // BufferUnderflow / malformed device data must never crash the app.
            Log.e(TAG, "openPtpSession: malformed protocol data: $e", e)
            null
        }
    }
}

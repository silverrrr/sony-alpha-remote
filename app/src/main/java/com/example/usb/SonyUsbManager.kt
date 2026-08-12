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

    companion object {
        const val SONY_VENDOR_ID = 0x054C
        const val ACTION_USB_PERMISSION = "com.example.sonyalpharemote.USB_PERMISSION"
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
                        device?.let { connectToUsbDevice(it) }
                    } else {
                        Log.d("SonyUsbManager", "USB Permission denied for device $device")
                    }
                }
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED == action) {
                scanForSonyDevices()
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED == action) {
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
        scanForSonyDevices()
    }

    fun unregisterReceivers() {
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (e: Exception) {
            // Receiver might not be registered
        }
    }

    fun scanForSonyDevices(): Boolean {
        val deviceList = usbManager.deviceList
        for ((_, device) in deviceList) {
            if (device.vendorId == SONY_VENDOR_ID || device.deviceClass == UsbConstants.USB_CLASS_STILL_IMAGE) {
                if (!usbManager.hasPermission(device)) {
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val permissionIntent = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION), flags)
                    usbManager.requestPermission(device, permissionIntent)
                } else {
                    connectToUsbDevice(device)
                    return true
                }
            }
        }
        return false
    }

    private fun connectToUsbDevice(device: UsbDevice) {
        var ptpInterface: UsbInterface? = null
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE || device.vendorId == SONY_VENDOR_ID) {
                ptpInterface = iface
                break
            }
        }

        val iface = ptpInterface ?: if (device.interfaceCount > 0) device.getInterface(0) else null
        if (iface != null) {
            val connection = usbManager.openDevice(device)
            if (connection != null && connection.claimInterface(iface, true)) {
                usbConnection = connection
                for (j in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(j)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) {
                            bulkInEndpoint = ep
                        } else {
                            bulkOutEndpoint = ep
                        }
                    }
                }
                // Open a real PTP session over the bulk endpoints. On success, commands
                // from the repository are routed through PtpDevice instead of faked.
                val session = openPtpSession(connection, iface)
                _ptpSession.value = session
                _ptpDevice.value = session?.let { PtpDevice(it) }
                _isConnected.value = true
                _isSimulatedMode.value = session == null // fall back to sim if PTP handshake fails
                _connectedDeviceName.value = device.productName ?: "Sony Digital Camera"
                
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
                Log.i("SonyUsbManager", "Successfully connected to Sony USB camera: ${device.productName}")
            }
        }
    }

    fun disconnectUsb() {
        _ptpSession.value?.close()
        _ptpSession.value = null
        _ptpDevice.value = null
        usbConnection?.close()
        usbConnection = null
        bulkInEndpoint = null
        bulkOutEndpoint = null
        _isConnected.value = true
        _isSimulatedMode.value = true
        _connectedDeviceName.value = "${_detectedCameraModel.value.modelName} (模拟遥控/Simulator)"
    }

    fun selectModelSimulated(model: SonyCameraModel) {
        _detectedCameraModel.value = model
        _connectedDeviceName.value = "${model.modelName} (模拟遥控)"
    }

    /**
     * Opens a PTP session over the claimed USB interface. Returns null if the interface
     * does not expose the required bulk endpoints or the PTP handshake fails.
     */
    private fun openPtpSession(connection: UsbDeviceConnection, iface: UsbInterface): PtpSession? {
        return try {
            val transport = PtpUsbTransport(connection, iface)
            val session = PtpSession(transport)
            if (session.sonyConnect()) {
                session
            } else {
                // Even if the Sony handshake failed, keep a valid PTP session open if possible.
                if (session.isOpen) session else null
            }
        } catch (e: PtpException) {
            Log.w("SonyUsbManager", "PTP session open failed: ${e.message}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w("SonyUsbManager", "PTP interface invalid: ${e.message}")
            null
        }
    }
}

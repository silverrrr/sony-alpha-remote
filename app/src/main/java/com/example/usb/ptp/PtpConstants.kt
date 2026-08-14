package com.example.usb.ptp

/**
 * PTP / PICT (PTP over USB) protocol constants.
 *
 * These cover the standard PIMA-15407 container framing, operation codes, response
 * codes, and data types required to run a real PTP session against a Sony camera
 * attached over USB bulk endpoints.
 *
 * Standard PTP opcodes and response codes are defined by PIMA 15740. Sony cameras
 * implement the standard subset (GetDeviceInfo / OpenSession / property access) and
 * a large vendor-specific extension (0x9000+) for capture, live view and control.
 */
object Ptp {
    // ---- Container types (PTP container header, first uint32) ----
    const val CONTAINER_UNDEFINED = 0x0000
    const val CONTAINER_COMMAND = 0x0001
    const val CONTAINER_DATA = 0x0002
    const val CONTAINER_RESPONSE = 0x0003
    const val CONTAINER_EVENT = 0x0004

    // ---- Standard PTP operation codes ----
    const val OP_GET_DEVICE_INFO = 0x1001
    const val OP_OPEN_SESSION = 0x1002
    const val OP_CLOSE_SESSION = 0x1003
    const val OP_GET_STORAGE_IDS = 0x1004
    const val OP_GET_STORAGE_INFO = 0x1005
    const val OP_GET_NUM_OBJECTS = 0x1006
    const val OP_GET_OBJECT_HANDLES = 0x1007
    const val OP_GET_OBJECT_INFO = 0x1008
    const val OP_GET_OBJECT = 0x1009
    const val OP_GET_THUMB = 0x100A
    const val OP_DELETE_OBJECT = 0x100B
    const val OP_GET_DEVICE_PROP_DESC = 0x1014
    const val OP_GET_DEVICE_PROP_VALUE = 0x1015
    const val OP_SET_DEVICE_PROP_VALUE = 0x101B
    const val OP_GET_DEVICE_PROP_ALL = 0x1019
    const val OP_RESET_DEVICE_PROP_VALUE = 0x101C
    const val OP_TERMINATE_OPEN_CAPTURE = 0x101D
    const val OP_INITIATE_OPEN_CAPTURE = 0x101E
    const val OP_GET_PARTIAL_OBJECT = 0x101F
    const val OP_INITIATE_CAPTURE = 0x100E

    // ---- Sony live view (0x9050, protocol 3; not all bodies support it) ----
    const val OP_SONY_GET_LIVE_VIEW_DATA = 0x9050

    // ---- Sony vendor extension (PTP_VENDOR_SONY from libgphoto2) ----
    const val VENDOR_SONY = 0x00000011

    // ---- Sony vendor operation codes (0x9200 range) ----
    const val OP_SONY_SDIO_CONNECT = 0x9201              // phases 1,2,3
    const val OP_SONY_SDIO_GET_EXT_DEVICE_INFO = 0x9202  // returns protocol mode + prop/control arrays
    const val OP_SONY_GET_DEVICE_PROP_DESC = 0x9203
    const val OP_SONY_GET_DEVICE_PROP_VALUE = 0x9204
    const val OP_SONY_SDIO_SET_EXT_DEVICE_PROP_VALUE = 0x9205 // set regular properties
    const val OP_SONY_SDIO_CONTROL_DEVICE = 0x9207            // set control/toggle properties + capture
    const val OP_SONY_SDIO_GET_ALL_EXT_DEVICE_PROP_INFO = 0x9209 // bulk prop-desc fetch

    // SDIOControlDevice step direction params (protocol-2 style UP/DOWN stepping).
    // Per Sony Camera Control PTP2 example: ISO/aperture/shutter are stepped with
    // ControlDevice(code, 0x01=UP / 0x02=DOWN) — NOT direct-set values.
    const val CTRL_STEP_UP = 0x0001
    const val CTRL_STEP_DOWN = 0x0002

    // Sony protocol versions (from libgphoto2 ptp.c)
    const val SONY_PROTOCOL_2_00 = 0x0C8
    const val SONY_PROTOCOL_3_00 = 0x12C

    /**
     * Sony LiveView virtual object handle. LiveView frames are exposed as a pseudo object
     * which the host polls with GetObjectInfo/GetObject. The returned blob begins with a
     * 4-byte little-endian offset into the data pointing at the JPEG SOI (0xFF 0xD8).
     * (reverse-engineered by libgphoto2, library.c PTP_VENDOR_SONY preview)
     */
    const val SONY_LIVEVIEW_OBJECT_HANDLE: Int = 0xFFFFC002.toInt()

    // ---- Sony device property codes (0xD0xx/0xD2xx) ----
    const val PROP_SONY_IRIS_MODE_SETTING = 0xD001
    const val PROP_SONY_FOCAL_DISTANCE_METER = 0xD004
    const val PROP_SONY_FOCUS_MODE_SETTING = 0xD007
    const val PROP_SONY_IMAGE_STABILIZATION = 0xD0D9
    const val PROP_SONY_SILENT_MODE = 0xD0DB
    const val PROP_SONY_SHUTTER_TYPE = 0xD0DF
    const val PROP_SONY_DRANGE_OPTIMIZE = 0xD201
    const val PROP_SONY_IMAGE_SIZE = 0xD203
    const val PROP_SONY_SHUTTER_SPEED = 0xD20D
    const val PROP_SONY_BATTERY_LEVEL_INDICATOR = 0xD20E
    const val PROP_SONY_COLOR_TEMP = 0xD20F
    const val PROP_SONY_ASPECT_RATIO = 0xD211
    const val PROP_SONY_FOCUS_FOUND = 0xD213     // =2/3 => focus achieved
    const val PROP_SONY_ZOOM = 0xD214
    const val PROP_SONY_OBJECT_IN_MEMORY = 0xD215
    const val PROP_SONY_EXPOSE_INDEX = 0xD216
    const val PROP_SONY_AE_LOCK_INDICATION = 0xD217
    const val PROP_SONY_BATTERY_LEVEL = 0xD218
    const val PROP_SONY_MOVIE_RECORDING_STATE = 0xD21D
    const val PROP_SONY_ISO = 0xD21E
    const val PROP_SONY_FE_LOCK_INDICATION = 0xD21F
    const val PROP_SONY_LIVE_VIEW_STATUS = 0xD221
    const val PROP_SONY_STILL_IMAGE_STORE_DEST = 0xD222
    const val PROP_SONY_EXPOSURE_COMPENSATION = 0xD224
    const val PROP_SONY_ISO2 = 0xD226
    const val PROP_SONY_SHUTTER_SPEED2 = 0xD229
    const val PROP_SONY_FOCUS_AREA = 0xD22C      // enumeration [1,2,3,257,...]
    const val PROP_SONY_FOCUS_MAGNIFIER_STATUS = 0xD22D
    const val PROP_SONY_PICTURE_PROFILE = 0xD23F
    const val PROP_SONY_CREATIVE_STYLE = 0xD240
    const val PROP_SONY_MEDIA_SLOT1_STATUS = 0xD248
    const val PROP_SONY_MEDIA_SLOT1_REMAINING_SHOTS = 0xD249
    const val PROP_SONY_MEDIA_SLOT2_STATUS = 0xD256
    const val PROP_SONY_MEDIA_SLOT2_REMAINING_SHOTS = 0xD257
    const val PROP_SONY_PRIORITY_MODE = 0xD25A
    const val PROP_SONY_LIVE_VIEW_AREA = 0xD267
    const val PROP_SONY_PC_SAVE_IMAGE_SIZE = 0xD268
    const val PROP_SONY_PC_SAVE_IMAGE_FORMAT = 0xD269
    const val PROP_SONY_LIVE_VIEW_IMAGE_QUALITY = 0xD26A
    const val PROP_SONY_LIVE_VIEW_SETTING_EFFECT = 0xD231

    // Sony control/toggle properties (set via SDIO_ControlDevice)
    const val PROP_SONY_SHUTTER_HALF_RELEASE = 0xD2C1  // u16: 2=press, 1=release
    const val PROP_SONY_SHUTTER_RELEASE = 0xD2C2       // u16: 2=press, 1=release
    const val PROP_SONY_AE_L_BUTTON = 0xD2C3
    const val PROP_SONY_AF_L_BUTTON = 0xD2C4
    const val PROP_SONY_REQUEST_ONE_SHOOTING = 0xD2C7
    const val PROP_SONY_MOVIE_REC_BUTTON_HOLD = 0xD2C8
    const val PROP_SONY_FE_L_BUTTON = 0xD2C9
    const val PROP_SONY_REMOTE_KEY_UP = 0xD2CD
    const val PROP_SONY_REMOTE_KEY_DOWN = 0xD2CE
    const val PROP_SONY_REMOTE_KEY_LEFT = 0xD2CF
    const val PROP_SONY_REMOTE_KEY_RIGHT = 0xD2D0
    const val PROP_SONY_MANUAL_FOCUS_ADJUST = 0xD2D1     // int16 range
    const val PROP_SONY_AFMF_HOLD = 0xD2D2
    const val PROP_SONY_FOCUS_STEP_NEAR = 0xD2D7
    const val PROP_SONY_FOCUS_STEP_FAR = 0xD2D8
    const val PROP_SONY_AWB_L_BUTTON = 0xD2D9
    const val PROP_SONY_AF_AREA_POSITION = 0xD2DC      // uint32 range
    const val PROP_SONY_ZOOM_OPERATION = 0xD2DD        // int8 range
    const val PROP_SONY_CUSTOM_WB_CAPTURE_STANDBY = 0xD2DF
    const val PROP_SONY_CUSTOM_WB_CAPTURE_STANDBY_CANCEL = 0xD2E0
    const val PROP_SONY_CUSTOM_WB_CAPTURE = 0xD2E1
    const val PROP_SONY_FORMAT_MEDIA_CARD = 0xD2E2
    const val PROP_SONY_REMOTE_TOUCH = 0xD2E4
    const val PROP_SONY_REMOTE_TOUCH_CANCEL = 0xD2E5
    const val PROP_SONY_SAVE_ZOOM_AND_FOCUS_POSITION = 0xD2E9
    const val PROP_SONY_LOAD_ZOOM_AND_FOCUS_POSITION = 0xD2EA

    // Sony QX-range properties used by Alpha bodies in protocol mode 3
    const val PROP_SONY_QX_APERTURE = 0xD6C5       // uint32, F number * 100
    const val PROP_SONY_QX_EXPOSURE_COMPENSATION = 0xD6C3
    const val PROP_SONY_QX_AUTO_FOCUS = 0xD61D     // control
    const val PROP_SONY_QX_CAPTURE = 0xD617        // control
    const val PROP_SONY_QX_FOCUS_MODE = 0xD6CB
    const val PROP_SONY_QX_WHITE_BALANCE = 0xD6B8
    const val PROP_SONY_QX_DRIVE_MODE = 0xD6B0
    const val PROP_SONY_QX_ISO = 0xD6F2
    const val PROP_SONY_QX_SHUTTER_SPEED = 0xD6EA

    // ======================================================================
    // Protocol-2 (PTP2) authoritative codes — from Sony "Camera Control PTP 2
    // Reference" example (example-v2-windows/PTPDef.h + DevicePropItemList.h).
    // These are what an ILCE-7RM3 / protocol-2 Alpha body actually understands.
    // ======================================================================

    // Exposure-related (PTP2). ISO/aperture/shutter are STEP-controlled via
    // SDIOControlDevice(code, UP=1/DOWN=2), not direct-set.
    const val PROP_P2_FNUMBER = 0x5007            // step control (UP/DOWN)
    const val PROP_P2_EXPOSURE_COMPENSATION = 0x5010 // direct-set (int16, value*1000)
    const val PROP_P2_SHUTTER_SPEED = 0xD20D      // step control (UP/DOWN)
    const val PROP_P2_ISO = 0xD21E                // step control (UP/DOWN)
    const val PROP_P2_DRIVE_MODE = 0x5013         // StillCaptureMode, direct-set
    const val PROP_P2_WHITE_BALANCE = 0x5005      // direct-set (PTP2 WB values)
    const val PROP_P2_FOCUS_MODE = 0x500A         // direct-set (PTP2 focus values)
    const val PROP_P2_FOCUS_AREA = 0xD22C         // direct-set (PTP2 focus-area values)
    const val PROP_P2_COLOR_TEMP = 0xD20F
    const val PROP_P2_ASPECT_RATIO = 0xD211
    const val PROP_P2_IMAGE_SIZE = 0xD203
    const val PROP_P2_LIVEVIEW_MODE = 0xD26A

    // PTP2 capture / focus control codes (already correct above; alias for clarity).
    const val PROP_P2_S1_BUTTON = 0xD2C1
    const val PROP_P2_S2_BUTTON = 0xD2C2
    const val PROP_P2_MOVIE_REC = 0xD2C8
    const val PROP_P2_AE_LOCK = 0xD2C3
    const val PROP_P2_AF_LOCK = 0xD2C9
    const val PROP_P2_FOCUS_MODE_TOGGLE = 0xD2D2
    const val PROP_P2_NEAR_FAR = 0xD2D1
    const val PROP_P2_AF_AREA_POSITION = 0xD2DC

    // PTP2/PTP3 appearance properties (via SDIOSetExtDevicePropValue, UINT8 value).
    const val PROP_P2_PICTURE_EFFECTS = 0xD21B
    const val PROP_P3_PICTURE_PROFILE = 0xD23F
    const val PROP_P3_CREATIVE_STYLE = 0xD240

    // ---- Sony event codes ----
    const val EVENT_SONY_OBJECT_ADDED = 0xC201
    const val EVENT_SONY_OBJECT_REMOVED = 0xC202
    const val EVENT_SONY_DEVICE_PROP_CHANGED = 0xC203
    const val EVENT_SONY_CAPTURED_EVENT = 0xC206
    const val EVENT_SONY_OPERATION_RESULT = 0xC222
    const val EVENT_SONY_AF_STATUS = 0xC223
    const val EVENT_SONY_MOVIE_REC_OPERATIONS_RESULT = 0xC224

    // ---- Standard PTP response codes ----
    const val RESPONSE_OK = 0x2001
    const val RESPONSE_GENERAL_ERROR = 0x2002
    const val RESPONSE_SESSION_NOT_OPEN = 0x2003
    const val RESPONSE_INVALID_TRANSACTION_ID = 0x2004
    const val RESPONSE_OPERATION_NOT_SUPPORTED = 0x2005
    const val RESPONSE_PARAMETER_NOT_SUPPORTED = 0x2006
    const val RESPONSE_INCOMPLETE_TRANSFER = 0x2007
    const val RESPONSE_INVALID_STORAGE_ID = 0x2008
    const val RESPONSE_INVALID_OBJECT_HANDLE = 0x2009
    const val RESPONSE_DEVICE_PROP_NOT_SUPPORTED = 0x200A
    const val RESPONSE_INVALID_OBJECT_FORMAT_CODE = 0x200B
    const val RESPONSE_STORE_FULL = 0x200C
    const val RESPONSE_OBJECT_WRITE_PROTECTED = 0x200D
    const val RESPONSE_STORE_READ_ONLY = 0x200E
    const val RESPONSE_ACCESS_DENIED = 0x200F
    const val RESPONSE_NO_THUMBNAIL_PRESENT = 0x2010
    const val RESPONSE_SELF_TEST_FAILED = 0x2011
    const val RESPONSE_PARTIAL_DELETION = 0x2012
    const val RESPONSE_STORE_NOT_AVAILABLE = 0x2013
    const val RESPONSE_SPECIFICATION_BY_FORMAT_UNSUPPORTED = 0x2014
    const val RESPONSE_NO_VALID_OBJECT_INFO = 0x2015
    const val RESPONSE_INVALID_CODE_FORMAT = 0x2016
    const val RESPONSE_UNKNOWN_VENDOR_CODE = 0x2017
    const val RESPONSE_CAPTURE_ALREADY_TERMINATED = 0x2018
    const val RESPONSE_DEVICE_BUSY = 0x2019
    const val RESPONSE_INVALID_PARENT_OBJECT = 0x201A
    const val RESPONSE_INVALID_DEVICE_PROP_FORMAT = 0x201B
    const val RESPONSE_INVALID_DEVICE_PROP_VALUE = 0x201C
    const val RESPONSE_INVALID_PARAMETER = 0x201D
    const val RESPONSE_SESSION_ALREADY_OPEN = 0x201E
    const val RESPONSE_TRANSACTION_CANCELLED = 0x201F
    const val RESPONSE_SPECIFICATION_OF_DESTINATION_UNSUPPORTED = 0x2020

    // ---- PTP device property codes (PIMA 15740 standard) ----
    const val PROP_BATTERY_LEVEL = 0x5001
    const val PROP_FUNCTIONAL_MODE = 0x5002
    const val PROP_IMAGE_FORMAT = 0x5003
    const val PROP_CAPTURE_STATUS = 0x5004
    const val PROP_WHITE_BALANCE = 0x5005
    const val PROP_F_NUMBER = 0x5007
    const val PROP_FOCAL_LENGTH = 0x5008
    const val PROP_FOCUS_MODE = 0x5009
    const val PROP_EXPOSURE_METERING_MODE = 0x500A
    const val PROP_FLASH_MODE = 0x500C
    const val PROP_EXPOSURE_TIME = 0x500D
    const val PROP_EXPOSURE_PROGRAM_MODE = 0x500E
    const val PROP_EXPOSURE_INDEX = 0x500F
    const val PROP_EXPOSURE_BIAS_COMPENSATION = 0x5010
    const val PROP_DATETIME = 0x5011
    const val PROP_CAPTURE_DELAY = 0x5012
    const val PROP_STILL_CAPTURE_MODE = 0x5013
    const val PROP_IMAGE_SIZE = 0x501C
    const val PROP_COMPRESSION_SETTING = 0x501D

    // ---- PTP data types (from the data phase) ----
    const val TYPE_UNDEFINED = 0x0000
    const val TYPE_INT8 = 0x0001
    const val TYPE_UINT8 = 0x0002
    const val TYPE_INT16 = 0x0003
    const val TYPE_UINT16 = 0x0004
    const val TYPE_INT32 = 0x0005
    const val TYPE_UINT32 = 0x0006
    const val TYPE_INT64 = 0x0007
    const val TYPE_UINT64 = 0x0008
    const val TYPE_INT128 = 0x0009
    const val TYPE_UINT128 = 0x000A
    const val TYPE_AINT8 = 0x4001
    const val TYPE_AUINT8 = 0x4002
    const val TYPE_AINT16 = 0x4003
    const val TYPE_AUINT16 = 0x4004
    const val TYPE_AINT32 = 0x4005
    const val TYPE_AUINT32 = 0x4006
    const val TYPE_AINT64 = 0x4007
    const val TYPE_AUINT64 = 0x4008
    const val TYPE_AINT128 = 0x4009
    const val TYPE_AUINT128 = 0x400A
    const val TYPE_STRING = 0xFFFF

    /** Human readable label for a PTP response code (for logging). */
    fun responseName(code: Int): String = when (code) {
        RESPONSE_OK -> "OK"
        RESPONSE_GENERAL_ERROR -> "GeneralError"
        RESPONSE_SESSION_NOT_OPEN -> "SessionNotOpen"
        RESPONSE_INVALID_TRANSACTION_ID -> "InvalidTransactionId"
        RESPONSE_OPERATION_NOT_SUPPORTED -> "OperationNotSupported"
        RESPONSE_PARAMETER_NOT_SUPPORTED -> "ParameterNotSupported"
        RESPONSE_INCOMPLETE_TRANSFER -> "IncompleteTransfer"
        RESPONSE_INVALID_STORAGE_ID -> "InvalidStorageId"
        RESPONSE_INVALID_OBJECT_HANDLE -> "InvalidObjectHandle"
        RESPONSE_DEVICE_PROP_NOT_SUPPORTED -> "DevicePropNotSupported"
        RESPONSE_INVALID_OBJECT_FORMAT_CODE -> "InvalidObjectFormatCode"
        RESPONSE_STORE_FULL -> "StoreFull"
        RESPONSE_OBJECT_WRITE_PROTECTED -> "ObjectWriteProtected"
        RESPONSE_STORE_READ_ONLY -> "StoreReadOnly"
        RESPONSE_ACCESS_DENIED -> "AccessDenied"
        RESPONSE_NO_THUMBNAIL_PRESENT -> "NoThumbnailPresent"
        RESPONSE_DEVICE_BUSY -> "DeviceBusy"
        RESPONSE_INVALID_DEVICE_PROP_VALUE -> "InvalidDevicePropValue"
        RESPONSE_INVALID_PARAMETER -> "InvalidParameter"
        RESPONSE_SESSION_ALREADY_OPEN -> "SessionAlreadyOpen"
        RESPONSE_TRANSACTION_CANCELLED -> "TransactionCancelled"
        else -> "0x${code.toString(16)}"
    }
}

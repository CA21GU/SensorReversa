package com.example.sensorreversa.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.BluetoothLeScanner
import android.content.Context
import android.os.Build
import java.util.UUID

class SensorBluetoothManager(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onMeasurement: (String) -> Unit
) {

    private val appContext = context.applicationContext

    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE)
                as BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter? =
        bluetoothManager.adapter

    private var gatt: BluetoothGatt? = null
    private var scanner: BluetoothLeScanner? = null

    var isConnected = false
        private set

    var isScanning = false
        private set

    companion object {

        const val DEVICE_NAME = "SensorReversa"

        val SERVICE_UUID: UUID = UUID.fromString(
            "12345678-1234-1234-1234-1234567890ab"
        )

        val SENSOR_UUID: UUID = UUID.fromString(
            "abcd1234-5678-1234-5678-1234567890ab"
        )

        val CCCD_UUID: UUID = UUID.fromString(
            "00002902-0000-1000-8000-00805f9b34fb"
        )
    }

    // =================================
    // BUSCAR ARDUINO
    // =================================

    @SuppressLint("MissingPermission")
    fun startScan() {

        if (bluetoothAdapter == null) {
            onStatus("Bluetooth no disponible")
            return
        }

        if (!bluetoothAdapter.isEnabled) {
            onStatus("Activa Bluetooth en tu teléfono")
            return
        }

        scanner = bluetoothAdapter.bluetoothLeScanner

        if (scanner == null) {
            onStatus("No se pudo iniciar el escáner BLE")
            return
        }

        try {

            onStatus("Buscando SensorReversa...")

            isScanning = true

            scanner?.startScan(scanCallback)

        } catch (error: SecurityException) {

            isScanning = false

            onStatus("Permiso Bluetooth no concedido")
        }
    }

    private val scanCallback = object : ScanCallback() {

        @SuppressLint("MissingPermission")
        override fun onScanResult(
            callbackType: Int,
            result: ScanResult
        ) {

            val deviceName = result.scanRecord?.deviceName
                ?: try {
                    result.device.name
                } catch (error: SecurityException) {
                    null
                }

            if (deviceName == DEVICE_NAME) {

                stopScan()

                onStatus("Arduino encontrado. Conectando...")

                try {

                    gatt = result.device.connectGatt(
                        appContext,
                        false,
                        gattCallback,
                        BluetoothDevice.TRANSPORT_LE
                    )

                } catch (error: SecurityException) {

                    onStatus("No se pudo conectar al Arduino")
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {

            isScanning = false

            onStatus("Error de búsqueda BLE: $errorCode")
        }
    }

    // =================================
    // DETENER BUSQUEDA
    // =================================

    @SuppressLint("MissingPermission")
    fun stopScan() {

        try {
            scanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
        }

        isScanning = false
    }

    // =================================
    // CONEXION GATT
    // =================================

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(
            bluetoothGatt: BluetoothGatt,
            status: Int,
            newState: Int
        ) {

            if (status != BluetoothGatt.GATT_SUCCESS) {

                isConnected = false

                onStatus("Error de conexión GATT: $status")

                bluetoothGatt.close()

                return
            }

            when (newState) {

                BluetoothProfile.STATE_CONNECTED -> {

                    isConnected = true

                    onStatus("Conectado. Buscando servicios...")

                    bluetoothGatt.discoverServices()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {

                    isConnected = false

                    onStatus("Arduino desconectado")

                    bluetoothGatt.close()
                }
            }
        }

        // =================================
        // DESCUBRIR SERVICIOS
        // =================================

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(
            bluetoothGatt: BluetoothGatt,
            status: Int
        ) {

            if (status != BluetoothGatt.GATT_SUCCESS) {
                onStatus("Error al descubrir servicios BLE")
                return
            }

            val service = bluetoothGatt.getService(
                SERVICE_UUID
            )

            if (service == null) {
                onStatus("No se encontró el servicio SensorReversa")
                return
            }

            val characteristic = service.getCharacteristic(
                SENSOR_UUID
            )

            if (characteristic == null) {
                onStatus("No se encontró la característica de medición")
                return
            }

            val admiteNotificaciones =
                characteristic.properties and
                        BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0

            if (!admiteNotificaciones) {
                onStatus("La característica no admite notificaciones")
                return
            }

            val activado =
                bluetoothGatt.setCharacteristicNotification(
                    characteristic,
                    true
                )

            if (!activado) {
                onStatus("No se pudieron activar las notificaciones")
                return
            }

            val descriptor = characteristic.getDescriptor(
                CCCD_UUID
            )

            if (descriptor == null) {
                onStatus("No se encontró el descriptor BLE")
                return
            }

            try {

                if (Build.VERSION.SDK_INT >= 33) {

                    val resultado = bluetoothGatt.writeDescriptor(
                        descriptor,
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    )

                    if (resultado != BluetoothStatusCodes.SUCCESS) {
                        onStatus("No se pudo activar la recepción BLE")
                    }

                } else {

                    @Suppress("DEPRECATION")
                    descriptor.value =
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE

                    @Suppress("DEPRECATION")
                    val iniciado =
                        bluetoothGatt.writeDescriptor(descriptor)

                    if (!iniciado) {
                        onStatus("No se pudo configurar la notificación BLE")
                    }
                }

            } catch (error: SecurityException) {

                onStatus("Falta permiso para configurar Bluetooth")
            }
        }

        // =================================
        // CONFIRMAR NOTIFICACIONES
        // =================================

        override fun onDescriptorWrite(
            bluetoothGatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {

            if (descriptor.uuid == CCCD_UUID &&
                status == BluetoothGatt.GATT_SUCCESS
            ) {

                onStatus("Conectado. Recibiendo mediciones")

            } else if (descriptor.uuid == CCCD_UUID) {

                onStatus("Error al habilitar las notificaciones")
            }
        }

        // =================================
        // RECIBIR DATOS ANDROID 13+
        // =================================

        override fun onCharacteristicChanged(
            bluetoothGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {

            if (characteristic.uuid == SENSOR_UUID) {

                val mensaje = value.toString(Charsets.UTF_8)

                onMeasurement(mensaje)
            }
        }

        // =================================
        // COMPATIBILIDAD ANDROID ANTERIOR
        // =================================

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            bluetoothGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {

            if (characteristic.uuid == SENSOR_UUID) {

                val mensaje = characteristic.value
                    ?.toString(Charsets.UTF_8)

                if (mensaje != null) {
                    onMeasurement(mensaje)
                }
            }
        }
    }

    // =================================
    // DESCONECTAR
    // =================================

    @SuppressLint("MissingPermission")
    fun disconnect() {

        stopScan()

        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: SecurityException) {
        }

        gatt = null

        isConnected = false

        onStatus("Desconectado")
    }
}
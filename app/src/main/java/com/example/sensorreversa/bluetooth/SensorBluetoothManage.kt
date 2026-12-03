
package com.example.sensorreversa.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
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

    // Caracteristica para enviar comandos
    private var commandCharacteristic:
            BluetoothGattCharacteristic? = null

    var isConnected = false
        private set

    var isScanning = false
        private set

    var isReady = false
        private set

    companion object {

        const val DEVICE_NAME = "SensorReversa"

        val SERVICE_UUID = UUID.fromString(
            "12345678-1234-1234-1234-1234567890ab"
        )

        val SENSOR_UUID = UUID.fromString(
            "abcd1234-5678-1234-5678-1234567890ab"
        )

        val COMMAND_UUID = UUID.fromString(
            "bcde1234-5678-1234-5678-1234567890ab"
        )

        val CCCD_UUID = UUID.fromString(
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

            val deviceName =
                result.scanRecord?.deviceName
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
                isReady = false
                commandCharacteristic = null

                onStatus("Error de conexión GATT: $status")

                bluetoothGatt.close()
                return
            }

            when (newState) {

                BluetoothProfile.STATE_CONNECTED -> {

                    isConnected = true
                    isReady = false

                    onStatus("Conectado. Buscando servicios...")

                    bluetoothGatt.discoverServices()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {

                    isConnected = false
                    isReady = false
                    commandCharacteristic = null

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

            // Característica de mediciones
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

            // Característica de comandos
            val command = service.getCharacteristic(
                COMMAND_UUID
            )

            if (command == null) {
                onStatus("No se encontró la característica de comandos")
                return
            }

            val admiteEscritura =
                command.properties and
                        BluetoothGattCharacteristic.PROPERTY_WRITE != 0

            if (!admiteEscritura) {
                onStatus("La característica no permite escritura")
                return
            }

            commandCharacteristic = command

            // Activar notificaciones de las mediciones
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

                    val resultado =
                        bluetoothGatt.writeDescriptor(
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
                        onStatus("No se pudieron configurar las notificaciones")
                    }
                }

            } catch (error: SecurityException) {

                onStatus("Falta permiso Bluetooth")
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

                isReady = true

                onStatus("Conectado. Recibiendo mediciones")

            } else if (descriptor.uuid == CCCD_UUID) {

                isReady = false

                onStatus("Error al habilitar las notificaciones")
            }
        }

        // =================================
        // CONFIRMAR ENVIO DE COMANDOS
        // =================================

        override fun onCharacteristicWrite(
            bluetoothGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {

            if (characteristic.uuid == COMMAND_UUID) {

                if (status == BluetoothGatt.GATT_SUCCESS) {
                    onStatus("Comando recibido por Bluetooth")
                } else {
                    onStatus("Error al escribir comando: $status")
                }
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
        // COMPATIBILIDAD ANTERIOR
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

    // =====================================
    // ENVIAR COMANDOS AL ARDUINO
    // =====================================

    @SuppressLint("MissingPermission")
    fun sendCommand(command: String): Boolean {

        val bluetoothGatt = gatt
        val characteristic = commandCharacteristic

        if (!isConnected ||
            !isReady ||
            bluetoothGatt == null ||
            characteristic == null
        ) {

            onStatus("Arduino no está preparado")
            return false
        }

        val value = command.toByteArray(Charsets.UTF_8)

        return try {

            if (Build.VERSION.SDK_INT >= 33) {

                val resultado =
                    bluetoothGatt.writeCharacteristic(
                        characteristic,
                        value,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    )

                if (resultado != BluetoothStatusCodes.SUCCESS) {
                    onStatus("Error al enviar comando: $resultado")
                    false
                } else {
                    true
                }

            } else {

                @Suppress("DEPRECATION")
                characteristic.writeType =
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

                @Suppress("DEPRECATION")
                characteristic.value = value

                @Suppress("DEPRECATION")
                val iniciado =
                    bluetoothGatt.writeCharacteristic(characteristic)

                if (!iniciado) {
                    onStatus("No se pudo enviar el comando")
                }

                iniciado
            }

        } catch (error: SecurityException) {

            onStatus("Permiso Bluetooth no concedido")
            false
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
        isReady = false

        commandCharacteristic = null

        onStatus("Desconectado")
    }
}

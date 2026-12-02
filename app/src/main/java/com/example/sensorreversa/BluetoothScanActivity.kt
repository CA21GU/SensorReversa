package com.example.sensorreversa

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class BluetoothScanActivity : AppCompatActivity() {

    private var bluetoothAdapter: BluetoothAdapter? = null

    private lateinit var txtStatus: TextView
    private lateinit var btnScan: Button
    private lateinit var listDevices: ListView

    private lateinit var listAdapter: ArrayAdapter<String>

    private val devices = linkedMapOf<String, BluetoothDevice>()

    private val deviceNames = mutableListOf<String>()

    private var scanning = false

    companion object {
        private const val REQUEST_BLUETOOTH = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_bluetooth)

        txtStatus = findViewById(R.id.txtBluetoothStatus)
        btnScan = findViewById(R.id.btnScan)
        listDevices = findViewById(R.id.listDevices)

        // Obtener el adaptador Bluetooth
        val manager = getSystemService(
            Context.BLUETOOTH_SERVICE
        ) as BluetoothManager

        bluetoothAdapter = manager.adapter

        // Configurar la lista
        listAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            deviceNames
        )

        listDevices.adapter = listAdapter

        // Botón buscar
        btnScan.setOnClickListener {

            if (scanning) {
                stopScan()
            } else {
                checkPermissionsAndScan()
            }
        }

        // Seleccionar dispositivo encontrado
        listDevices.setOnItemClickListener { _, _, position, _ ->

            val device = devices.values.elementAtOrNull(position)

            if (device != null) {
                txtStatus.text = getString(
                    R.string.device_selected,
                    device.address
                )
            }
        }

        // Volver al Dashboard
        findViewById<Button>(R.id.btnBack)
            .setOnClickListener {
                finish()
            }
    }

    private fun checkPermissionsAndScan() {

        val permissions = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

        val missing = permissions.filter {

            ContextCompat.checkSelfPermission(
                this,
                it
            ) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {

            requestPermissions(
                missing.toTypedArray(),
                REQUEST_BLUETOOTH
            )

            return
        }

        if (bluetoothAdapter == null) {
            txtStatus.text = getString(
                R.string.bluetooth_no_adapter
            )
            return
        }

        if (bluetoothAdapter?.isEnabled != true) {
            txtStatus.text = getString(
                R.string.bluetooth_off
            )
            return
        }

        startScan()
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {

        val scanner = bluetoothAdapter?.bluetoothLeScanner

        if (scanner == null) {
            txtStatus.text = getString(
                R.string.bluetooth_no_adapter
            )
            return
        }

        devices.clear()
        deviceNames.clear()
        listAdapter.notifyDataSetChanged()

        try {

            scanner.startScan(scanCallback)

            scanning = true

            btnScan.text = getString(R.string.stop_scan)

            txtStatus.text = getString(
                R.string.bluetooth_scanning
            )

        } catch (error: SecurityException) {

            txtStatus.text = error.localizedMessage
                ?: getString(R.string.bluetooth_permission_denied)
        }
    }

    private val scanCallback = object : ScanCallback() {

        @SuppressLint("MissingPermission")
        override fun onScanResult(
            callbackType: Int,
            result: ScanResult
        ) {

            val device = result.device

            val address = device.address

            val name = result.scanRecord?.deviceName
                ?: device.name
                ?: getString(R.string.ble_device_unknown)

            runOnUiThread {

                if (!devices.containsKey(address)) {

                    devices[address] = device

                    deviceNames.add(
                        "$name\n$address"
                    )

                    listAdapter.notifyDataSetChanged()
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {

            runOnUiThread {

                scanning = false

                txtStatus.text = getString(
                    R.string.bluetooth_scan_error
                )

                btnScan.text = getString(
                    R.string.scan_bluetooth
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {

        bluetoothAdapter?.bluetoothLeScanner
            ?.stopScan(scanCallback)

        scanning = false

        btnScan.text = getString(
            R.string.scan_bluetooth
        )

        txtStatus.text = "Búsqueda detenida"
    }

    @Deprecated("Usado para compatibilidad de permisos Bluetooth")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {

        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == REQUEST_BLUETOOTH) {

            if (
                grantResults.isNotEmpty() &&
                grantResults.all {
                    it == PackageManager.PERMISSION_GRANTED
                }
            ) {
                checkPermissionsAndScan()
            } else {

                txtStatus.text = getString(
                    R.string.bluetooth_permission_denied
                )
            }
        }
    }

    override fun onDestroy() {

        if (scanning) {
            stopScan()
        }

        super.onDestroy()
    }
}

package com.example.sensorreversa

import com.example.sensorreversa.data.MedicionesRepository
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sensorreversa.bluetooth.SensorBluetoothManager
import com.google.firebase.auth.FirebaseAuth

class DashboardActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    private lateinit var txtSaveStatus: TextView
    private lateinit var txtUser: TextView
    private lateinit var txtConnection: TextView
    private lateinit var txtDistance: TextView
    private lateinit var txtMode: TextView
    private lateinit var txtLed: TextView

    private lateinit var btnBluetooth: Button
    private lateinit var btnLogout: Button

    private lateinit var bleManager: SensorBluetoothManager

    // Solicitar permisos Bluetooth al usuario
    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { resultados ->

            val autorizado =
                resultados.values.all { it }

            if (autorizado) {

                bleManager.startScan()

            } else {

                txtConnection.text =
                    "Debes permitir el acceso a dispositivos cercanos"
            }
        }

    private var ultimaMedicionGuardada = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        // Validar sesión
        if (auth.currentUser == null) {

            volverLogin()
            return
        }

        setContentView(R.layout.activity_dashboard)

        // Obtener elementos de la interfaz
        txtSaveStatus = findViewById(R.id.txtSaveStatus)

        txtUser = findViewById(R.id.txtUser)

        txtConnection = findViewById(R.id.txtConnection)

        txtDistance = findViewById(R.id.txtDistance)

        txtMode = findViewById(R.id.txtMode)

        txtLed = findViewById(R.id.txtLed)

        btnBluetooth = findViewById(R.id.btnBluetooth)

        btnLogout = findViewById(R.id.btnLogout)

        // Mostrar usuario
        txtUser.text = getString(
            R.string.dashboard_user,
            auth.currentUser?.email ?: ""
        )

        // Crear administrador BLE
        bleManager = SensorBluetoothManager(
            context = this,

            onStatus = { estado ->

                runOnUiThread {

                    txtConnection.text = estado

                    btnBluetooth.text =
                        when {
                            bleManager.isConnected ->
                                "Desconectar Arduino"

                            bleManager.isScanning ->
                                "Cancelar búsqueda"

                            else ->
                                "Conectar Arduino"
                        }
                }
            },

            onMeasurement = { mensaje ->

                runOnUiThread {

                    procesarMedicion(mensaje)
                }
            }
        )

        // Conectar o desconectar Arduino
        btnBluetooth.setOnClickListener {

            if (bleManager.isConnected ||
                bleManager.isScanning
            ) {

                bleManager.disconnect()

            } else {

                solicitarPermisosBluetooth()
            }
        }

        // Cerrar sesión
        btnLogout.setOnClickListener {

            bleManager.disconnect()

            auth.signOut()

            volverLogin()
        }
    }

    // =================================
    // SOLICITAR PERMISOS
    // =================================

    private fun solicitarPermisosBluetooth() {

        val permisos = if (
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

        val btnHistory = findViewById<Button>(
            R.id.btnHistory
        )

        btnHistory.setOnClickListener {

            val intent = Intent(
                this,
                HistorialActivity::class.java
            )

            startActivity(intent)
        }

        val faltantes = permisos.filter { permiso ->

            ContextCompat.checkSelfPermission(
                this,
                permiso
            ) != PackageManager.PERMISSION_GRANTED
        }

        if (faltantes.isNotEmpty()) {

            permissionLauncher.launch(
                faltantes.toTypedArray()
            )

        } else {

            bleManager.startScan()
        }
    }

    // =================================
    // PROCESAR MEDICIONES DEL ARDUINO
    // =================================

    private fun procesarMedicion(mensaje: String) {

        // Formato esperado: 45,auto,0
        val partes = mensaje.trim().split(",")

        if (partes.size != 3) {
            return
        }

        val distancia = partes[0].toIntOrNull()

        val modo = partes[1].trim().lowercase()

        val ledEncendido = partes[2].trim() == "1"

        if (distancia == null) {
            return
        }

        // Actualizar información del LED y del modo
        txtMode.text = "Modo: ${
            if (modo == "auto") "Automático" else "Manual"
        }"

        txtLed.text = "LED: ${
            if (ledEncendido) "Encendido" else "Apagado"
        }"

        // -1 significa que no hay una medición válida
        if (distancia == -1) {

            txtDistance.text = "-- cm"

            txtConnection.text =
                "Conectado. Sin lectura válida del sensor"

            return
        }

        // Validar rango de distancia
        if (distancia !in 1..400) {
            return
        }

        // Mostrar distancia en pantalla
        txtDistance.text = "$distancia cm"


// ==================================
// GUARDAR MEDICIONES EN FIREBASE
// ==================================

        val ahora = SystemClock.elapsedRealtime()

        if (ahora - ultimaMedicionGuardada >= 1000L) {

            ultimaMedicionGuardada = ahora

            val usuarioId = auth.currentUser?.uid

            if (usuarioId == null) {

                txtSaveStatus.text = "Usuario no autenticado"
                return
            }

            txtSaveStatus.text = getString(R.string.save_sending)

            MedicionesRepository.guardarMedicion(
                uid = usuarioId,
                distancia = distancia,
                modo = modo,
                led = ledEncendido
            ) { correcto, error ->

                if (correcto) {

                    txtSaveStatus.text =
                        getString(R.string.save_ok)

                } else {

                    txtSaveStatus.text = getString(
                        R.string.save_error,
                        error ?: "Error desconocido"
                    )
                }
            }
        }

    }

    // =================================
    // VOLVER AL LOGIN
    // =================================

    private fun volverLogin() {

        val intent = Intent(
            this,
            MainActivity::class.java
        )

        startActivity(intent)

        finish()
    }

    override fun onDestroy() {

        if (::bleManager.isInitialized) {
            bleManager.disconnect()
        }

        super.onDestroy()
    }
}

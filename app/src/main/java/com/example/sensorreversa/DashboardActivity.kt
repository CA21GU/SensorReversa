
package com.example.sensorreversa

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Button
import android.widget.TextView
import android.widget.Switch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sensorreversa.bluetooth.SensorBluetoothManager
import com.example.sensorreversa.data.MedicionesRepository
import com.google.firebase.auth.FirebaseAuth

class DashboardActivity : AppCompatActivity() {

    // =====================================
    // VARIABLES PRINCIPALES
    // =====================================

    private lateinit var auth: FirebaseAuth

    private lateinit var txtSaveStatus: TextView
    private lateinit var txtUser: TextView
    private lateinit var txtConnection: TextView
    private lateinit var txtDistance: TextView
    private lateinit var txtMode: TextView
    private lateinit var txtLed: TextView

    private lateinit var btnBluetooth: Button
    private lateinit var btnLogout: Button

    // Nuevos interruptores
    private lateinit var switchMode: Switch
    private lateinit var switchLed: Switch

    private lateinit var bleManager: SensorBluetoothManager

    // Evitar comandos cuando Android actualiza los interruptores
    private var actualizandoControles = false

    // Estados confirmados por Arduino
    private var modoConfirmado = "auto"
    private var ledConfirmado = false

    private var ultimaMedicionGuardada = 0L

    // =====================================
    // SOLICITUD DE PERMISOS BLUETOOTH
    // =====================================

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { resultados ->

            val autorizado =
                resultados.isNotEmpty() &&
                        resultados.values.all { it }

            if (autorizado) {

                bleManager.startScan()

            } else {

                txtConnection.text =
                    "Debes permitir el acceso a dispositivos cercanos"
            }
        }

    // =====================================
    // ON CREATE
    // =====================================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        // Comprobar usuario
        if (auth.currentUser == null) {
            volverLogin()
            return
        }

        setContentView(R.layout.activity_dashboard)

        // =================================
        // VINCULAR ELEMENTOS XML
        // =================================

        txtSaveStatus = findViewById(R.id.txtSaveStatus)
        txtUser = findViewById(R.id.txtUser)
        txtConnection = findViewById(R.id.txtConnection)
        txtDistance = findViewById(R.id.txtDistance)
        txtMode = findViewById(R.id.txtMode)
        txtLed = findViewById(R.id.txtLed)

        btnBluetooth = findViewById(R.id.btnBluetooth)
        btnLogout = findViewById(R.id.btnLogout)

        // Vincular interruptores
        switchMode = findViewById(R.id.switchMode)
        switchLed = findViewById(R.id.switchLed)

        // =================================
        // MOSTRAR USUARIO
        // =================================

        txtUser.text = getString(
            R.string.dashboard_user,
            auth.currentUser?.email ?: ""
        )

        // =================================
        // INICIALIZAR BLUETOOTH
        // =================================

        bleManager = SensorBluetoothManager(
            context = this,

            onStatus = { estado ->

                runOnUiThread {

                    txtConnection.text = estado

                    btnBluetooth.text = when {
                        bleManager.isConnected ->
                            "Desconectar Arduino"

                        bleManager.isScanning ->
                            "Cancelar búsqueda"

                        else ->
                            "Conectar Arduino"
                    }

                    actualizarControles(
                        modoConfirmado,
                        ledConfirmado
                    )
                }
            },

            onMeasurement = { mensaje ->

                runOnUiThread {
                    procesarMedicion(mensaje)
                }
            }
        )

        // =================================
        // BOTON BLUETOOTH
        // =================================

        btnBluetooth.setOnClickListener {

            if (bleManager.isConnected ||
                bleManager.isScanning
            ) {

                bleManager.disconnect()

            } else {

                solicitarPermisosBluetooth()
            }
        }

        // =================================
        // BOTON HISTORIAL
        // =================================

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

        // =================================
        // CERRAR SESION
        // =================================

        btnLogout.setOnClickListener {

            bleManager.disconnect()

            auth.signOut()

            volverLogin()
        }

        // =================================
        // INTERRUPTOR AUTOMATICO / MANUAL
        // =================================

        switchMode.setOnCheckedChangeListener { _, activado ->

            if (actualizandoControles) {
                return@setOnCheckedChangeListener
            }

            val comando = if (activado) {
                "AUTO"
            } else {
                "MANUAL"
            }

            val enviado = enviarComando(comando)

            if (!enviado) {

                actualizarControles(
                    modoConfirmado,
                    ledConfirmado
                )
            }
        }

        // =================================
        // INTERRUPTOR ENCENDER / APAGAR LED
        // =================================

        switchLed.setOnCheckedChangeListener { _, encendido ->

            if (actualizandoControles) {
                return@setOnCheckedChangeListener
            }

            if (modoConfirmado != "manual") {

                actualizarControles(
                    modoConfirmado,
                    ledConfirmado
                )

                return@setOnCheckedChangeListener
            }

            val comando = if (encendido) {
                "LED_ON"
            } else {
                "LED_OFF"
            }

            val enviado = enviarComando(comando)

            if (!enviado) {

                actualizarControles(
                    modoConfirmado,
                    ledConfirmado
                )
            }
        }

        // Estado inicial de los controles
        actualizarControles(
            modoConfirmado,
            ledConfirmado
        )
    }

    // =====================================
    // SOLICITAR PERMISOS BLUETOOTH
    // =====================================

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

    // =====================================
    // ENVIAR COMANDOS AL ARDUINO
    // =====================================

    private fun enviarComando(comando: String): Boolean {

        if (!bleManager.isConnected ||
            !bleManager.isReady
        ) {

            txtConnection.text =
                "Primero debes conectar Arduino"

            return false
        }

        val enviado = bleManager.sendCommand(comando)

        if (enviado) {

            txtConnection.text =
                "Comando enviado: $comando"

        } else {

            txtConnection.text =
                "No se pudo enviar el comando"
        }

        return enviado
    }

    // =====================================
    // ACTUALIZAR INTERRUPTORES
    // =====================================

    private fun actualizarControles(
        modo: String,
        led: Boolean
    ) {

        modoConfirmado = modo
        ledConfirmado = led

        actualizandoControles = true

        // Modo automático / manual
        switchMode.isChecked = (modo == "auto")

        // Estado del LED
        switchLed.isChecked = led

        // Habilitar controles según conexión
        val conectado =
            bleManager.isConnected && bleManager.isReady

        switchMode.isEnabled = conectado

        // El LED solamente puede controlarse en modo manual
        switchLed.isEnabled =
            conectado && modo == "manual"

        actualizandoControles = false
    }

    // =====================================
    // RECIBIR MEDICIONES DEL ARDUINO
    // =====================================

    private fun procesarMedicion(mensaje: String) {

        // Formato: 45,auto,0
        val partes = mensaje.trim().split(",")

        if (partes.size != 3) {
            return
        }

        val distancia = partes[0].trim().toIntOrNull()

        val modo = partes[1].trim().lowercase()

        val estadoLed = partes[2].trim()

        if (distancia == null) {
            return
        }

        if (modo != "auto" && modo != "manual") {
            return
        }

        if (estadoLed != "0" && estadoLed != "1") {
            return
        }

        val ledEncendido = estadoLed == "1"

        // Mostrar información del sensor
        txtMode.text = "Modo: ${
            if (modo == "auto") "Automático" else "Manual"
        }"

        txtLed.text = "LED: ${
            if (ledEncendido) "Encendido" else "Apagado"
        }"

        // Actualizar interruptores con los datos de Arduino
        actualizarControles(
            modo,
            ledEncendido
        )

        // Sensor sin lectura válida
        if (distancia == -1) {

            txtDistance.text = "-- cm"

            txtConnection.text =
                "Conectado. Sin lectura válida del sensor"

            return
        }

        // Validar distancia
        if (distancia !in 1..400) {
            return
        }

        // Actualizar distancia en pantalla
        txtDistance.text = "$distancia cm"

        // =================================
        // GUARDAR EN FIREBASE
        // =================================

        val ahora = SystemClock.elapsedRealtime()

        if (ahora - ultimaMedicionGuardada >= 1000L) {

            ultimaMedicionGuardada = ahora

            val usuarioId = auth.currentUser?.uid

            if (usuarioId == null) {

                txtSaveStatus.text =
                    "Usuario no autenticado"

                return
            }

            txtSaveStatus.text =
                getString(R.string.save_sending)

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

    // =====================================
    // VOLVER AL LOGIN
    // =====================================

    private fun volverLogin() {

        val intent = Intent(
            this,
            MainActivity::class.java
        )

        startActivity(intent)

        finish()
    }

    // =====================================
    // DESTRUIR ACTIVIDAD
    // =====================================

    override fun onDestroy() {

        if (::bleManager.isInitialized) {
            bleManager.disconnect()
        }

        super.onDestroy()
    }
}

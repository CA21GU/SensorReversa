
package com.example.sensorreversa

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.sensorreversa.data.MedicionesRepository
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Locale

class HistorialActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    private lateinit var txtStatus: TextView
    private lateinit var listHistory: ListView

    private lateinit var adapter: ArrayAdapter<String>

    private val registros = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        if (auth.currentUser == null) {
            finish()
            return
        }

        setContentView(R.layout.activity_historial)

        txtStatus = findViewById(R.id.txtHistoryStatus)
        listHistory = findViewById(R.id.listHistory)

        adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            registros
        )

        listHistory.adapter = adapter

        findViewById<Button>(R.id.btnRefreshHistory)
            .setOnClickListener {
                cargarHistorial()
            }

        findViewById<Button>(R.id.btnBackHistory)
            .setOnClickListener {
                finish()
            }

        cargarHistorial()
    }

    private fun cargarHistorial() {

        val uid = auth.currentUser?.uid

        if (uid == null) {
            txtStatus.text = "Usuario no autenticado"
            return
        }

        txtStatus.text = "Consultando Firebase..."

        MedicionesRepository.obtenerHistorial(uid) {
                mediciones, error ->

            if (error != null) {

                txtStatus.text = "Error: $error"
                return@obtenerHistorial
            }

            registros.clear()

            val formato = SimpleDateFormat(
                "dd/MM/yyyy HH:mm:ss",
                Locale.getDefault()
            )

            for (medicion in mediciones) {

                val fecha = medicion.fecha?.let {
                    formato.format(it)
                } ?: "Fecha pendiente"

                val modo = if (medicion.modo == "auto") {
                    "Automático"
                } else {
                    "Manual"
                }

                val led = if (medicion.ledEncendido) {
                    "Encendido"
                } else {
                    "Apagado"
                }

                registros.add(
                    "Fecha: $fecha\n" +
                            "Distancia: ${medicion.distanciaCm} cm\n" +
                            "Modo: $modo\n" +
                            "LED: $led"
                )
            }

            if (registros.isEmpty()) {

                registros.add(
                    getString(R.string.history_empty)
                )
            }

            adapter.notifyDataSetChanged()

            txtStatus.text =
                "Registros encontrados: ${mediciones.size}"
        }
    }
}

package com.example.sensorreversa.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.Date

data class Medicion(
    val distanciaCm: Int,
    val modo: String,
    val ledEncendido: Boolean,
    val fecha: Date?
)

object MedicionesRepository {

    private val db = FirebaseFirestore.getInstance()

    // ==================================
    // GUARDAR UNA MEDICION
    // ==================================

    fun guardarMedicion(
        uid: String,
        distancia: Int,
        modo: String,
        led: Boolean,
        resultado: (Boolean, String?) -> Unit
    ) {

        if (uid.isBlank()) {
            resultado(false, "Usuario no autenticado")
            return
        }

        if (distancia !in 1..400) {
            resultado(false, "Distancia fuera de rango")
            return
        }

        if (modo !in listOf("auto", "manual")) {
            resultado(false, "Modo de funcionamiento inválido")
            return
        }

        val datos = hashMapOf(
            "distanciaCm" to distancia,
            "modo" to modo,
            "ledEncendido" to led,
            "fecha" to FieldValue.serverTimestamp()
        )

        db.collection("usuarios")
            .document(uid)
            .collection("mediciones")
            .add(datos)
            .addOnSuccessListener {

                resultado(true, null)

            }
            .addOnFailureListener { error ->

                resultado(
                    false,
                    error.localizedMessage
                        ?: "Error al guardar medición"
                )
            }
    }

    // ==================================
    // RECUPERAR HISTORIAL
    // ==================================

    fun obtenerHistorial(
        uid: String,
        resultado: (List<Medicion>, String?) -> Unit
    ) {

        db.collection("usuarios")
            .document(uid)
            .collection("mediciones")
            .orderBy(
                "fecha",
                Query.Direction.DESCENDING
            )
            .limit(50)
            .get()
            .addOnSuccessListener { documentos ->

                val lista = documentos.documents.mapNotNull { documento ->

                    val distancia = documento
                        .getLong("distanciaCm")
                        ?.toInt()
                        ?: return@mapNotNull null

                    val modo = documento
                        .getString("modo")
                        ?: "auto"

                    val led = documento
                        .getBoolean("ledEncendido")
                        ?: false

                    val fecha = documento
                        .getTimestamp("fecha")
                        ?.toDate()

                    Medicion(
                        distanciaCm = distancia,
                        modo = modo,
                        ledEncendido = led,
                        fecha = fecha
                    )
                }

                resultado(lista, null)
            }
            .addOnFailureListener { error ->

                resultado(
                    emptyList(),
                    error.localizedMessage
                        ?: "No se pudo recuperar el historial"
                )
            }
    }
}

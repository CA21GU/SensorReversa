
package com.example.sensorreversa

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    private lateinit var edtEmail: EditText
    private lateinit var edtPassword: EditText

    private lateinit var btnLogin: Button
    private lateinit var btnRegister: Button

    private lateinit var txtMessage: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        // Comprobar si existe una sesión iniciada
        if (auth.currentUser != null) {
            abrirPanel()
            return
        }

        setContentView(R.layout.activity_main)

        // Vincular elementos XML
        edtEmail = findViewById(R.id.edtEmail)
        edtPassword = findViewById(R.id.edtPassword)

        btnLogin = findViewById(R.id.btnLogin)
        btnRegister = findViewById(R.id.btnRegister)

        txtMessage = findViewById(R.id.txtMessage)

        btnLogin.setOnClickListener {
            autenticarUsuario(false)
        }

        btnRegister.setOnClickListener {
            autenticarUsuario(true)
        }
    }

    private fun autenticarUsuario(registrar: Boolean) {

        val correo = edtEmail.text.toString().trim()
        val clave = edtPassword.text.toString()

        txtMessage.text = ""

        if (correo.isEmpty() || clave.isEmpty()) {
            txtMessage.text = "Completa todos los campos"
            return
        }

        if (registrar && clave.length < 6) {
            txtMessage.text =
                "La contraseña debe tener al menos 6 caracteres"
            return
        }

        val tarea = if (registrar) {

            auth.createUserWithEmailAndPassword(
                correo,
                clave
            )

        } else {

            auth.signInWithEmailAndPassword(
                correo,
                clave
            )
        }

        tarea.addOnCompleteListener(this) { resultado ->

            if (resultado.isSuccessful) {

                // Abrir el panel principal
                abrirPanel()

            } else {

                txtMessage.text =
                    resultado.exception?.localizedMessage
                        ?: "Error de autenticación"
            }
        }
    }

    private fun abrirPanel() {

        val intent = Intent(
            this,
            DashboardActivity::class.java
        )

        startActivity(intent)
        finish()
    }
}

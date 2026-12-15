package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MenuRfid : AppCompatActivity() {

    private lateinit var botonIngresar: Button
    private lateinit var botonListar: Button

    override fun onResume() {
        super.onResume()
        aplicarPermisosRol()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_menu_rfid)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        botonIngresar = findViewById(R.id.botonIngresarRfid)
        botonListar = findViewById(R.id.botonListarRfid)

        aplicarPermisosRol()

        botonIngresar.setOnClickListener {
            startActivity(Intent(this, RegistroRfid::class.java))
        }

        botonListar.setOnClickListener {
            startActivity(Intent(this, ListarRfid::class.java))
        }
    }

    private fun aplicarPermisosRol() {
        val rol = SesionShark.getRol(this)
        if (rol.equals("OPERADOR", ignoreCase = true)) {
            // Operador no puede registrar nuevas tarjetas RFID
            botonIngresar.visibility = View.GONE
        } else {
            botonIngresar.visibility = View.VISIBLE
        }
    }
}

package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

private lateinit var botonCrud: Button

private lateinit var botonDesarrollador: Button

private lateinit var botonSensor: Button

class MenuPrincipal : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_menu_principal)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        botonCrud = findViewById(R.id.botonCrud)
        botonDesarrollador = findViewById(R.id.botonDesarrollador)
        botonSensor = findViewById(R.id.botonSensor)

        botonCrud.setOnClickListener {
            val intent = Intent(this, MenuUsuarios::class.java)
            startActivity(intent)
        }

        botonDesarrollador.setOnClickListener {
            val intent = Intent(this, Desarrollador::class.java)
            startActivity(intent)
        }

        botonSensor.setOnClickListener {
            val intent = Intent(this, Sensores::class.java)
            startActivity(intent)
        }

    }
}
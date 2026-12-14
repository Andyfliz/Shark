package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MenuPrincipal : AppCompatActivity() {

    private lateinit var botonCrud: Button
    private lateinit var botonSensor: Button
    private lateinit var botonDeptos: Button
    private lateinit var botonHistorial: Button
    private lateinit var botonBarra: Button
    private lateinit var botonDesarrollador: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_menu_principal)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Programar sincronización automática en segundo plano al entrar al menú principal
        try {
            Sincronizacion.programar(applicationContext)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        botonCrud = findViewById(R.id.botonCrud)
        botonSensor = findViewById(R.id.botonSensor)
        botonDeptos = findViewById(R.id.botonDeptos)
        botonHistorial = findViewById(R.id.botonHistorial)
        botonBarra = findViewById(R.id.botonBarra)
        botonDesarrollador = findViewById(R.id.botonDesarrollador)

        botonCrud.setOnClickListener {
            startActivity(Intent(this, MenuUsuarios::class.java))
        }

        botonSensor.setOnClickListener {
            startActivity(Intent(this, MenuRfid::class.java))
        }

        botonDeptos.setOnClickListener {
            startActivity(Intent(this, MenuDepartamentos::class.java))
        }

        botonHistorial.setOnClickListener {
            startActivity(Intent(this, HistorialAccesos::class.java))
        }

        botonBarra.setOnClickListener {
            startActivity(Intent(this, ControlBarra::class.java))
        }

        botonDesarrollador.setOnClickListener {
            startActivity(Intent(this, Desarrollador::class.java))
        }
    }
}

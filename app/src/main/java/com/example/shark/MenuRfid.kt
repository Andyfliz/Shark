package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MenuRfid : AppCompatActivity() {

    private lateinit var botonIngresar: Button
    private lateinit var botonListar: Button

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

        botonIngresar.setOnClickListener {
            startActivity(Intent(this, RegistroRfid::class.java))
        }

        botonListar.setOnClickListener {
            startActivity(Intent(this, ListarRfid::class.java))
        }
    }
}

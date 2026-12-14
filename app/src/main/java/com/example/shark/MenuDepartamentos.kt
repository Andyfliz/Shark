package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MenuDepartamentos : AppCompatActivity() {

    private lateinit var botonIngresar: Button
    private lateinit var botonListar: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_menu_departamentos)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        botonIngresar = findViewById(R.id.botonIngresarDeptoMenu)
        botonListar = findViewById(R.id.botonListarDeptoMenu)

        botonIngresar.setOnClickListener {
            startActivity(Intent(this, RegistroDepto::class.java))
        }

        botonListar.setOnClickListener {
            startActivity(Intent(this, ListarDepto::class.java))
        }
    }
}

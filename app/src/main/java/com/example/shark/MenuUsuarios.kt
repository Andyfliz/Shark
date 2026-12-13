package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

private lateinit var botonIngresarUsuarios: Button

private lateinit var botonListarUsuarios: Button

class MenuUsuarios : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_menu_usuarios)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }


        botonIngresarUsuarios = findViewById(R.id.botonIngresarUsuarios)
        botonListarUsuarios = findViewById(R.id.botonListarUsuarios)

        botonIngresarUsuarios.setOnClickListener {
            val intent = Intent(this, RegistroCrud::class.java)
            startActivity(intent)
        }

        botonListarUsuarios.setOnClickListener {
            val intent = Intent(this, Listar::class.java)
            startActivity(intent)
        }
    }
}
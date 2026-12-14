package com.example.shark

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity

class Departamentos : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Redirige al nuevo módulo de listado de departamentos estructurado
        startActivity(Intent(this, ListarDepto::class.java))
        finish()
    }
}

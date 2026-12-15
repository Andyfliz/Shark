package com.example.shark

import android.content.Context

object SesionShark {
    private const val PREF_NAME = "SharkSession"
    private const val KEY_EMAIL = "email"
    private const val KEY_NOMBRE = "nombre"
    private const val KEY_ROL = "rol" // "SUPER_ADMIN", "ADMIN", "OPERADOR"
    private const val KEY_DEPTO = "departamento" // e.g. "101", "TODOS"

    fun guardarSesion(context: Context, email: String, nombre: String = "", rol: String = "ADMIN", departamento: String = "TODOS") {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val determinedRol = when {
            email.contains("super", ignoreCase = true) || email.contains("root", ignoreCase = true) -> "SUPER_ADMIN"
            email.contains("operador", ignoreCase = true) || email.contains("op@", ignoreCase = true) -> "OPERADOR"
            else -> rol
        }
        val determinedDepto = if (determinedRol == "SUPER_ADMIN") "TODOS" else departamento

        prefs.edit().apply {
            putString(KEY_EMAIL, email)
            putString(KEY_NOMBRE, nombre)
            putString(KEY_ROL, determinedRol)
            putString(KEY_DEPTO, determinedDepto)
            apply()
        }
    }

    fun getEmail(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_EMAIL, "") ?: ""
    }

    fun getRol(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ROL, "ADMIN") ?: "ADMIN"
    }

    fun getDepartamento(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_DEPTO, "TODOS") ?: "TODOS"
    }

    fun limpiar(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}

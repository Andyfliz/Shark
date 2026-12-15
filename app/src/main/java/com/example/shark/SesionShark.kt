package com.example.shark

import android.content.Context

object SesionShark {
    private const val PREF_NAME = "SharkSession"
    private const val KEY_EMAIL = "email"
    private const val KEY_NOMBRE = "nombre"
    private const val KEY_ROL = "rol"
    private const val KEY_DEPTO = "departamento"

    fun guardarSesion(context: Context, email: String, nombre: String = "", rol: String = "ADMIN", departamento: String = "ADMIN") {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val determinedRol = if (email.contains("operador", ignoreCase = true) || email.contains("op@", ignoreCase = true)) {
            "OPERADOR"
        } else {
            rol
        }
        val determinedDepto = if (determinedRol == "OPERADOR" && departamento == "ADMIN") "101" else departamento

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
        return prefs.getString(KEY_DEPTO, "ADMIN") ?: "ADMIN"
    }

    fun limpiar(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}

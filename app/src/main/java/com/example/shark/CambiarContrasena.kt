package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException
import org.json.JSONObject

class CambiarContrasena : AppCompatActivity() {

    private lateinit var botonCrear: Button
    private lateinit var contrasena1: EditText
    private lateinit var contrasena2: EditText
    private lateinit var cola: RequestQueue

    // Los envía Recuperar.kt después de verificar el código
    private var correo = ""
    private var codigo = ""

    private val regex =
        Regex("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#\$%^&+=!?.*_-]).{8,}$")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_cambiar_contrasena)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        correo = intent.getStringExtra("Correo") ?: ""
        codigo = intent.getStringExtra("Codigo") ?: ""

        // Sin correo y código verificado no hay nada que cambiar
        if (correo.isEmpty() || codigo.isEmpty()) {
            irARecuperar()
            return
        }

        botonCrear = findViewById(R.id.botonCrear)
        contrasena1 = findViewById(R.id.contrasena1)
        contrasena2 = findViewById(R.id.contrasena2)
        cola = Volley.newRequestQueue(this)

        botonCrear.setOnClickListener {
            val c1 = contrasena1.text.toString().trim()
            val c2 = contrasena2.text.toString().trim()

            if (c1.isEmpty() || c2.isEmpty()) {
                errorVacio()
            } else if (c1 != c2) {
                errorCoincidencia()
            } else if (!regex.matches(c1)) {
                errorRequisitos()
            } else {
                guardarClave(c1)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::cola.isInitialized) cola.cancelAll(this)
    }

    private fun irARecuperar() {
        startActivity(Intent(this, Recuperar::class.java))
        finish()
    }

    private fun irAlLogin() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(intent)
        finish()
    }

    // Traduce un error de Volley a (título, mensaje) según lo que realmente pasó.
    private fun describirError(error: VolleyError): Pair<String, String> {
        val codigoHttp = error.networkResponse?.statusCode
        return when {
            codigoHttp == 404 ->
                "Error" to "No se encontró apicambiarclave.php en el servidor (404)."
            codigoHttp != null && codigoHttp >= 500 ->
                "Error del servidor" to "El servidor falló (error $codigoHttp). Revisa el log de PHP."
            codigoHttp != null ->
                "Error" to "El servidor respondió con el error $codigoHttp."
            error is TimeoutError ->
                "Tiempo agotado" to "El servidor tardó demasiado en responder."
            else ->
                "Sin conexión" to "No se pudo conectar con el servidor. Revisa tu conexión a internet."
        }
    }

    // ---------------- Llamada a la API ----------------

    private fun guardarClave(clave: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Guardando..."
        pDialog.setCancelable(false)
        pDialog.show()
        botonCrear.isEnabled = false

        val url = "http://52.71.146.29/apicambiarclave.php"

        val request = object : StringRequest(
            Request.Method.POST, url,

            { respuesta ->
                val estado = try {
                    JSONObject(respuesta).getString("estado")
                } catch (e: JSONException) {
                    "error"
                }

                when (estado) {
                    "ok" -> {
                        actualizarClaveLocal(clave)
                        resultado(
                            pDialog, SweetAlertDialog.SUCCESS_TYPE, "¡Éxito!",
                            "La contraseña se ha cambiado correctamente."
                        ) { irAlLogin() }
                    }
                    "clave_invalida" -> {
                        botonCrear.isEnabled = true
                        resultado(
                            pDialog, SweetAlertDialog.WARNING_TYPE, "Contraseña inválida",
                            "La contraseña debe tener al menos 8 caracteres, una mayúscula, una minúscula, un número y un carácter especial."
                        )
                    }
                    "misma_clave" -> {
                        botonCrear.isEnabled = true
                        resultado(
                            pDialog, SweetAlertDialog.WARNING_TYPE, "Contraseña repetida",
                            "La nueva contraseña no puede ser igual a la actual. Elige una diferente."
                        )
                    }
                    "expirado", "noexiste" -> {
                        resultado(
                            pDialog, SweetAlertDialog.WARNING_TYPE, "Verificación vencida",
                            "El tiempo para cambiar la contraseña terminó. Solicita un nuevo código."
                        ) { irARecuperar() }
                    }
                    else -> {
                        botonCrear.isEnabled = true
                        resultado(
                            pDialog, SweetAlertDialog.ERROR_TYPE, "Error",
                            "No se pudo cambiar la contraseña. Inténtalo nuevamente."
                        )
                    }
                }
            },

            { error ->
                error.printStackTrace()
                botonCrear.isEnabled = true
                val (titulo, mensaje) = describirError(error)
                resultado(pDialog, SweetAlertDialog.ERROR_TYPE, titulo, mensaje)
            }
        ) {
            override fun getParams(): MutableMap<String, String> = hashMapOf(
                "correo" to correo,
                "codigo" to codigo,
                "clave" to clave
            )
        }

        request.retryPolicy = DefaultRetryPolicy(8000, 0, 1f)
        request.tag = this
        cola.add(request)
    }

    // Mantiene la clave local igual a la de la nube (para el respaldo sin internet)
    private fun actualizarClaveLocal(clave: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.execSQL(
                "UPDATE USUARIOS SET CLAVE=? WHERE EMAIL=? OR EMAIL_NUBE=?",
                arrayOf<Any>(clave, correo, correo)
            )
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Convierte el diálogo de carga en un resultado
    private fun resultado(
        pDialog: SweetAlertDialog, tipo: Int, titulo: String, mensaje: String,
        alAceptar: (() -> Unit)? = null
    ) {
        pDialog.changeAlertType(tipo)
        pDialog.titleText = titulo
        pDialog.contentText = mensaje
        pDialog.confirmText = "Aceptar"
        pDialog.setConfirmClickListener { d ->
            d.dismissWithAnimation()
            alAceptar?.invoke()
        }
    }

    // ---------------- Diálogos de validación ----------------

    private fun errorVacio() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("Debe completar ambas contraseñas.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { it.dismissWithAnimation() }
            .show()
    }

    private fun errorCoincidencia() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Error")
            .setContentText("Las contraseñas no coinciden.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { it.dismissWithAnimation() }
            .show()
    }

    private fun errorRequisitos() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("La contraseña debe tener al menos 8 caracteres, una mayúscula, una minúscula, un número y un carácter especial.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { it.dismissWithAnimation() }
            .show()
    }
}
package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException

class MainActivity : AppCompatActivity() {

    private lateinit var botonIngresar: Button
    private lateinit var textRecuperarContraseña: TextView
    private lateinit var textCrearCuenta: TextView
    private lateinit var usu: EditText
    private lateinit var clave: EditText
    private lateinit var cola: RequestQueue   // cola de peticiones de Volley

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        botonIngresar = findViewById(R.id.botonIngresar)
        clave = findViewById(R.id.textContrasena)
        usu = findViewById(R.id.textCorreo)
        cola = Volley.newRequestQueue(this)

        botonIngresar.setOnClickListener {
            consultarDatos(usu.text.toString().trim(), clave.text.toString().trim())
        }

        textRecuperarContraseña = findViewById(R.id.textRecuperContraseña)

        textRecuperarContraseña.setOnClickListener {
            val intent = Intent(this, Recuperar::class.java)
            startActivity(intent)
        }

        textCrearCuenta = findViewById(R.id.textCrearCuenta)

        textCrearCuenta.setOnClickListener {
            val intent = Intent(this, Registro::class.java)
            startActivity(intent)
        }
    }

    private fun errorLogin() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("Ingrese sus credenciales para Iniciar Sesión.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorGmail() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Correo inválido")
            .setContentText("Por favor, ingresa un formato de correo válido (ejemplo@correo.com).")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun mostrarExito() {
        val correoIngresado = usu.text.toString().trim()
        val rol = if (correoIngresado.equals("andyman1704aco@gmail.com", ignoreCase = true)) {
            "SUPER_ADMIN"
        } else {
            "PENDIENTE"
        }
        val depto = if (rol == "SUPER_ADMIN") "TODOS" else "SIN_ASIGNAR"
        SesionShark.guardarSesion(this, correoIngresado, rol = rol, departamento = depto)

        val dialog = SweetAlertDialog(
            this,
            SweetAlertDialog.SUCCESS_TYPE
        )
            .setTitleText("¡Bienvenido!")
            .setContentText("Tus credenciales son correctas.")

        dialog.hideConfirmButton()
        dialog.setCancelable(false)
        dialog.show()

        Handler(Looper.getMainLooper()).postDelayed({
            dialog.dismissWithAnimation()

            val targetIntent = if (SesionShark.getRol(this).equals("PENDIENTE", ignoreCase = true)) {
                Intent(this@MainActivity, EsperaActivacion::class.java)
            } else {
                Intent(this@MainActivity, MenuPrincipal::class.java)
            }
            targetIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(targetIntent)
            finish()
        }, 1500)
    }

    private fun errorCredenciales() {
        SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
            .setTitleText("Inicio de sesión fallido")
            .setContentText("El correo o la contraseña son incorrectos.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun consultarDatos(correo: String, pass: String) {

        // Verificar que los campos no estén vacíos
        if (correo.isBlank() || pass.isBlank()) {
            errorLogin()
            return
        }

        // Verificar que el correo tenga un formato válido
        if (!android.util.Patterns.EMAIL_ADDRESS
                .matcher(correo)
                .matches()
        ) {
            errorGmail()
            return
        }

        // 1) PRIORIDAD: la nube
        val url = "http://52.71.146.29/apiconsultausu.php?usu=${
            android.net.Uri.encode(correo)
        }&pass=${android.net.Uri.encode(pass)}"

        val request = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,

            { response ->
                try {
                    val estado = response.getString("estado")

                    when (estado) {
                        // Credenciales correctas y cuenta activa
                        "1" -> {
                            val rolServidor = response.optString("rol", if (correo.equals("andyman1704aco@gmail.com", ignoreCase = true)) "SUPER_ADMIN" else "PENDIENTE")
                            val deptoServidor = response.optString("departamento", if (rolServidor == "SUPER_ADMIN") "TODOS" else "SIN_ASIGNAR")
                            SesionShark.guardarSesion(this, correo, rol = rolServidor, departamento = deptoServidor)
                            mostrarExito()
                        }

                        // Credenciales correctas, pero la cuenta está bloqueada por una recuperación de contraseña
                        "bloqueado" -> errorCuentaBloqueada()

                        // La nube no lo conoce o la clave no coincide.
                        "0" -> loginLocal(correo, pass, soloPendientes = true)

                        // Respuesta rara del servidor -> respaldo local normal
                        else -> loginLocal(correo, pass)
                    }

                } catch (e: JSONException) {
                    e.printStackTrace()
                    // Respuesta inválida del servidor -> respaldo local
                    loginLocal(correo, pass)
                }
            },

            { error ->
                error.printStackTrace()
                // Sin internet o servidor caído -> respaldo local (sin mensaje de error)
                loginLocal(correo, pass)
            }
        )

        // Espera máxima de 3 segundos y sin reintentos, para pasar rápido a la base local
        request.retryPolicy = DefaultRetryPolicy(3000, 0, 1f)

        cola.add(request)
    }

    private fun errorCuentaBloqueada() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Cuenta bloqueada")
            .setContentText("Se solicitó recuperar la contraseña de esta cuenta. Completa la recuperación para volver a ingresar.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    // 2) RESPALDO: la base de datos local del teléfono (SQLite)
    // soloPendientes = true -> solo usuarios que aún no están en la nube
    private fun loginLocal(correo: String, pass: String, soloPendientes: Boolean = false) {
        val filtro = if (soloPendientes)
            "SINCRONIZADO=${EstadoSync.PENDIENTE_CREAR}"
        else
            "SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR}"

        // Si SQLite falla por cualquier motivo, se trata como "credenciales incorrectas"
        // en vez de cerrar la aplicación.
        val existe = try {
            val helper = ConexionDbHelper(this)
            val db = helper.readableDatabase
            val c = db.rawQuery(
                "SELECT ID, ROL, DEPARTAMENTO FROM USUARIOS WHERE EMAIL=? AND CLAVE=? AND $filtro",
                arrayOf(correo, pass)
            )
            var encontrado = false
            if (c.moveToFirst()) {
                encontrado = true
                val rol = c.getString(1) ?: if (correo.equals("andyman1704aco@gmail.com", ignoreCase = true)) "SUPER_ADMIN" else "PENDIENTE"
                val depto = c.getString(2) ?: if (rol == "SUPER_ADMIN") "TODOS" else "SIN_ASIGNAR"
                SesionShark.guardarSesion(this, correo, rol = rol, departamento = depto)
            }
            c.close()
            db.close()
            encontrado
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }

        if (existe) {
            mostrarExito()
        } else {
            errorCredenciales()
        }
    }
}

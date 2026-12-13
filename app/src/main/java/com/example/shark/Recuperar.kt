package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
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
import com.android.volley.ParseError
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException

class Recuperar : AppCompatActivity() {

    private lateinit var textoCorreo: EditText
    private lateinit var codigoVerificacion: EditText   // ya existe en tu layout
    private lateinit var tvSegundos: TextView
    private lateinit var botonRecuperar: Button
    private lateinit var cola: RequestQueue
    private var temporizador: CountDownTimer? = null

    // El mismo botón hace dos cosas:
    //   false -> pide el correo y envía el código   (botón "RECUPERAR")
    //   true  -> verifica el código ingresado        (botón "VERIFICAR CÓDIGO")
    private var esperandoCodigo = false

    private var correoSolicitado = ""
    private var codigoVerificado = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_recuperar)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        textoCorreo = findViewById(R.id.textoCorreo)
        codigoVerificacion = findViewById(R.id.codigoVerificacion)
        botonRecuperar = findViewById(R.id.botonRecuperar)
        tvSegundos = findViewById(R.id.tvSegundos)
        cola = Volley.newRequestQueue(this)

        // El código solo se puede escribir después de que se envía por correo
        codigoVerificacion.isEnabled = false

        botonRecuperar.setOnClickListener {

            if (!esperandoCodigo) {
                val correo = textoCorreo.text.toString().trim()

                if (correo.isEmpty()) {
                    errorLogin()
                } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
                    errorGmail()
                } else {
                    solicitarCodigo(correo)
                }

            } else {
                val codigo = codigoVerificacion.text.toString().trim()

                if (codigo.length != 6) {
                    errorCodigo()
                } else {
                    verificarCodigo(codigo)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        temporizador?.cancel()
        cola.cancelAll(this)
    }

    private fun errorLogin() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("Por favor, ingrese su correo para verificar.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorGmail() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Correo invalido")
            .setContentText("Por favor, ingresa un formato de correo válido (ejemplo@correo.com).")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorCodigo() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Código inválido")
            .setContentText("Ingresa el código de 6 dígitos que recibiste por correo.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    // Código verificado: pasa a la pantalla para crear la nueva contraseña
    private fun mostrarExito() {

        val dialog = SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
            .setTitleText("Verificación comprobada")

        // Oculta el botón "Aceptar"
        dialog.hideConfirmButton()
        dialog.setCancelable(false)
        dialog.show()

        // Espera un momento y cambia de pantalla
        Handler(Looper.getMainLooper()).postDelayed({

            dialog.dismissWithAnimation()

            val intent = Intent(this, CambiarContrasena::class.java)
            intent.putExtra("Correo", correoSolicitado)
            intent.putExtra("Codigo", codigoVerificado)
            startActivity(intent)
            finish()

        }, 1500)
    }

    private fun dialogoCarga(titulo: String): SweetAlertDialog {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = titulo
        pDialog.setCancelable(false)
        pDialog.show()
        return pDialog
    }

    // Convierte el diálogo de carga en un resultado (éxito, advertencia o error)
    private fun resultado(pDialog: SweetAlertDialog, tipo: Int, titulo: String, mensaje: String) {
        pDialog.changeAlertType(tipo)
        pDialog.titleText = titulo
        pDialog.contentText = mensaje
        pDialog.confirmText = "Aceptar"
        pDialog.setConfirmClickListener { d ->
            d.dismissWithAnimation()
        }
    }

    // Traduce un error de Volley a (título, mensaje) según lo que realmente pasó.
    // Así "Sin conexión" solo aparece cuando de verdad no se pudo llegar al servidor.
    private fun describirError(error: VolleyError): Pair<String, String> {
        val codigo = error.networkResponse?.statusCode
        return when {
            codigo == 404 ->
                "Error" to "No se encontró la API en el servidor (error 404). Revisa que el archivo PHP esté subido."
            codigo != null && codigo >= 500 ->
                "Error del servidor" to "El servidor falló (error $codigo). Revisa el log de PHP: puede faltar PHPMailer (vendor/autoload.php)."
            codigo != null ->
                "Error" to "El servidor respondió con el error $codigo."
            error is ParseError ->
                "Respuesta inválida" to "El servidor respondió, pero no con un JSON válido. Abre la URL en el navegador para ver qué devuelve."
            error is TimeoutError ->
                "Tiempo agotado" to "El servidor tardó demasiado en responder."
            else ->
                "Sin conexión" to "No se pudo conectar con el servidor. Revisa tu conexión a internet."
        }
    }

    // ---------------- Paso 1: pedir el código por correo ----------------

    private fun solicitarCodigo(correo: String) {

        val pDialog = dialogoCarga("Enviando código...")

        // Mientras se envía no se puede volver a presionar (evita varios correos seguidos)
        botonRecuperar.isEnabled = false

        val url = "http://52.71.146.29/apirecuperar.php?correo=${android.net.Uri.encode(correo)}"

        val request = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,

            { response ->
                try {
                    when (response.getString("estado")) {
                        "ok" -> {
                            correoSolicitado = correo
                            // Se habilita el campo del código y arranca el minuto
                            mostrarEtapaCodigo()
                            resultado(
                                pDialog, SweetAlertDialog.SUCCESS_TYPE, "Código enviado",
                                "Revisa tu correo. El código es válido por 1 minuto."
                            )
                        }
                        "noexiste" -> {
                            botonRecuperar.isEnabled = true
                            resultado(
                                pDialog, SweetAlertDialog.WARNING_TYPE, "Correo no registrado",
                                "No existe una cuenta con ese correo."
                            )
                        }
                        "espera" -> {
                            botonRecuperar.isEnabled = true
                            resultado(
                                pDialog, SweetAlertDialog.WARNING_TYPE, "Código reciente",
                                "Ya se envió un código hace poco. Espera a que termine el minuto para pedir otro."
                            )
                        }
                        else -> {
                            botonRecuperar.isEnabled = true
                            resultado(
                                pDialog, SweetAlertDialog.ERROR_TYPE, "Error",
                                "No se pudo enviar el correo. Inténtalo nuevamente."
                            )
                        }
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    botonRecuperar.isEnabled = true
                    resultado(
                        pDialog, SweetAlertDialog.ERROR_TYPE, "Error",
                        "No se pudo enviar el correo. Inténtalo nuevamente."
                    )
                }
            },

            { error ->
                error.printStackTrace()
                botonRecuperar.isEnabled = true
                val (titulo, mensaje) = describirError(error)
                resultado(pDialog, SweetAlertDialog.ERROR_TYPE, titulo, mensaje)
            }
        )

        // Enviar el correo tarda varios segundos: se esperan 20 s y SIN reintentos.
        // (Con el valor por defecto, Volley reintenta y el correo se enviaría dos veces.)
        request.retryPolicy = DefaultRetryPolicy(20000, 0, 1f)
        request.tag = this
        cola.add(request)
    }

    // Se habilita el campo del código, el botón pasa a "VERIFICAR CÓDIGO" y arranca el minuto
    private fun mostrarEtapaCodigo() {
        esperandoCodigo = true
        textoCorreo.isEnabled = false
        codigoVerificacion.setText("")
        codigoVerificacion.isEnabled = true
        botonRecuperar.text = "VERIFICAR CÓDIGO"
        botonRecuperar.isEnabled = true
        iniciarTemporizador()
    }

    private fun iniciarTemporizador() {

        temporizador?.cancel()

        temporizador = object : CountDownTimer(60000, 1000) {

            override fun onTick(millisUntilFinished: Long) {
                val segundos = millisUntilFinished / 1000
                tvSegundos.text = "$segundos Segundos"
            }

            override fun onFinish() {
                codigoExpirado(true)
            }

        }.start()
    }

    // El código ya no sirve: el botón vuelve a pedir un código nuevo
    private fun codigoExpirado(mostrarAviso: Boolean) {
        temporizador?.cancel()
        esperandoCodigo = false
        tvSegundos.text = "0 Segundos"
        codigoVerificacion.isEnabled = false
        textoCorreo.isEnabled = true
        botonRecuperar.text = "SOLICITAR NUEVO CÓDIGO"
        botonRecuperar.isEnabled = true

        if (mostrarAviso && !isFinishing && !isDestroyed) {
            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                .setTitleText("Código expirado")
                .setContentText("El código ya no es válido. Solicita uno nuevo.")
                .setConfirmText("Entiendo")
                .setConfirmClickListener { dialog ->
                    dialog.dismissWithAnimation()
                }
                .show()
        }
    }

    // ---------------- Paso 2: verificar el código ----------------

    private fun verificarCodigo(codigo: String) {

        val pDialog = dialogoCarga("Verificando...")
        botonRecuperar.isEnabled = false

        val url = "http://52.71.146.29/apiverificarcodigo.php" +
                "?correo=${android.net.Uri.encode(correoSolicitado)}" +
                "&codigo=${android.net.Uri.encode(codigo)}"

        val request = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,

            { response ->
                try {
                    when (response.getString("estado")) {
                        "ok" -> {
                            temporizador?.cancel()
                            codigoVerificado = codigo
                            pDialog.dismiss()
                            mostrarExito()
                        }
                        "incorrecto" -> {
                            botonRecuperar.isEnabled = true
                            resultado(
                                pDialog, SweetAlertDialog.WARNING_TYPE, "Código incorrecto",
                                "El código ingresado no coincide. Inténtalo nuevamente."
                            )
                        }
                        "expirado" -> {
                            codigoExpirado(false)
                            resultado(
                                pDialog, SweetAlertDialog.WARNING_TYPE, "Código expirado",
                                "El código ya no es válido. Solicita uno nuevo."
                            )
                        }
                        else -> {
                            botonRecuperar.isEnabled = true
                            resultado(
                                pDialog, SweetAlertDialog.ERROR_TYPE, "Error",
                                "No se pudo verificar el código. Inténtalo nuevamente."
                            )
                        }
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    botonRecuperar.isEnabled = true
                    resultado(
                        pDialog, SweetAlertDialog.ERROR_TYPE, "Error",
                        "No se pudo verificar el código. Inténtalo nuevamente."
                    )
                }
            },

            { error ->
                error.printStackTrace()
                botonRecuperar.isEnabled = true
                val (titulo, mensaje) = describirError(error)
                resultado(pDialog, SweetAlertDialog.ERROR_TYPE, titulo, mensaje)
            }
        )

        request.retryPolicy = DefaultRetryPolicy(5000, 0, 1f)
        request.tag = this
        cola.add(request)
    }

}
package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley

class EsperaActivacion : AppCompatActivity() {

    private lateinit var lblCorreo: TextView
    private lateinit var lblRol: TextView
    private lateinit var lblDepto: TextView
    private lateinit var btnReconsultar: Button
    private lateinit var btnCerrarSesion: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_espera_activacion)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        lblCorreo = findViewById(R.id.lblInfoCorreo)
        lblRol = findViewById(R.id.lblInfoRol)
        lblDepto = findViewById(R.id.lblInfoDepto)
        btnReconsultar = findViewById(R.id.btnReconsultar)
        btnCerrarSesion = findViewById(R.id.btnCerrarSesionEspera)

        val email = SesionShark.getEmail(this)
        lblCorreo.text = "Correo: $email"
        lblRol.text = "Rol actual: ${SesionShark.getRol(this)}"
        lblDepto.text = "Departamento: ${SesionShark.getDepartamento(this)}"

        btnReconsultar.setOnClickListener {
            reconsultarEstado(email)
        }

        btnCerrarSesion.setOnClickListener {
            SesionShark.limpiar(this)
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    private fun reconsultarEstado(email: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Verificando..."
        pDialog.setCancelable(false)
        pDialog.show()

        val url = "http://52.71.146.29/apiconsultausu.php?usu=${android.net.Uri.encode(email)}&pass="
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                pDialog.dismissWithAnimation()
                try {
                    val estado = response.optString("estado")
                    if (estado == "1") {
                        val rolServidor = response.optString("rol", "ADMIN")
                        val deptoServidor = response.optString("departamento", "TODOS")
                        SesionShark.guardarSesion(this, email, rol = rolServidor, departamento = deptoServidor)

                        if (SesionShark.getRol(this).equals("PENDIENTE", ignoreCase = true)) {
                            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                                .setTitleText("Aún Pendiente")
                                .setContentText("Tu cuenta sigue en estado PENDIENTE. Contacta al administrador.")
                                .show()
                        } else {
                            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                                .setTitleText("¡Cuenta Activada!")
                                .setContentText("Tu cuenta ha sido activada con éxito.")
                                .setConfirmText("Continuar")
                                .setConfirmClickListener {
                                    it.dismissWithAnimation()
                                    val intent = Intent(this, MenuPrincipal::class.java)
                                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    startActivity(intent)
                                    finish()
                                }
                                .show()
                        }
                    } else {
                        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                            .setTitleText("Sin cambios")
                            .setContentText("Tu cuenta aún se encuentra pendiente de activación.")
                            .show()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                        .setTitleText("Error")
                        .setContentText("No se pudo interpretar la respuesta del servidor.")
                        .show()
                }
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Sin Conexión")
                    .setContentText("No se pudo conectar con AWS para verificar el estado.")
                    .show()
            }
        )
        request.retryPolicy = DefaultRetryPolicy(3000, 0, 1f)
        Volley.newRequestQueue(this).add(request)
    }
}

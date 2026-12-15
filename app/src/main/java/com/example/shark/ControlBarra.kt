package com.example.shark

import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONObject

class ControlBarra : AppCompatActivity() {

    private lateinit var lblEstado: TextView
    private lateinit var btnAbrir: Button
    private lateinit var btnCerrar: Button
    private lateinit var btnAuto: Button
    private lateinit var cola: RequestQueue

    override fun onResume() {
        super.onResume()
        consultarEstadoBarra()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_control_barra)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        lblEstado = findViewById(R.id.lblEstadoBarra)
        btnAbrir = findViewById(R.id.btnAbrirBarra)
        btnCerrar = findViewById(R.id.btnCerrarBarra)
        btnAuto = findViewById(R.id.btnModoAutomatico)
        cola = Volley.newRequestQueue(this)

        btnAbrir.setOnClickListener {
            enviarAccionBarra("ABRIR")
        }

        btnCerrar.setOnClickListener {
            enviarAccionBarra("CERRAR")
        }

        btnAuto.setOnClickListener {
            enviarAccionBarra("AUTO")
        }
    }

    private fun consultarEstadoBarra() {
        val url = "http://52.71.146.29/api_barrera.php"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                val estado = response.optString("estado").ifBlank {
                    response.optString("accion")
                }.uppercase()
                actualizarVisualEstado(estado)
            },
            { error ->
                error.printStackTrace()
                // Si falla al consultar, mantenemos o indicamos estado desconocido sin bloquear
            }
        )
        cola.add(request)
    }

    private fun enviarAccionBarra(accion: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Procesando..."
        pDialog.setCancelable(false)
        pDialog.show()

        val url = "http://52.71.146.29/api_barrera.php"
        val jsonBody = JSONObject().apply {
            put("accion", accion)
            put("usuario", "APP_ADMIN")
            put("depto", "ADMIN")
        }

        val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
            { response ->
                pDialog.dismissWithAnimation()
                val ok = response.optBoolean("ok", false) || response.optString("estado") == "ok"
                if (ok || response.length() > 0) {
                    actualizarVisualEstado(accion)
                    SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                        .setTitleText("Acción Exitosa")
                        .setContentText("La barrera ha cambiado a estado: $accion")
                        .setConfirmText("Aceptar")
                        .show()
                } else {
                    SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                        .setTitleText("Error")
                        .setContentText("El servidor no pudo procesar la acción.")
                        .setConfirmText("Entiendo")
                        .show()
                }
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Sin Conexión")
                    .setContentText("No hubo conexión con AWS para actualizar la barrera.")
                    .setConfirmText("Entiendo")
                    .show()
            }
        )
        cola.add(request)
    }

    private fun actualizarVisualEstado(estado: String) {
        when {
            estado.contains("ABRIR") || estado.contains("ABIERTA") -> {
                lblEstado.text = "ESTADO: ABIERTA"
                lblEstado.setTextColor(Color.parseColor("#2E7D32"))
            }
            estado.contains("CERRAR") || estado.contains("CERRADA") -> {
                lblEstado.text = "ESTADO: CERRADA"
                lblEstado.setTextColor(Color.parseColor("#C62828"))
            }
            else -> {
                lblEstado.text = "ESTADO: AUTOMÁTICO (LISTO)"
                lblEstado.setTextColor(Color.parseColor("#CA45D7"))
            }
        }
    }
}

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

class ControlBarra : AppCompatActivity() {

    private lateinit var lblEstado: TextView
    private lateinit var btnAbrir: Button
    private lateinit var btnCerrar: Button
    private lateinit var btnAuto: Button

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

        btnAbrir.setOnClickListener {
            lblEstado.text = "ESTADO: ABIERTA"
            lblEstado.setTextColor(Color.parseColor("#2E7D32"))
            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                .setTitleText("Barrera Abierta")
                .setContentText("La barrera de acceso se ha abierto correctamente.")
                .setConfirmText("Aceptar")
                .show()
        }

        btnCerrar.setOnClickListener {
            lblEstado.text = "ESTADO: CERRADA"
            lblEstado.setTextColor(Color.parseColor("#C62828"))
            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                .setTitleText("Barrera Cerrada")
                .setContentText("La barrera de acceso se ha cerrado correctamente.")
                .setConfirmText("Aceptar")
                .show()
        }

        btnAuto.setOnClickListener {
            lblEstado.text = "ESTADO: AUTOMÁTICO (LISTO)"
            lblEstado.setTextColor(Color.parseColor("#CA45D7"))
            SweetAlertDialog(this, SweetAlertDialog.NORMAL_TYPE)
                .setTitleText("Modo Automático RFID")
                .setContentText("El sistema está escuchando lecturas de tarjetas y llaveros RFID para apertura automática.")
                .setConfirmText("Entiendo")
                .show()
        }
    }
}

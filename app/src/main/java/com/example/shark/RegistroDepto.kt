package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

class RegistroDepto : AppCompatActivity() {

    private lateinit var txtNumero: EditText
    private lateinit var txtTorre: EditText
    private lateinit var txtPropietario: EditText
    private lateinit var txtTelefono: EditText
    private lateinit var btnGuardar: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_departamentos)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtNumero = findViewById(R.id.txtDeptoNum)
        txtTorre = findViewById(R.id.txtTorre)
        txtPropietario = findViewById(R.id.txtPropietario)
        txtTelefono = findViewById(R.id.txtTelefono)
        btnGuardar = findViewById(R.id.btnGuardarDepto)

        // Ocultar la lista en esta pantalla de ingreso (si se usa activity_departamentos.xml)
        findViewById<ListView>(R.id.listaDeptos)?.visibility = android.view.View.GONE

        btnGuardar.setOnClickListener {
            val num = txtNumero.text.toString().trim()
            val torre = txtTorre.text.toString().trim()
            val prop = txtPropietario.text.toString().trim()
            val tel = txtTelefono.text.toString().trim()

            if (num.isEmpty() || torre.isEmpty() || prop.isEmpty() || tel.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa todos los campos del departamento.")
                    .setConfirmText("Entiendo")
                    .show()
            } else {
                guardarDepartamento(num, torre, prop, tel)
            }
        }
    }

    private fun guardarDepartamento(num: String, torre: String, prop: String, tel: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("NUMERO", num)
                put("TORRE", torre)
                put("PROPIETARIO", prop)
                put("TELEFONO", tel)
            }
            val id = db.insert("DEPARTAMENTOS", null, values)
            db.close()
            if (id != -1L) {
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Éxito!")
                    .setContentText("Departamento registrado correctamente.")
                    .setConfirmText("Aceptar")
                    .setConfirmClickListener {
                        it.dismissWithAnimation()
                        finish()
                    }
                    .show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

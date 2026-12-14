package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

class RegistroRfid : AppCompatActivity() {

    private lateinit var txtCodigo: EditText
    private lateinit var spTipo: Spinner
    private lateinit var txtUsuario: EditText
    private lateinit var txtDepto: EditText
    private lateinit var spEstado: Spinner
    private lateinit var btnRegistrar: Button

    private val tipos = arrayOf("Tarjeta", "Llavero")
    private val estados = arrayOf("ACTIVO", "INACTIVO", "PERDIDO", "BLOQUEADO")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_registro_rfid)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtCodigo = findViewById(R.id.txtCodigoRfid)
        spTipo = findViewById(R.id.spTipoRfid)
        txtUsuario = findViewById(R.id.txtUsuarioRfid)
        txtDepto = findViewById(R.id.txtDeptoRfid)
        spEstado = findViewById(R.id.spEstadoRfid)
        btnRegistrar = findViewById(R.id.btnRegistrarRfid)

        spTipo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, tipos)
        spEstado.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, estados)

        btnRegistrar.setOnClickListener {
            val codigo = txtCodigo.text.toString().trim().uppercase()
            val tipo = spTipo.selectedItem.toString()
            val usuario = txtUsuario.text.toString().trim()
            val depto = txtDepto.text.toString().trim()
            val estado = spEstado.selectedItem.toString()

            if (codigo.isEmpty() || usuario.isEmpty() || depto.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa el UID, usuario y departamento.")
                    .setConfirmText("Entiendo")
                    .show()
            } else {
                guardarRfid(codigo, tipo, usuario, depto, estado)
            }
        }
    }

    private fun guardarRfid(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("CODIGO", codigo)
                put("DEPTO", depto)
                put("USUARIO", usuario)
                put("TIPO", tipo)
                put("ESTADO", estado)
            }
            val id = db.insert("RFID_CARDS", null, values)
            db.close()

            if (id != -1L) {
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Registro exitoso!")
                    .setContentText("El $tipo RFID se ha registrado correctamente.")
                    .setConfirmText("Aceptar")
                    .setConfirmClickListener {
                        it.dismissWithAnimation()
                        finish()
                    }
                    .show()
            } else {
                SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                    .setTitleText("Error")
                    .setContentText("No se pudo registrar el dispositivo RFID.")
                    .setConfirmText("Entiendo")
                    .show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

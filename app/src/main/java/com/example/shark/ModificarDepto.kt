package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

class ModificarDepto : AppCompatActivity() {

    private lateinit var txtNumero: EditText
    private lateinit var txtTorre: EditText
    private lateinit var txtPropietario: EditText
    private lateinit var txtTelefono: EditText
    private lateinit var btnModificar: Button
    private lateinit var btnEliminar: Button

    private var deptoId = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_modificar_depto)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtNumero = findViewById(R.id.txtNumeroDeptoMod)
        txtTorre = findViewById(R.id.txtTorreDeptoMod)
        txtPropietario = findViewById(R.id.txtPropietarioDeptoMod)
        txtTelefono = findViewById(R.id.txtTelefonoDeptoMod)
        btnModificar = findViewById(R.id.btnModificarDepto)
        btnEliminar = findViewById(R.id.btnEliminarDepto)

        deptoId = intent.getIntExtra("id", -1)
        val numero = intent.getStringExtra("numero") ?: ""
        val torre = intent.getStringExtra("torre") ?: ""
        val propietario = intent.getStringExtra("propietario") ?: ""
        val telefono = intent.getStringExtra("telefono") ?: ""

        txtNumero.setText(numero)
        txtTorre.setText(torre)
        txtPropietario.setText(propietario)
        txtTelefono.setText(telefono)

        btnModificar.setOnClickListener {
            val num = txtNumero.text.toString().trim()
            val tor = txtTorre.text.toString().trim()
            val pro = txtPropietario.text.toString().trim()
            val tel = txtTelefono.text.toString().trim()

            if (num.isEmpty() || tor.isEmpty() || pro.isEmpty() || tel.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa todos los campos.")
                    .show()
            } else {
                confirmarModificar(num, tor, pro, tel)
            }
        }

        btnEliminar.setOnClickListener {
            confirmarEliminar()
        }
    }

    private fun confirmarModificar(numero: String, torre: String, propietario: String, telefono: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Modificar departamento?")
            .setContentText("¿Deseas guardar los cambios de este departamento?")
            .setConfirmText("Sí, modificar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                try {
                    val db = ConexionDbHelper(this).writableDatabase
                    val values = ContentValues().apply {
                        put("NUMERO", numero)
                        put("TORRE", torre)
                        put("PROPIETARIO", propietario)
                        put("TELEFONO", telefono)
                    }
                    db.update("DEPARTAMENTOS", values, "ID=?", arrayOf(deptoId.toString()))
                    db.close()

                    SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                        .setTitleText("¡Modificado!")
                        .setContentText("El departamento se actualizó correctamente.")
                        .setConfirmText("Aceptar")
                        .setConfirmClickListener {
                            it.dismissWithAnimation()
                            finish()
                        }
                        .show()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            .show()
    }

    private fun confirmarEliminar() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Eliminar departamento?")
            .setContentText("¿Estás seguro de eliminar este departamento?")
            .setConfirmText("Sí, eliminar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                try {
                    val db = ConexionDbHelper(this).writableDatabase
                    db.delete("DEPARTAMENTOS", "ID=?", arrayOf(deptoId.toString()))
                    db.close()

                    SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                        .setTitleText("¡Eliminado!")
                        .setContentText("El departamento ha sido eliminado.")
                        .setConfirmText("Aceptar")
                        .setConfirmClickListener {
                            it.dismissWithAnimation()
                            finish()
                        }
                        .show()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            .show()
    }
}

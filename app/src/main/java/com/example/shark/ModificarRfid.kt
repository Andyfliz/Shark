package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONObject

class ModificarRfid : AppCompatActivity() {

    private lateinit var txtCodigo: EditText
    private lateinit var spTipo: Spinner
    private lateinit var txtUsuario: EditText
    private lateinit var spDepto: Spinner
    private lateinit var spEstado: Spinner
    private lateinit var btnModificar: Button
    private lateinit var btnEliminar: Button

    private var rfidId = -1
    private val tipos = arrayOf("Tarjeta", "Llavero")
    private val estados = arrayOf("ACTIVO", "INACTIVO", "PERDIDO", "BLOQUEADO")
    private val listaDepartamentos = ArrayList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_modificar_rfid)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtCodigo = findViewById(R.id.txtCodigoRfidMod)
        spTipo = findViewById(R.id.spTipoRfidMod)
        txtUsuario = findViewById(R.id.txtUsuarioRfidMod)
        spDepto = findViewById(R.id.spDeptoRfidMod)
        spEstado = findViewById(R.id.spEstadoRfidMod)
        btnModificar = findViewById(R.id.btnModificarRfid)
        btnEliminar = findViewById(R.id.btnEliminarRfid)

        spTipo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, tipos)
        spEstado.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, estados)

        cargarDepartamentosSpinner()

        rfidId = intent.getIntExtra("id", -1)
        val codigo = intent.getStringExtra("codigo") ?: ""
        val depto = intent.getStringExtra("depto") ?: ""
        val usuario = intent.getStringExtra("usuario") ?: ""
        val tipo = intent.getStringExtra("tipo") ?: "Tarjeta"
        val estado = intent.getStringExtra("estado") ?: "ACTIVO"

        txtCodigo.setText(codigo)
        txtUsuario.setText(usuario)
        spTipo.setSelection(tipos.indexOf(tipo).coerceAtLeast(0))
        spEstado.setSelection(estados.indexOf(estado).coerceAtLeast(0))

        if (listaDepartamentos.contains(depto)) {
            spDepto.setSelection(listaDepartamentos.indexOf(depto))
        } else if (listaDepartamentos.isNotEmpty()) {
            spDepto.setSelection(0)
        }

        btnModificar.setOnClickListener {
            val newCodigo = txtCodigo.text.toString().trim().uppercase()
            val newTipo = spTipo.selectedItem.toString()
            val newUsuario = txtUsuario.text.toString().trim()
            val newDepto = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else ""
            val newEstado = spEstado.selectedItem.toString()

            if (newCodigo.isEmpty() || newUsuario.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa todos los campos obligatorios.")
                    .show()
            } else {
                confirmarModificar(newCodigo, newTipo, newUsuario, newDepto, newEstado)
            }
        }

        btnEliminar.setOnClickListener {
            confirmarEliminar()
        }
    }

    private fun cargarDepartamentosSpinner() {
        listaDepartamentos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT NUMERO FROM DEPARTAMENTOS ORDER BY NUMERO", null).use { c ->
                while (c.moveToNext()) {
                    listaDepartamentos.add(c.getString(0))
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (listaDepartamentos.isEmpty()) {
            listaDepartamentos.add("101")
        }

        val deptoAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listaDepartamentos)
        spDepto.adapter = deptoAdapter
    }

    private fun confirmarModificar(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Modificar dispositivo?")
            .setContentText("¿Deseas guardar los cambios de este RFID?")
            .setConfirmText("Sí, modificar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                enviarModificacionApiYLocal(codigo, tipo, usuario, depto, estado)
            }
            .show()
    }

    private fun enviarModificacionApiYLocal(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Actualizando..."
        pDialog.setCancelable(false)
        pDialog.show()

        val url = "http://52.71.146.29/api_guardar_tarjeta.php"
        val jsonBody = JSONObject().apply {
            put("codigo", codigo)
            put("depto", depto)
            put("usuario", usuario)
            put("tipo", tipo)
            put("estado", estado)
        }

        val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
            { _ ->
                pDialog.dismissWithAnimation()
                try {
                    actualizarLocal(codigo, tipo, usuario, depto, estado)
                    SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                        .setTitleText("¡Modificado!")
                        .setContentText("El dispositivo RFID se actualizó correctamente.")
                        .setConfirmText("Aceptar")
                        .setConfirmClickListener {
                            it.dismissWithAnimation()
                            finish()
                        }
                        .show()
                } catch (e: Exception) {
                    e.printStackTrace()
                    actualizarLocal(codigo, tipo, usuario, depto, estado)
                    finish()
                }
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                actualizarLocal(codigo, tipo, usuario, depto, estado)
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Modificado localmente")
                    .setContentText("Sin conexión con el servidor. Se guardó localmente.")
                    .setConfirmText("Aceptar")
                    .setConfirmClickListener {
                        it.dismissWithAnimation()
                        finish()
                    }
                    .show()
            }
        )
        Volley.newRequestQueue(this).add(request)
    }

    private fun actualizarLocal(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("CODIGO", codigo)
                put("DEPTO", depto)
                put("USUARIO", usuario)
                put("TIPO", tipo)
                put("ESTADO", estado)
            }
            db.update("RFID_CARDS", values, "ID=?", arrayOf(rfidId.toString()))
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun confirmarEliminar() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Inactivar y Eliminar?")
            .setContentText("¿Estás seguro de desactivar en AWS y eliminar esta tarjeta o llavero RFID?")
            .setConfirmText("Sí, eliminar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                desactivarEnAwsYEliminarLocal()
            }
            .show()
    }

    private fun desactivarEnAwsYEliminarLocal() {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Desactivando..."
        pDialog.setCancelable(false)
        pDialog.show()

        val codigoActual = txtCodigo.text.toString().trim().uppercase()
        val tipoActual = spTipo.selectedItem.toString()
        val usuarioActual = txtUsuario.text.toString().trim()
        val deptoActual = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else "101"

        val url = "http://52.71.146.29/api_guardar_tarjeta.php"
        val jsonBody = JSONObject().apply {
            put("codigo", codigoActual)
            put("depto", deptoActual)
            put("usuario", usuarioActual)
            put("tipo", tipoActual)
            put("estado", "INACTIVO")
        }

        val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
            { _ ->
                pDialog.dismissWithAnimation()
                eliminarLocalYSalir()
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                eliminarLocalYSalir()
            }
        )
        Volley.newRequestQueue(this).add(request)
    }

    private fun eliminarLocalYSalir() {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.delete("RFID_CARDS", "ID=?", arrayOf(rfidId.toString()))
            db.close()

            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                .setTitleText("¡Eliminado!")
                .setContentText("El dispositivo fue desactivado en AWS y eliminado localmente.")
                .setConfirmText("Aceptar")
                .setConfirmClickListener {
                    it.dismissWithAnimation()
                    finish()
                }
                .show()
        } catch (e: Exception) {
            e.printStackTrace()
            finish()
        }
    }
}

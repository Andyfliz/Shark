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

class RegistroRfid : AppCompatActivity() {

    private lateinit var txtCodigo: EditText
    private lateinit var spTipo: Spinner
    private lateinit var txtUsuario: EditText
    private lateinit var spDepto: Spinner
    private lateinit var spEstado: Spinner
    private lateinit var btnRegistrar: Button

    private val tipos = arrayOf("Tarjeta", "Llavero")
    private val estados = arrayOf("ACTIVO", "INACTIVO", "PERDIDO", "BLOQUEADO")
    private val listaDepartamentos = ArrayList<String>()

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
        spDepto = findViewById(R.id.spDeptoRfid)
        spEstado = findViewById(R.id.spEstadoRfid)
        btnRegistrar = findViewById(R.id.btnRegistrarRfid)

        spTipo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, tipos)
        spEstado.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, estados)

        cargarDepartamentosSpinner()

        btnRegistrar.setOnClickListener {
            val codigo = txtCodigo.text.toString().trim().uppercase()
            val tipo = spTipo.selectedItem.toString()
            val usuario = txtUsuario.text.toString().trim()
            val depto = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else ""
            val estado = spEstado.selectedItem.toString()

            when {
                codigo.isEmpty() || usuario.isEmpty() -> {
                    SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                        .setTitleText("Campos incompletos")
                        .setContentText("Por favor completa el UID y el usuario.")
                        .show()
                }
                listaDepartamentos.isEmpty() -> {
                    SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                        .setTitleText("Sin departamentos")
                        .setContentText("Debe registrar al menos un departamento antes de asociar una tarjeta RFID.")
                        .show()
                }
                else -> {
                    guardarRfidEnApiYLocal(codigo, tipo, usuario, depto, estado)
                }
            }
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

    private fun guardarRfidEnApiYLocal(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Guardando..."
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
                guardarLocal(codigo, tipo, usuario, depto, estado)
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Éxito!")
                    .setContentText("Dispositivo RFID guardado correctamente.")
                    .setConfirmText("Aceptar")
                    .setConfirmClickListener {
                        it.dismissWithAnimation()
                        finish()
                    }
                    .show()
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                guardarLocal(codigo, tipo, usuario, depto, estado)
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Sin conexión")
                    .setContentText("Guardado localmente en SQLite.")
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

    private fun guardarLocal(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val exists = db.rawQuery("SELECT 1 FROM RFID_CARDS WHERE CODIGO=?", arrayOf(codigo)).use { it.count > 0 }
            val values = ContentValues().apply {
                put("CODIGO", codigo)
                put("DEPTO", depto)
                put("USUARIO", usuario)
                put("TIPO", tipo)
                put("ESTADO", estado)
            }
            if (exists) {
                db.update("RFID_CARDS", values, "CODIGO=?", arrayOf(codigo))
            } else {
                db.insert("RFID_CARDS", null, values)
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

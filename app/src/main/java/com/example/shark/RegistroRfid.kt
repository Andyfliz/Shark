package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
    private lateinit var txtBuscarUsuario: EditText
    private lateinit var spUsuario: Spinner
    private lateinit var spDepto: Spinner
    private lateinit var spEstado: Spinner
    private lateinit var btnRegistrar: Button

    private val tipos = arrayOf("Tarjeta", "Llavero")
    private val estados = arrayOf("ACTIVO", "INACTIVO", "PERDIDO", "BLOQUEADO")
    private val listaDepartamentos = ArrayList<String>()

    private data class UsuarioItem(val nombre: String, val apellido: String, val email: String, val depto: String) {
        override fun toString() = "$nombre $apellido ($email) - Depto: $depto"
    }

    private val todosLosUsuarios = ArrayList<UsuarioItem>()
    private val usuariosFiltrados = ArrayList<UsuarioItem>()
    private lateinit var usuarioAdapter: ArrayAdapter<UsuarioItem>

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
        txtBuscarUsuario = findViewById(R.id.txtBuscarUsuarioRfid)
        spUsuario = findViewById(R.id.spUsuarioRfid)
        spDepto = findViewById(R.id.spDeptoRfid)
        spEstado = findViewById(R.id.spEstadoRfid)
        btnRegistrar = findViewById(R.id.btnRegistrarRfid)

        spTipo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, tipos)
        spEstado.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, estados)

        usuarioAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, usuariosFiltrados)
        spUsuario.adapter = usuarioAdapter

        cargarDepartamentosSpinner()
        cargarUsuarios()

        txtBuscarUsuario.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filtrarUsuarios(s?.toString() ?: "")
            }
        })

        spUsuario.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                val selected = usuariosFiltrados.getOrNull(position)
                if (selected != null && selected.depto.isNotBlank() && selected.depto != "SIN_ASIGNAR" && selected.depto != "TODOS") {
                    if (listaDepartamentos.contains(selected.depto)) {
                        spDepto.setSelection(listaDepartamentos.indexOf(selected.depto))
                    }
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnRegistrar.setOnClickListener {
            val codigo = txtCodigo.text.toString().trim().uppercase()
            val tipo = spTipo.selectedItem.toString()
            val usuarioSel = spUsuario.selectedItem as? UsuarioItem
            val usuarioNombre = usuarioSel?.let { "${it.nombre} ${it.apellido}" } ?: "Sin Usuario"
            val depto = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else ""
            val estado = spEstado.selectedItem.toString()

            when {
                codigo.isEmpty() -> {
                    SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                        .setTitleText("Campo incompleto")
                        .setContentText("Por favor ingresa el UID o código RFID.")
                        .show()
                }
                usuarioSel == null -> {
                    SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                        .setTitleText("Sin usuario")
                        .setContentText("Por favor selecciona un usuario válido.")
                        .show()
                }
                listaDepartamentos.isEmpty() -> {
                    SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                        .setTitleText("Sin departamentos")
                        .setContentText("Debe registrar al menos un departamento antes de asociar una tarjeta RFID.")
                        .show()
                }
                else -> {
                    guardarRfidEnApiYLocal(codigo, tipo, usuarioNombre, depto, estado)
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

    private fun cargarUsuarios() {
        todosLosUsuarios.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT NOMBRE, APELLIDO, EMAIL, DEPARTAMENTO FROM USUARIOS WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE", null).use { c ->
                while (c.moveToNext()) {
                    todosLosUsuarios.add(
                        UsuarioItem(
                            c.getString(0) ?: "",
                            c.getString(1) ?: "",
                            c.getString(2) ?: "",
                            c.getString(3) ?: "SIN_ASIGNAR"
                        )
                    )
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val url = "http://52.71.146.29/api_listar_usuarios.php"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                try {
                    if (response.optString("estado") == "ok") {
                        val arreglo = response.getJSONArray("usuarios")
                        todosLosUsuarios.clear()
                        for (i in 0 until arreglo.length()) {
                            val o = arreglo.getJSONObject(i)
                            todosLosUsuarios.add(
                                UsuarioItem(
                                    o.optString("nombre", ""),
                                    o.optString("apellido", ""),
                                    o.optString("email", ""),
                                    o.optString("departamento", "SIN_ASIGNAR")
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                filtrarUsuarios("")
            },
            { _ ->
                filtrarUsuarios("")
            }
        )
        Volley.newRequestQueue(this).add(request)
    }

    private fun filtrarUsuarios(filtro: String) {
        val query = filtro.lowercase().trim()
        usuariosFiltrados.clear()
        if (query.isEmpty()) {
            usuariosFiltrados.addAll(todosLosUsuarios)
        } else {
            usuariosFiltrados.addAll(todosLosUsuarios.filter {
                it.nombre.lowercase().contains(query) ||
                        it.apellido.lowercase().contains(query) ||
                        it.email.lowercase().contains(query) ||
                        it.depto.lowercase().contains(query)
            })
        }
        if (usuariosFiltrados.isEmpty() && todosLosUsuarios.isNotEmpty()) {
            usuariosFiltrados.addAll(todosLosUsuarios)
        }
        usuarioAdapter.notifyDataSetChanged()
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

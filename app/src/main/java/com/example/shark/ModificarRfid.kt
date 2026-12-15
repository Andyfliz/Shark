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

class ModificarRfid : AppCompatActivity() {

    private lateinit var txtCodigo: EditText
    private lateinit var spTipo: Spinner
    private lateinit var txtBuscarUsuario: EditText
    private lateinit var spUsuario: Spinner
    private lateinit var spDepto: Spinner
    private lateinit var spEstado: Spinner
    private lateinit var btnModificar: Button
    private lateinit var btnEliminar: Button

    private var rfidId = -1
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
        setContentView(R.layout.activity_modificar_rfid)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtCodigo = findViewById(R.id.txtCodigoRfidMod)
        spTipo = findViewById(R.id.spTipoRfidMod)
        txtBuscarUsuario = findViewById(R.id.txtBuscarUsuarioRfidMod)
        spUsuario = findViewById(R.id.spUsuarioRfidMod)
        spDepto = findViewById(R.id.spDeptoRfidMod)
        spEstado = findViewById(R.id.spEstadoRfidMod)
        btnModificar = findViewById(R.id.btnModificarRfid)
        btnEliminar = findViewById(R.id.btnEliminarRfid)

        spTipo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, tipos)
        spEstado.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, estados)

        usuarioAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, usuariosFiltrados)
        spUsuario.adapter = usuarioAdapter

        cargarDepartamentosSpinner()
        cargarUsuarios()

        rfidId = intent.getIntExtra("id", -1)
        val codigo = intent.getStringExtra("codigo") ?: ""
        val depto = intent.getStringExtra("depto") ?: ""
        val tipo = intent.getStringExtra("tipo") ?: "Tarjeta"
        val estado = intent.getStringExtra("estado") ?: "ACTIVO"

        txtCodigo.setText(codigo)
        spTipo.setSelection(tipos.indexOf(tipo).coerceAtLeast(0))
        spEstado.setSelection(estados.indexOf(estado).coerceAtLeast(0))

        if (listaDepartamentos.contains(depto)) {
            spDepto.setSelection(listaDepartamentos.indexOf(depto))
        }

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

        btnModificar.setOnClickListener {
            val newCodigo = txtCodigo.text.toString().trim().uppercase()
            val newTipo = spTipo.selectedItem.toString()
            val usuarioSel = spUsuario.selectedItem as? UsuarioItem
            val newUsuario = usuarioSel?.let { "${it.nombre} ${it.apellido}" } ?: "Usuario"
            val newDepto = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else depto
            val newEstado = spEstado.selectedItem.toString()

            if (newCodigo.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campo incompleto")
                    .setContentText("Por favor completa el código RFID.")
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

    private fun confirmarModificar(codigo: String, tipo: String, usuario: String, depto: String, estado: String) {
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
        val usuarioSel = spUsuario.selectedItem as? UsuarioItem
        val usuarioActual = usuarioSel?.let { "${it.nombre} ${it.apellido}" } ?: "Eliminado"
        val deptoActual = if (listaDepartamentos.isNotEmpty()) spDepto.selectedItem.toString() else "101"

        val url = "http://52.71.146.29/api_guardar_tarjeta.php"
        val jsonBody = JSONObject().apply {
            put("codigo", codigoActual)
            put("depto", deptoActual)
            put("usuario", usuarioActual)
            put("tipo", tipoActual)
            put("estado", "INACTIVO")
            put("accion", "eliminar")
        }

        val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
            { _ ->
                pDialog.dismissWithAnimation()
                eliminarLocalYSalir(codigoActual)
            },
            { error ->
                pDialog.dismissWithAnimation()
                error.printStackTrace()
                eliminarLocalYSalir(codigoActual)
            }
        )
        Volley.newRequestQueue(this).add(request)
    }

    private fun eliminarLocalYSalir(codigo: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.delete("RFID_CARDS", "ID=? OR CODIGO=?", arrayOf(rfidId.toString(), codigo))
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

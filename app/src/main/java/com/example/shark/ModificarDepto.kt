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

class ModificarDepto : AppCompatActivity() {

    private lateinit var txtNumero: EditText
    private lateinit var txtTorre: EditText
    private lateinit var spPropietario: Spinner
    private lateinit var txtTelefono: EditText
    private lateinit var btnModificar: Button
    private lateinit var btnEliminar: Button

    private var deptoId = -1

    private data class UsuarioItem(val nombre: String, val apellido: String, val email: String) {
        override fun toString() = "$nombre $apellido ($email)"
    }

    private val listaUsuarios = ArrayList<UsuarioItem>()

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
        spPropietario = findViewById(R.id.spPropietarioDeptoMod)
        txtTelefono = findViewById(R.id.txtTelefonoDeptoMod)
        btnModificar = findViewById(R.id.btnModificarDepto)
        btnEliminar = findViewById(R.id.btnEliminarDepto)

        cargarUsuariosSpinner()

        deptoId = intent.getIntExtra("id", -1)
        val numero = intent.getStringExtra("numero") ?: ""
        val torre = intent.getStringExtra("torre") ?: ""
        val propietario = intent.getStringExtra("propietario") ?: ""
        val telefono = intent.getStringExtra("telefono") ?: ""

        txtNumero.setText(numero)
        txtTorre.setText(torre)
        txtTelefono.setText(telefono)

        for (i in 0 until listaUsuarios.size) {
            val u = listaUsuarios[i]
            if ("${u.nombre} ${u.apellido}".equals(propietario, ignoreCase = true) || propietario.contains(u.email)) {
                spPropietario.setSelection(i)
                break
            }
        }

        btnModificar.setOnClickListener {
            val num = txtNumero.text.toString().trim()
            val tor = txtTorre.text.toString().trim()
            val tel = txtTelefono.text.toString().trim()
            val usuarioSel = if (listaUsuarios.isNotEmpty()) spPropietario.selectedItem as? UsuarioItem else null

            if (num.isEmpty() || tor.isEmpty() || tel.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa número, torre y teléfono.")
                    .show()
            } else {
                val propNombre = usuarioSel?.let { "${it.nombre} ${it.apellido}" } ?: propietario
                val propEmail = usuarioSel?.email ?: ""
                enviarModificacionApiYLocal(num, tor, propNombre, tel, propEmail)
            }
        }

        btnEliminar.setOnClickListener {
            confirmarEliminar()
        }
    }

    private fun cargarUsuariosSpinner() {
        listaUsuarios.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery(
                "SELECT NOMBRE, APELLIDO, EMAIL, ROL FROM USUARIOS WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val rol = c.getString(3) ?: "OPERADOR"
                    if (rol.equals("ADMIN", ignoreCase = true) || rol.equals("SUPER_ADMIN", ignoreCase = true)) {
                        listaUsuarios.add(UsuarioItem(c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: ""))
                    }
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (listaUsuarios.isEmpty()) {
            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                .setTitleText("Sin Administradores")
                .setContentText("Primero debes asignar el rol 'ADMIN' a un usuario registrado en el sistema.")
                .show()
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listaUsuarios)
        spPropietario.adapter = adapter
    }

    private fun enviarModificacionApiYLocal(numero: String, torre: String, propietario: String, telefono: String, emailPropietario: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Actualizando..."
        pDialog.setCancelable(false)
        pDialog.show()

        val url = "http://52.71.146.29/api_guardar_depto.php"
        val jsonBody = JSONObject().apply {
            put("numero", numero)
            put("torre", torre)
            put("propietario", propietario)
            put("telefono", telefono)
            put("email_propietario", emailPropietario)
        }

        val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
            { _ ->
                pDialog.dismissWithAnimation()
                actualizarLocal(numero, torre, propietario, telefono, emailPropietario)
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Modificado!")
                    .setContentText("El departamento se actualizó correctamente.")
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
                actualizarLocal(numero, torre, propietario, telefono, emailPropietario)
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

    private fun actualizarLocal(numero: String, torre: String, propietario: String, telefono: String, emailPropietario: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("NUMERO", numero)
                put("TORRE", torre)
                put("PROPIETARIO", propietario)
                put("TELEFONO", telefono)
            }
            db.update("DEPARTAMENTOS", values, "ID=?", arrayOf(deptoId.toString()))

            if (emailPropietario.isNotBlank()) {
                db.execSQL(
                    "UPDATE USUARIOS SET ROL='ADMIN', DEPARTAMENTO=? WHERE EMAIL=? OR EMAIL_NUBE=?",
                    arrayOf<Any>(numero, emailPropietario, emailPropietario)
                )
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun confirmarEliminar() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Eliminar departamento?")
            .setContentText("¿Estás seguro de eliminar este departamento en AWS y localmente?")
            .setConfirmText("Sí, eliminar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()

                val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
                pDialog.titleText = "Eliminando departamento..."
                pDialog.setCancelable(false)
                pDialog.show()

                val numeroActual = txtNumero.text.toString().trim()
                val url = "http://52.71.146.29/api_eliminar_depto.php"
                val jsonBody = JSONObject().apply {
                    put("id", deptoId)
                    put("numero", numeroActual)
                }

                val request = JsonObjectRequest(Request.Method.POST, url, jsonBody,
                    { response ->
                        pDialog.dismissWithAnimation()
                        val estado = response.optString("estado")
                        if (estado == "ok" || estado == "1") {
                            eliminarDeptoLocal(numeroActual)
                            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                                .setTitleText("¡Eliminado!")
                                .setContentText("El departamento ha sido eliminado correctamente.")
                                .setConfirmText("Aceptar")
                                .setConfirmClickListener {
                                    it.dismissWithAnimation()
                                    finish()
                                }
                                .show()
                        } else {
                            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                                .setTitleText("Aviso")
                                .setContentText("El servidor no pudo eliminar el departamento.")
                                .show()
                        }
                    },
                    { error ->
                        pDialog.dismissWithAnimation()
                        error.printStackTrace()
                        eliminarDeptoLocal(numeroActual)
                        SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                            .setTitleText("Eliminado localmente")
                            .setContentText("Sin conexión con AWS. Eliminado de SQLite.")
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
            .show()
    }

    private fun eliminarDeptoLocal(numero: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.delete("DEPARTAMENTOS", "NUMERO=? OR ID=?", arrayOf(numero, deptoId.toString()))
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

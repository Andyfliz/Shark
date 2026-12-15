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

class RegistroDepto : AppCompatActivity() {

    private lateinit var txtNumero: EditText
    private lateinit var txtTorre: EditText
    private lateinit var spPropietario: Spinner
    private lateinit var txtTelefono: EditText
    private lateinit var btnGuardar: Button

    private data class UsuarioItem(val nombre: String, val apellido: String, val email: String) {
        override fun toString() = "$nombre $apellido ($email)"
    }

    private val listaUsuarios = ArrayList<UsuarioItem>()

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
        spPropietario = findViewById(R.id.spPropietarioDepto)
        txtTelefono = findViewById(R.id.txtTelefono)
        btnGuardar = findViewById(R.id.btnGuardarDepto)

        cargarUsuariosSpinner()

        btnGuardar.setOnClickListener {
            val num = txtNumero.text.toString().trim()
            val torre = txtTorre.text.toString().trim()
            val tel = txtTelefono.text.toString().trim()
            val usuarioSel = if (listaUsuarios.isNotEmpty()) spPropietario.selectedItem as? UsuarioItem else null

            if (num.isEmpty() || torre.isEmpty() || tel.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa número, torre y teléfono.")
                    .show()
            } else if (usuarioSel == null) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Sin Administrador")
                    .setContentText("Debe seleccionar un usuario con rol 'ADMIN'.")
                    .show()
            } else {
                val propietarioNombre = "${usuarioSel.nombre} ${usuarioSel.apellido}"
                val propietarioEmail = usuarioSel.email
                guardarDeptoEnApiYLocal(num, torre, propietarioNombre, tel, propietarioEmail)
            }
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
                .setContentText("Primero debes asignar el rol 'ADMIN' a un usuario registrado en el sistema antes de asociarlo a un departamento.")
                .setConfirmText("Entiendo")
                .show()
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listaUsuarios)
        spPropietario.adapter = adapter
    }

    private fun guardarDeptoEnApiYLocal(numero: String, torre: String, propietario: String, telefono: String, emailPropietario: String) {
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Guardando departamento..."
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
                guardarLocalDeptoYUsuario(numero, torre, propietario, telefono, emailPropietario)
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Éxito!")
                    .setContentText("Departamento registrado correctamente en AWS y localmente.")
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
                guardarLocalDeptoYUsuario(numero, torre, propietario, telefono, emailPropietario)
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Guardado local")
                    .setContentText("Sin conexión con AWS. Guardado en SQLite local.")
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

    private fun guardarLocalDeptoYUsuario(numero: String, torre: String, propietario: String, telefono: String, emailPropietario: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("NUMERO", numero)
                put("TORRE", torre)
                put("PROPIETARIO", propietario)
                put("TELEFONO", telefono)
            }
            db.insert("DEPARTAMENTOS", null, values)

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
}

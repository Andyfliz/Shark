package com.example.shark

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

class Modificar : AppCompatActivity() {

    private lateinit var idusuario: TextView
    private lateinit var textoNombre2: EditText
    private lateinit var textoApellidos2: EditText
    private lateinit var textoCorreo3: EditText
    private lateinit var spRol: Spinner
    private lateinit var spDepto: Spinner
    private lateinit var btnEliminar: Button
    private lateinit var btnModificar: Button

    private var correoOriginal = ""
    private val regexNombre = Regex("^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ ]+$")
    private val roles = arrayOf("PENDIENTE", "OPERADOR", "ADMIN", "SUPER_ADMIN")
    private val listaDepartamentos = ArrayList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_modificar)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        idusuario = findViewById(R.id.idusuario)
        textoNombre2 = findViewById(R.id.textoNombre2)
        textoApellidos2 = findViewById(R.id.textoApellidos2)
        textoCorreo3 = findViewById(R.id.textoCorreo3)
        spRol = findViewById(R.id.spRolMod)
        spDepto = findViewById(R.id.spDeptoMod)
        btnEliminar = findViewById(R.id.btnEliminar)
        btnModificar = findViewById(R.id.btnModificar)

        spRol.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, roles)

        val id = intent.getIntExtra("Id", -1)
        val nombre = intent.getStringExtra("Nombre") ?: ""
        val apellido = intent.getStringExtra("Apellido") ?: ""
        val correo = intent.getStringExtra("Correo") ?: ""
        val rolActual = intent.getStringExtra("Rol") ?: "OPERADOR"
        val deptoActual = intent.getStringExtra("Depto") ?: "SIN_ASIGNAR"

        if (id == -1 || correo.isEmpty()) {
            Toast.makeText(this, "Selecciona un usuario de la lista", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        correoOriginal = correo
        idusuario.text = "ID: $id"
        textoNombre2.setText(nombre)
        textoApellidos2.setText(apellido)
        textoCorreo3.setText(correo)

        if (roles.contains(rolActual)) {
            spRol.setSelection(roles.indexOf(rolActual))
        }

        cargarDepartamentosSpinnerYSeleccionar(deptoActual)

        btnModificar.setOnClickListener {
            if (camposValidos()) {
                confirmarModificar(
                    textoNombre2.text.toString().trim(),
                    textoApellidos2.text.toString().trim(),
                    textoCorreo3.text.toString().trim(),
                    spRol.selectedItem.toString(),
                    spDepto.selectedItem.toString()
                )
            }
        }

        btnEliminar.setOnClickListener {
            confirmarEliminar()
        }
    }

    private fun cargarDepartamentosSpinnerYSeleccionar(deptoActual: String) {
        listaDepartamentos.clear()
        listaDepartamentos.add("SIN_ASIGNAR")
        listaDepartamentos.add("TODOS")

        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT NUMERO FROM DEPARTAMENTOS ORDER BY NUMERO", null).use { c ->
                while (c.moveToNext()) {
                    val num = c.getString(0)
                    if (!listaDepartamentos.contains(num)) {
                        listaDepartamentos.add(num)
                    }
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val url = "http://52.71.146.29/api_listar_deptos.php"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                try {
                    if (response.optString("estado") == "ok") {
                        val arreglo = response.getJSONArray("departamentos")
                        for (i in 0 until arreglo.length()) {
                            val num = arreglo.getJSONObject(i).optString("numero", "")
                            if (num.isNotBlank() && !listaDepartamentos.contains(num)) {
                                listaDepartamentos.add(num)
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                asegurarDeptoSeleccionado(deptoActual)
            },
            { _ ->
                asegurarDeptoSeleccionado(deptoActual)
            }
        )
        Volley.newRequestQueue(this).add(request)
    }

    private fun asegurarDeptoSeleccionado(deptoActual: String) {
        if (deptoActual.isNotBlank() && !listaDepartamentos.contains(deptoActual)) {
            listaDepartamentos.add(deptoActual)
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listaDepartamentos)
        spDepto.adapter = adapter

        if (listaDepartamentos.contains(deptoActual)) {
            spDepto.setSelection(listaDepartamentos.indexOf(deptoActual))
        }
    }

    private fun camposValidos(): Boolean {
        val nombre = textoNombre2.text.toString().trim()
        val apellido = textoApellidos2.text.toString().trim()
        val correo = textoCorreo3.text.toString().trim()

        return when {
            nombre.isEmpty() || apellido.isEmpty() || correo.isEmpty() -> {
                errorVacio(); false
            }
            !regexNombre.matches(nombre) -> {
                errorNombre(); false
            }
            !regexNombre.matches(apellido) -> {
                errorApellido(); false
            }
            !android.util.Patterns.EMAIL_ADDRESS.matcher(correo).matches() -> {
                errorGmail(); false
            }
            else -> true
        }
    }

    private fun alerta(titulo: String, mensaje: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText(titulo)
            .setContentText(mensaje)
            .setConfirmText("Entiendo")
            .setConfirmClickListener { it.dismissWithAnimation() }
            .show()
    }

    private fun errorVacio() = alerta("Advertencia", "Debe completar todos los campos.")
    private fun errorNombre() = alerta("Nombre inválido", "El nombre solo puede contener letras y espacios.")
    private fun errorApellido() = alerta("Apellido inválido", "El apellido solo puede contener letras y espacios.")
    private fun errorGmail() = alerta("Correo inválido", "Ingrese un correo con un formato válido.")

    private fun confirmarModificar(nombre: String, apellido: String, correo: String, rol: String, depto: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Está seguro?")
            .setContentText("¿Desea modificar la información y permisos de este usuario?")
            .setConfirmText("Sí, modificar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()

                val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
                pDialog.titleText = "Modificando datos en AWS..."
                pDialog.setCancelable(false)
                pDialog.show()

                Thread {
                    val resultado = ApiNube.modificar(correoOriginal, nombre, apellido, correo, "", rol, depto)

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        pDialog.dismissWithAnimation()

                        when (resultado) {
                            ResultadoNube.OK -> {
                                actualizarCopiaLocal(nombre, apellido, correo, rol, depto)
                                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                                    .setTitleText("¡Modificación exitosa!")
                                    .setContentText("Los datos y permisos fueron actualizados en AWS y localmente.")
                                    .setConfirmText("Aceptar")
                                    .setConfirmClickListener { d ->
                                        d.dismissWithAnimation()
                                        finish()
                                    }
                                    .show()
                            }
                            ResultadoNube.EXISTE -> {
                                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                                    .setTitleText("Correo ya registrado")
                                    .setContentText("Ya existe otro usuario con este correo en AWS.")
                                    .setConfirmText("Entiendo")
                                    .show()
                            }
                            ResultadoNube.SIN_CONEXION -> {
                                actualizarCopiaLocal(nombre, apellido, correo, rol, depto)
                                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                                    .setTitleText("Modificación local")
                                    .setContentText("Sin conexión con AWS. Se actualizó localmente en SQLite.")
                                    .setConfirmText("Aceptar")
                                    .setConfirmClickListener { d ->
                                        d.dismissWithAnimation()
                                        finish()
                                    }
                                    .show()
                            }
                        }
                    }
                }.start()
            }
            .setCancelClickListener { it.dismissWithAnimation() }
            .show()
    }

    private fun confirmarEliminar() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Está seguro?")
            .setContentText("¿Desea eliminar este usuario?")
            .setConfirmText("Sí, Eliminar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()

                val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
                pDialog.titleText = "Eliminando usuario en AWS..."
                pDialog.setCancelable(false)
                pDialog.show()

                Thread {
                    val resultado = ApiNube.eliminar(correoOriginal)

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        pDialog.dismissWithAnimation()

                        if (resultado == ResultadoNube.OK || resultado == ResultadoNube.SIN_CONEXION) {
                            eliminarCopiaLocal()
                            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                                .setTitleText("¡Eliminado!")
                                .setContentText("El usuario fue eliminado correctamente.")
                                .setConfirmText("Aceptar")
                                .setConfirmClickListener { d ->
                                    d.dismissWithAnimation()
                                    finish()
                                }
                                .show()
                        } else {
                            SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                                .setTitleText("Error de eliminación")
                                .setContentText("No se pudo eliminar el usuario en la nube.")
                                .setConfirmText("Entiendo")
                                .show()
                        }
                    }
                }.start()
            }
            .setCancelClickListener { it.dismissWithAnimation() }
            .show()
    }

    private fun actualizarCopiaLocal(nombre: String, apellido: String, correo: String, rol: String, depto: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.execSQL(
                "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=?, ROL=?, DEPARTAMENTO=?, EMAIL_NUBE=?, SINCRONIZADO=? WHERE EMAIL=? OR EMAIL_NUBE=?",
                arrayOf<Any>(nombre, apellido, correo, rol, depto, correo, EstadoSync.SINCRONIZADO, correoOriginal, correoOriginal)
            )
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun eliminarCopiaLocal() {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.execSQL("DELETE FROM USUARIOS WHERE LOWER(EMAIL)=LOWER(?) OR LOWER(EMAIL_NUBE)=LOWER(?)", arrayOf<Any>(correoOriginal, correoOriginal))
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

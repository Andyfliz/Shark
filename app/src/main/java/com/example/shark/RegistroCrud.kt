package com.example.shark

import android.content.ContentValues
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

class RegistroCrud : AppCompatActivity() {

    private lateinit var textoNombre: EditText
    private lateinit var textoApellidos: EditText
    private lateinit var textoCorreo2: EditText
    private lateinit var contra1: EditText
    private lateinit var contra2: EditText
    private lateinit var btnRegistrar: Button

    // Solo letras (con tilde, ñ y ü) y espacios. Igual que en Modificar.kt
    private val regexNombre = Regex("^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ ]+$")

    // Mínimo 8 caracteres, una minúscula, una mayúscula, un número y un carácter especial
    private val regexClave =
        Regex("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#\$%^&+=!?.*_-]).{8,}$")

    // TEMPORAL (diagnóstico): último motivo por el que falló el guardado en SQLite
    @Volatile
    private var ultimoErrorLocal = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_registro)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        textoNombre = findViewById(R.id.textoNombre)
        textoApellidos = findViewById(R.id.textoApellidos)
        textoCorreo2 = findViewById(R.id.textoCorreo2)
        contra1 = findViewById(R.id.contra1)
        contra2 = findViewById(R.id.contra2)
        btnRegistrar = findViewById(R.id.btnRegistrar)

        btnRegistrar.setOnClickListener {
            val c1 = contra1.text.toString().trim()
            val c2 = contra2.text.toString().trim()
            val nombre = textoNombre.text.toString().trim()
            val apellido = textoApellidos.text.toString().trim()
            val correo = textoCorreo2.text.toString().trim()

            if (nombre.isEmpty() ||
                apellido.isEmpty() ||
                correo.isEmpty() ||
                c1.isEmpty() ||
                c2.isEmpty()
            ) {
                errorVacio()

            } else if (!regexNombre.matches(nombre)) {
                errorNombre()

            } else if (!regexNombre.matches(apellido)) {
                errorApellido()

            } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
                errorGmail()

            } else if (c1 != c2) {
                errorCoincidencia()

            } else if (!regexClave.matches(c1)) {
                errorRequisitos()

            } else if (correoExisteLocal(correo)) {
                errorCorreoExiste()

            } else {
                registrarUsuario(nombre, apellido, correo, c1)
            }
        }
    }

    // ---------------- Diálogos de validación ----------------

    private fun errorVacio() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("Debe completar todos los campos.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorNombre() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Nombre inválido")
            .setContentText("El nombre solo puede contener letras y espacios.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorApellido() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Apellido inválido")
            .setContentText("El apellido solo puede contener letras y espacios.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorCoincidencia() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Error")
            .setContentText("Las contraseñas no coinciden.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorRequisitos() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Advertencia")
            .setContentText("La contraseña debe tener al menos 8 caracteres, una mayúscula, una minúscula, un número y un carácter especial.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorGmail() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Correo inválido")
            .setContentText("Por favor, ingresa un formato de correo válido (ejemplo@correo.com).")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    private fun errorCorreoExiste() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Correo ya registrado")
            .setContentText("Ya existe un usuario con este correo.")
            .setConfirmText("Entiendo")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
            }
            .show()
    }

    // ---------------- Registro: nube primero, local como respaldo ----------------

    private fun registrarUsuario(nom: String, ape: String, mai: String, cla: String) {
        // Diálogo de carga mientras se consulta la nube
        val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
        pDialog.titleText = "Cargando..."
        pDialog.setCancelable(false)
        pDialog.show()

        // La red nunca se usa en el hilo principal
        Thread {
            val resultado = ApiNube.registrar(nom, ape, mai, cla)

            val guardado = when (resultado) {
                // Está en la nube: se guarda también en el teléfono, ya sincronizado
                // Si la copia local falla no importa: MySQL ya lo tiene y es lo que manda
                ResultadoNube.OK -> {
                    guardarLocal(nom, ape, mai, cla, true)
                    true
                }

                // El correo ya estaba en la nube: no se guarda nada
                ResultadoNube.EXISTE -> false

                // Sin internet: se guarda solo en el teléfono como pendiente
                // y se programa la subida automática para cuando vuelva la conexión
                ResultadoNube.SIN_CONEXION ->
                    guardarLocal(nom, ape, mai, cla, false).also { ok ->
                        if (ok) {
                            try {
                                Sincronizacion.programar(applicationContext)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread

                when {
                    resultado == ResultadoNube.EXISTE -> mostrarCorreoExiste(pDialog)
                    guardado -> mostrarExito(pDialog)
                    else -> mostrarErrorGuardar(pDialog)
                }
            }
        }.start()
    }

    // Convierte el mismo diálogo de carga en éxito y vuelve a MenuUsuarios
    private fun mostrarExito(pDialog: SweetAlertDialog) {
        pDialog.changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
        pDialog.titleText = "¡Éxito!"
        pDialog.contentText = "El usuario se ha creado correctamente."
        pDialog.confirmText = "Aceptar"

        pDialog.setConfirmClickListener { dialog ->
            dialog.dismissWithAnimation()

            val intent = Intent(this, MenuUsuarios::class.java)
            // Si MenuUsuarios ya estaba abierto, lo recrea (así la lista se actualiza)
            // y evita apilar pantallas repetidas
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)

            finish()
        }
    }

    private fun mostrarCorreoExiste(pDialog: SweetAlertDialog) {
        pDialog.changeAlertType(SweetAlertDialog.WARNING_TYPE)
        pDialog.titleText = "Correo ya registrado"
        pDialog.contentText = "Ya existe un usuario con este correo."
        pDialog.confirmText = "Entiendo"

        pDialog.setConfirmClickListener { dialog ->
            dialog.dismissWithAnimation()
        }
    }

    private fun mostrarErrorGuardar(pDialog: SweetAlertDialog) {
        pDialog.changeAlertType(SweetAlertDialog.ERROR_TYPE)
        pDialog.titleText = "Error"
        pDialog.contentText = "No se pudo guardar el usuario. Inténtalo nuevamente." +
                if (ultimoErrorLocal.isNotEmpty()) "\n\nDetalle: $ultimoErrorLocal" else ""
        pDialog.confirmText = "Entiendo"

        pDialog.setConfirmClickListener { dialog ->
            dialog.dismissWithAnimation()
        }
    }

    // ---------------- Base de datos local ----------------

    private fun correoExisteLocal(correo: String): Boolean {
        return try {
            val db = ConexionDbHelper(this).readableDatabase
            val c = db.rawQuery(
                "SELECT 1 FROM USUARIOS WHERE EMAIL=? AND SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR}",
                arrayOf(correo)
            )
            val existe = c.count > 0
            c.close()
            db.close()
            existe
        } catch (e: Exception) {
            // Si SQLite falla, se deja que la nube decida si el correo ya existe
            e.printStackTrace()
            false
        }
    }

    // sincronizado = true  -> ya está en la nube
    // sincronizado = false -> pendiente de subir
    private fun guardarLocal(
        nom: String, ape: String, mai: String, cla: String, sincronizado: Boolean
    ): Boolean {
        var db: SQLiteDatabase? = null
        return try {
            db = ConexionDbHelper(this).writableDatabase
            val datos = ContentValues().apply {
                put("NOMBRE", nom)
                put("APELLIDO", ape)
                put("EMAIL", mai)
                put("CLAVE", cla)
                put("SINCRONIZADO", if (sincronizado) EstadoSync.SINCRONIZADO else EstadoSync.PENDIENTE_CREAR)
                // Si ya está en la nube, se guarda con qué correo la nube lo conoce
                if (sincronizado) put("EMAIL_NUBE", mai)
            }
            val fila = db.insert("USUARIOS", null, datos)
            if (fila == -1L) {
                ultimoErrorLocal = "el insert devolvió -1 (mira Logcat, etiqueta SQLiteDatabase)"
            }
            fila != -1L
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("RegistroLocal", "No se pudo guardar en SQLite: ${e.message}", e)
            ultimoErrorLocal = e.message ?: e.toString()
            false
        } finally {
            db?.close()
        }
    }
}
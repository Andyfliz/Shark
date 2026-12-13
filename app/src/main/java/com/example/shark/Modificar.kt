package com.example.shark

import android.content.ContentValues          // CAMBIO: nuevo import
import android.database.sqlite.SQLiteDatabase // CAMBIO: nuevo import
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

class Modificar : AppCompatActivity() {

    private lateinit var idusuario: TextView      // muestra el ID (no editable)
    private lateinit var textoNombre2: EditText
    private lateinit var textoApellidos2: EditText
    private lateinit var textoCorreo3: EditText
    private lateinit var btnEliminar: Button
    private lateinit var btnModificar: Button

    // Correo con el que MySQL conoce hoy al usuario (identifica la fila a modificar o eliminar)
    private var correoOriginal = ""

    // Solo letras (con tilde, ñ y ü) y espacios
    private val regexNombre = Regex("^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ ]+$")

    // CAMBIO: resultado de guardar un cambio pendiente en SQLite (modo sin internet)
    private enum class ResultadoLocal { OK, CORREO_EXISTE, ERROR }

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
        btnEliminar = findViewById(R.id.btnEliminar)
        btnModificar = findViewById(R.id.btnModificar)

        val id = intent.getIntExtra("Id", -1)
        val nombre = intent.getStringExtra("Nombre") ?: ""
        val apellido = intent.getStringExtra("Apellido") ?: ""
        val correo = intent.getStringExtra("Correo") ?: ""

        // Si se abrió sin un usuario no hay nada que modificar o eliminar.
        if (id == -1 || correo.isEmpty()) {
            Toast.makeText(this, "Selecciona un usuario de la lista", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        correoOriginal = correo

        idusuario.text = id.toString()
        idusuario.isEnabled = false   // el ID no se debe editar
        textoNombre2.setText(nombre)
        textoApellidos2.setText(apellido)
        textoCorreo3.setText(correo)

        btnModificar.setOnClickListener {
            if (camposValidos()) {
                confirmarModificar(
                    textoNombre2.text.toString().trim(),
                    textoApellidos2.text.toString().trim(),
                    textoCorreo3.text.toString().trim()
                )
            }
        }

        btnEliminar.setOnClickListener {
            confirmarEliminar()
        }
    }

    // ---------------- Validaciones ----------------

    // Devuelve true si todo está bien; si no, muestra el aviso correspondiente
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
    private fun errorNombre() =
        alerta("Nombre inválido", "El nombre solo puede contener letras y espacios.")
    private fun errorApellido() =
        alerta("Apellido inválido", "El apellido solo puede contener letras y espacios.")
    private fun errorGmail() =
        alerta("Correo inválido", "Ingrese un correo con un formato válido (ejemplo@correo.com).")

    // ---------------- Modificar ----------------

    private fun confirmarModificar(nombre: String, apellido: String, correo: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Está seguro?")
            .setContentText("¿Desea modificar la información de este usuario?")
            .setConfirmText("Sí, modificar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()

                val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
                pDialog.titleText = "Modificando datos..."
                pDialog.setCancelable(false)
                pDialog.show()

                // La red nunca se usa en el hilo principal
                Thread {
                    // clave vacía: el usuario ya existe en MySQL, solo se actualizan sus datos
                    val resultado = ApiNube.modificar(correoOriginal, nombre, apellido, correo, "")

                    if (resultado == ResultadoNube.OK) {
                        actualizarCopiaLocal(nombre, apellido, correo)
                    }

                    // CAMBIO: sin internet se guarda el cambio como pendiente en el teléfono
                    // y se programa la subida automática para cuando vuelva la conexión
                    val local: ResultadoLocal? =
                        if (resultado == ResultadoNube.SIN_CONEXION) {
                            modificarPendienteLocal(nombre, apellido, correo).also {
                                if (it == ResultadoLocal.OK) programarSincronizacion()
                            }
                        } else null

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread

                        when (resultado) {
                            ResultadoNube.OK -> {
                                pDialog.changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
                                pDialog.titleText = "¡Modificación exitosa!"
                                pDialog.contentText = "Los datos fueron modificados correctamente."
                                pDialog.confirmText = "Aceptar"
                                pDialog.setConfirmClickListener { d ->
                                    d.dismissWithAnimation()
                                    finish()
                                }
                            }
                            ResultadoNube.EXISTE -> {
                                pDialog.changeAlertType(SweetAlertDialog.WARNING_TYPE)
                                pDialog.titleText = "Correo ya registrado"
                                pDialog.contentText = "Ya existe otro usuario con este correo."
                                pDialog.confirmText = "Entiendo"
                                pDialog.setConfirmClickListener { d -> d.dismissWithAnimation() }
                            }
                            ResultadoNube.SIN_CONEXION -> {
                                // CAMBIO: ya no es un error, el cambio queda guardado en el teléfono
                                when (local) {
                                    ResultadoLocal.OK -> {
                                        pDialog.changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
                                        pDialog.titleText = "Modificación guardada"
                                        pDialog.contentText =
                                            "Sin conexión: el cambio se guardó en el teléfono y se subirá automáticamente cuando haya internet."
                                        pDialog.confirmText = "Aceptar"
                                        pDialog.setConfirmClickListener { d ->
                                            d.dismissWithAnimation()
                                            finish()
                                        }
                                    }
                                    ResultadoLocal.CORREO_EXISTE -> {
                                        pDialog.changeAlertType(SweetAlertDialog.WARNING_TYPE)
                                        pDialog.titleText = "Correo ya registrado"
                                        pDialog.contentText = "Ya existe otro usuario con este correo."
                                        pDialog.confirmText = "Entiendo"
                                        pDialog.setConfirmClickListener { d -> d.dismissWithAnimation() }
                                    }
                                    else -> {
                                        pDialog.changeAlertType(SweetAlertDialog.ERROR_TYPE)
                                        pDialog.titleText = "Error"
                                        pDialog.contentText =
                                            "No se pudo guardar la modificación en el teléfono. Inténtalo nuevamente."
                                        pDialog.confirmText = "Entiendo"
                                        pDialog.setConfirmClickListener { d -> d.dismissWithAnimation() }
                                    }
                                }
                            }
                        }
                    }
                }.start()
            }
            .setCancelClickListener { it.dismissWithAnimation() }
            .show()
    }

    // ---------------- Eliminar ----------------

    private fun confirmarEliminar() {
        // La eliminación siempre pide confirmación antes de ejecutarse
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Está seguro?")
            .setContentText("¿Desea eliminar la información de este usuario?")
            .setConfirmText("Sí, Eliminar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()

                val pDialog = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE)
                pDialog.titleText = "Eliminando datos..."
                pDialog.setCancelable(false)
                pDialog.show()

                Thread {
                    val resultado = ApiNube.eliminar(correoOriginal)

                    if (resultado == ResultadoNube.OK) {
                        eliminarCopiaLocal()
                    }

                    // CAMBIO: sin internet se marca como pendiente de eliminar (la app lo oculta)
                    // y se programa el borrado en la nube para cuando vuelva la conexión
                    val guardadoLocal: Boolean =
                        if (resultado != ResultadoNube.OK) {
                            eliminarPendienteLocal().also { if (it) programarSincronizacion() }
                        } else false

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread

                        if (resultado == ResultadoNube.OK) {
                            pDialog.changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
                            pDialog.titleText = "¡Eliminación exitosa!"
                            pDialog.contentText = "Los datos fueron eliminados correctamente."
                            pDialog.confirmText = "Aceptar"
                            pDialog.setConfirmClickListener { d ->
                                d.dismissWithAnimation()
                                finish()
                            }
                        } else if (guardadoLocal) {
                            // CAMBIO: eliminación diferida
                            pDialog.changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
                            pDialog.titleText = "Eliminación guardada"
                            pDialog.contentText =
                                "Sin conexión: el usuario se eliminó del teléfono y se borrará de la nube automáticamente cuando haya internet."
                            pDialog.confirmText = "Aceptar"
                            pDialog.setConfirmClickListener { d ->
                                d.dismissWithAnimation()
                                finish()
                            }
                        } else {
                            pDialog.changeAlertType(SweetAlertDialog.ERROR_TYPE)
                            pDialog.titleText = "Error"
                            pDialog.contentText =
                                "No se pudo eliminar. Inténtalo nuevamente."
                            pDialog.confirmText = "Entiendo"
                            pDialog.setConfirmClickListener { d -> d.dismissWithAnimation() }
                        }
                    }
                }.start()
            }
            .setCancelClickListener { it.dismissWithAnimation() }
            .show()
    }

    // ---------------- Copia local (SQLite) ----------------
    // MySQL manda. Estas funciones solo mantienen al día la copia del teléfono
    // que usa el login sin internet. Si algo falla aquí no se afecta la operación en la nube.

    private fun actualizarCopiaLocal(nombre: String, apellido: String, correo: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.execSQL(
                "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=?, EMAIL_NUBE=?, SINCRONIZADO=? " +
                        "WHERE EMAIL=? OR EMAIL_NUBE=?",
                arrayOf<Any>(
                    nombre, apellido, correo, correo, EstadoSync.SINCRONIZADO,
                    correoOriginal, correoOriginal
                )
            )
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun eliminarCopiaLocal() {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.execSQL(
                "DELETE FROM USUARIOS WHERE EMAIL=? OR EMAIL_NUBE=?",
                arrayOf<Any>(correoOriginal, correoOriginal)
            )
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ---------------- CAMBIO: modo sin internet ----------------

    // Programa la subida automática (WorkManager la ejecuta apenas haya internet)
    private fun programarSincronizacion() {
        try {
            Sincronizacion.programar(applicationContext)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Busca la fila local del usuario. Devuelve (ID, SINCRONIZADO) o (-1, -1) si no existe.
    // Ignora las filas ya marcadas para eliminar.
    private fun buscarFilaLocal(db: SQLiteDatabase): Pair<Int, Int> {
        db.rawQuery(
            "SELECT ID, SINCRONIZADO FROM USUARIOS " +
                    "WHERE (EMAIL=? OR EMAIL_NUBE=?) AND SINCRONIZADO<>?",
            arrayOf(correoOriginal, correoOriginal, EstadoSync.PENDIENTE_ELIMINAR.toString())
        ).use { c ->
            if (c.moveToFirst()) return Pair(c.getInt(0), c.getInt(1))
        }
        return Pair(-1, -1)
    }

    // Guarda la modificación en el teléfono como PENDIENTE_MODIFICAR.
    //  - Si el usuario aún no estaba en la nube (PENDIENTE_CREAR), solo actualiza sus datos:
    //    cuando se cree en la nube ya irá con los datos nuevos.
    //  - EMAIL_NUBE conserva el correo con el que la nube conoce hoy al usuario,
    //    para que el worker sepa qué fila modificar.
    //  - Si el usuario no existía en este teléfono (se creó desde otro dispositivo),
    //    se crea una fila local solo para recordar el cambio pendiente.
    private fun modificarPendienteLocal(
        nombre: String, apellido: String, correo: String
    ): ResultadoLocal {
        var db: SQLiteDatabase? = null
        return try {
            db = ConexionDbHelper(this).writableDatabase

            // ¿Otro usuario del teléfono ya usa el correo nuevo?
            if (correo != correoOriginal) {
                val usado = db.rawQuery(
                    "SELECT 1 FROM USUARIOS WHERE EMAIL=? AND SINCRONIZADO<>?",
                    arrayOf(correo, EstadoSync.PENDIENTE_ELIMINAR.toString())
                ).use { it.count > 0 }
                if (usado) return ResultadoLocal.CORREO_EXISTE
            }

            val (id, estado) = buscarFilaLocal(db)

            when {
                id == -1 -> {
                    val datos = ContentValues().apply {
                        put("NOMBRE", nombre)
                        put("APELLIDO", apellido)
                        put("EMAIL", correo)
                        put("CLAVE", "")
                        put("SINCRONIZADO", EstadoSync.PENDIENTE_MODIFICAR)
                        put("EMAIL_NUBE", correoOriginal)
                    }
                    if (db.insert("USUARIOS", null, datos) == -1L) return ResultadoLocal.ERROR
                }
                estado == EstadoSync.PENDIENTE_CREAR -> {
                    db.execSQL(
                        "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=? WHERE ID=?",
                        arrayOf<Any>(nombre, apellido, correo, id)
                    )
                }
                else -> {
                    db.execSQL(
                        "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=?, SINCRONIZADO=?, " +
                                "EMAIL_NUBE=COALESCE(NULLIF(EMAIL_NUBE,''), ?) WHERE ID=?",
                        arrayOf<Any>(
                            nombre, apellido, correo,
                            EstadoSync.PENDIENTE_MODIFICAR, correoOriginal, id
                        )
                    )
                }
            }
            ResultadoLocal.OK
        } catch (e: Exception) {
            e.printStackTrace()
            ResultadoLocal.ERROR
        } finally {
            db?.close()
        }
    }

    // Guarda la eliminación en el teléfono.
    //  - Si el usuario nunca llegó a la nube (PENDIENTE_CREAR), se borra de verdad:
    //    no hay nada que borrar en la nube.
    //  - Si ya estaba en la nube, se marca PENDIENTE_ELIMINAR (la app lo oculta)
    //    y el worker lo borra de la nube cuando haya internet.
    private fun eliminarPendienteLocal(): Boolean {
        var db: SQLiteDatabase? = null
        return try {
            db = ConexionDbHelper(this).writableDatabase
            val (id, estado) = buscarFilaLocal(db)

            when {
                id == -1 -> {
                    val datos = ContentValues().apply {
                        put("NOMBRE", "")
                        put("APELLIDO", "")
                        put("EMAIL", correoOriginal)
                        put("CLAVE", "")
                        put("SINCRONIZADO", EstadoSync.PENDIENTE_ELIMINAR)
                        put("EMAIL_NUBE", correoOriginal)
                    }
                    db.insert("USUARIOS", null, datos) != -1L
                }
                estado == EstadoSync.PENDIENTE_CREAR -> {
                    db.execSQL("DELETE FROM USUARIOS WHERE ID=?", arrayOf<Any>(id))
                    true
                }
                else -> {
                    db.execSQL(
                        "UPDATE USUARIOS SET SINCRONIZADO=?, " +
                                "EMAIL_NUBE=COALESCE(NULLIF(EMAIL_NUBE,''), ?) WHERE ID=?",
                        arrayOf<Any>(EstadoSync.PENDIENTE_ELIMINAR, correoOriginal, id)
                    )
                    true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            db?.close()
        }
    }
}
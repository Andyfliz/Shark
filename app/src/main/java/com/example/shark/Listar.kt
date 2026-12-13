package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import java.text.Normalizer

// Datos reales de cada usuario (vienen de MySQL o, sin internet, de SQLite)
data class Usuario(
    val id: Int,
    val nombre: String,
    val apellido: String,
    val correo: String
) {
    // Lo que se muestra en cada fila: nombre y apellido, y el correo debajo
    override fun toString() = "$nombre $apellido\n$correo"
}

class Listar : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText
    private lateinit var cola: RequestQueue

    private var todos: List<Usuario> = emptyList()        // lo que devolvió MySQL (o SQLite)
    private var visibles: ArrayList<Usuario> = ArrayList() // lo que se ve tras filtrar
    private lateinit var adapter: ArrayAdapter<Usuario>

    // CAMBIO: número de la carga más reciente. Sirve para ignorar respuestas viejas
    // (por ejemplo, la de una carga anterior que llega tarde después de volver de Modificar)
    private var version = 0

    // CAMBIO: número de la carga en la que la nube ya respondió bien (evita que la lista
    // local, que se muestra al instante, pise a la de la nube cuando esta ya llegó)
    private var versionConNube = -1

    // CAMBIO: el aviso "Sin conexión" se muestra una sola vez mientras siga sin internet
    private var avisoSinConexionMostrado = false

    // CAMBIO: diálogo visible ahora, para no apilar varios
    private var dialogoActual: SweetAlertDialog? = null

    override fun onStart() {
        super.onStart()
        // También al volver desde Modificar: la lista siempre se refresca desde MySQL
        cargarDesdeApi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_listar)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }

        listado = findViewById(R.id.lista)
        buscador = findViewById(R.id.buscador)
        cola = Volley.newRequestQueue(this)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, visibles)
        listado.adapter = adapter

        // Filtra mientras se escribe
        buscador.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filtrar(s?.toString() ?: "")
            }
        })

        // Al presionar un usuario se abre Modificar con todos sus datos
        listado.setOnItemClickListener { _, _, position, _ ->
            val usuario = visibles[position]
            val intent = Intent(this@Listar, Modificar::class.java).apply {
                putExtra("Id", usuario.id)
                putExtra("Nombre", usuario.nombre)
                putExtra("Apellido", usuario.apellido)
                putExtra("Correo", usuario.correo)
            }
            startActivity(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        version++                       // CAMBIO: nada pendiente debe tocar la pantalla ya cerrada
        cola.cancelAll(this)
        dialogoActual?.dismiss()
    }

    // Flecha "atrás" de la barra superior
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    // ---------------- Buscador ----------------

    // Minúsculas y sin acentos: "José" y "jose" se tratan igual
    // (la ñ también pasa a n, así "nuñez" encuentra "Nunez")
    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()

    private fun filtrar(texto: String) {
        val buscado = normalizar(texto)

        visibles.clear()
        if (buscado.isEmpty()) {
            visibles.addAll(todos)
        } else {
            visibles.addAll(todos.filter {
                // Busca en nombre, apellido o ambos juntos ("juan perez")
                normalizar("${it.nombre} ${it.apellido}").contains(buscado)
            })
        }
        adapter.notifyDataSetChanged()
    }

    // ---------------- Consulta a MySQL ----------------

    private fun cargarDesdeApi() {
        // CAMBIO: se descartan las cargas anteriores; solo vale la última
        cola.cancelAll(this)
        val miVersion = ++version

        // CAMBIO: la lista del teléfono se muestra AL INSTANTE; la nube la actualiza cuando
        // responde. Así, con internet pero con el servidor lento o caído, nunca se ve vacía.
        mostrarLocalInmediato(miVersion)

        val url = "http://52.71.146.29/apilistarusu.php"

        val request = JsonObjectRequest(
            Request.Method.GET, url, null,

            { response ->
                if (miVersion != version) return@JsonObjectRequest   // CAMBIO: respuesta vieja

                try {
                    if (response.getString("estado") != "ok") {
                        cargarDesdeLocal("No se pudo obtener la lista de usuarios.", false)
                        return@JsonObjectRequest
                    }

                    val arreglo = response.getJSONArray("usuarios")
                    val lista = ArrayList<Usuario>()
                    for (i in 0 until arreglo.length()) {
                        val o = arreglo.getJSONObject(i)
                        lista.add(
                            Usuario(
                                o.getInt("id"),
                                o.optString("nombre", ""),
                                o.optString("apellido", ""),
                                o.optString("email", "")
                            )
                        )
                    }

                    // CAMBIO: antes de mostrar la lista de la nube se aplican los cambios que
                    // todavía no se subieron (eliminados, modificados y creados sin internet).
                    // Así un usuario que ya eliminaste no reaparece mientras se sincroniza.
                    Thread {
                        // CAMBIO: cada vez que la nube responde bien, se guarda una copia en el
                        // teléfono. Así, si luego el servidor falla, la lista sigue completa.
                        guardarCopiaLocal(lista)
                        val ajustada = aplicarPendientesLocales(lista)
                        runOnUiThread {
                            if (miVersion != version || isFinishing || isDestroyed) {
                                return@runOnUiThread
                            }
                            avisoSinConexionMostrado = false
                            versionConNube = miVersion
                            todos = ajustada
                            // Mantiene el texto que ya estaba escrito en el buscador
                            filtrar(buscador.text.toString())
                        }
                    }.start()

                } catch (e: Exception) {
                    // CAMBIO: antes solo JSONException; cualquier fallo al leer la respuesta
                    // pasa al respaldo local en vez de cerrar la app
                    e.printStackTrace()
                    cargarDesdeLocal("La respuesta del servidor no es válida.", false)
                }
            },

            { error ->
                if (miVersion != version) return@JsonObjectRequest   // CAMBIO: error viejo

                error.printStackTrace()
                val codigo = error.networkResponse?.statusCode
                val mensaje = when {
                    codigo == 404 ->
                        "No se encontró apilistarusu.php en el servidor (error 404). Revisa que esté subido."
                    codigo != null && codigo >= 500 ->
                        "El servidor tuvo un error al listar los usuarios (error $codigo). Revisa el log de PHP."
                    codigo != null ->
                        "El servidor respondió con el error $codigo."
                    error is com.android.volley.ParseError ->
                        "El servidor respondió, pero no con un JSON válido. Abre la URL en el navegador para ver qué devuelve."
                    error is com.android.volley.TimeoutError ->
                        "El servidor tardó demasiado en responder."
                    else ->
                        "No se pudo conectar con el servidor. Revisa tu conexión a internet."
                }
                // CAMBIO: "sinRed" = no se pudo llegar al servidor (no es un fallo del servidor)
                val sinRed = codigo == null && error !is com.android.volley.ParseError
                cargarDesdeLocal(mensaje, sinRed)
            }
        )

        // CAMBIO: antes 8000 ms; con la lista local ya visible no hace falta esperar tanto
        request.retryPolicy = DefaultRetryPolicy(5000, 0, 1f)
        request.tag = this
        cola.add(request)
    }

    // ---------------- Respaldo local (SQLite) ----------------

    // Respaldo sin internet: lista los usuarios guardados en el teléfono.
    // CAMBIO: si no hay internet y no queda ningún usuario local (por ejemplo, acabas de
    // eliminar el último), eso NO es un error: se muestra la lista vacía con un aviso.
    // Solo se muestra el error técnico cuando el fallo fue del servidor y no hay respaldo.
    private fun cargarDesdeLocal(motivo: String, sinRed: Boolean) {
        val miVersion = version

        Thread {
            val lista = ArrayList<Usuario>()
            try {
                val db = ConexionDbHelper(this).readableDatabase
                db.rawQuery(
                    "SELECT ID, NOMBRE, APELLIDO, EMAIL FROM USUARIOS " +
                            "WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        lista.add(
                            Usuario(
                                c.getInt(0),
                                c.getString(1) ?: "",
                                c.getString(2) ?: "",
                                c.getString(3) ?: ""
                            )
                        )
                    }
                }
                db.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }

            runOnUiThread {
                if (miVersion != version || isFinishing || isDestroyed) return@runOnUiThread

                if (lista.isEmpty() && !sinRed) {
                    // Fallo del servidor y tampoco hay respaldo: sí es un error
                    errorCarga(motivo)
                    return@runOnUiThread
                }

                todos = lista
                filtrar(buscador.text.toString())

                // Aviso una sola vez mientras siga sin internet
                if (!avisoSinConexionMostrado) {
                    avisoSinConexionMostrado = true
                    // CAMBIO: si hay internet pero el servidor falla, el título lo dice
                    mostrarAviso(
                        SweetAlertDialog.WARNING_TYPE,
                        if (sinRed) "Sin conexión" else "Servidor no disponible",
                        if (lista.isEmpty())
                            "No hay usuarios guardados en el teléfono."
                        else
                            "Mostrando los usuarios guardados en el teléfono."
                    )
                }
            }
        }.start()
    }

    // CAMBIO: muestra de inmediato los usuarios guardados en el teléfono mientras la nube
    // responde. No muestra avisos ni errores: es solo para que la lista no se vea vacía.
    // Si la nube ya respondió (o hay una carga más nueva) no hace nada.
    private fun mostrarLocalInmediato(miVersion: Int) {
        Thread {
            val lista = ArrayList<Usuario>()
            try {
                val db = ConexionDbHelper(this).readableDatabase
                db.rawQuery(
                    "SELECT ID, NOMBRE, APELLIDO, EMAIL FROM USUARIOS " +
                            "WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        lista.add(
                            Usuario(
                                c.getInt(0),
                                c.getString(1) ?: "",
                                c.getString(2) ?: "",
                                c.getString(3) ?: ""
                            )
                        )
                    }
                }
                db.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (miVersion != version || versionConNube == miVersion) return@runOnUiThread
                if (lista.isEmpty()) return@runOnUiThread
                todos = lista
                filtrar(buscador.text.toString())
            }
        }.start()
    }

    // CAMBIO: guarda en SQLite los usuarios que llegaron de la nube, para poder listarlos
    // cuando el servidor no responda.
    //  - Si el usuario ya está en el teléfono y sincronizado, se actualizan sus datos
    //    (la clave local no se toca).
    //  - Si no está, se crea como sincronizado con la clave vacía (la lista de la nube no
    //    trae claves, así que ese usuario no puede iniciar sesión sin internet desde este
    //    teléfono, pero sí aparece en la lista).
    //  - Los que tienen cambios pendientes (crear, modificar o eliminar) no se tocan.
    private fun guardarCopiaLocal(lista: List<Usuario>) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.beginTransaction()
            try {
                for (u in lista) {
                    var id = -1
                    var estado = -1
                    db.rawQuery(
                        "SELECT ID, SINCRONIZADO FROM USUARIOS WHERE EMAIL=? OR EMAIL_NUBE=?",
                        arrayOf(u.correo, u.correo)
                    ).use { c ->
                        if (c.moveToFirst()) {
                            id = c.getInt(0)
                            estado = c.getInt(1)
                        }
                    }

                    if (id == -1) {
                        db.execSQL(
                            "INSERT INTO USUARIOS (NOMBRE, APELLIDO, EMAIL, CLAVE, SINCRONIZADO, EMAIL_NUBE) " +
                                    "VALUES (?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(
                                u.nombre, u.apellido, u.correo, "",
                                EstadoSync.SINCRONIZADO, u.correo
                            )
                        )
                    } else if (estado == EstadoSync.SINCRONIZADO) {
                        db.execSQL(
                            "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=?, EMAIL_NUBE=? WHERE ID=?",
                            arrayOf<Any>(u.nombre, u.apellido, u.correo, u.correo, id)
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
                db.close()
            }
        } catch (e: Exception) {
            // Si la copia falla no importa: la lista de la nube se muestra igual
            e.printStackTrace()
        }
    }

    // CAMBIO: aplica a la lista de la nube los cambios que aún no se subieron
    //  - PENDIENTE_ELIMINAR: se quita de la lista
    //  - PENDIENTE_MODIFICAR: se muestran los datos nuevos
    //  - PENDIENTE_CREAR: se agrega si la nube todavía no lo tiene
    // Si algo falla, devuelve la lista de la nube tal cual.
    private fun aplicarPendientesLocales(lista: List<Usuario>): List<Usuario> {
        val eliminados = HashSet<String>()
        val modificados = HashMap<String, Usuario>()   // clave: correo con el que la nube lo conoce
        val creados = ArrayList<Usuario>()

        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery(
                "SELECT ID, NOMBRE, APELLIDO, EMAIL, EMAIL_NUBE, SINCRONIZADO FROM USUARIOS " +
                        "WHERE SINCRONIZADO IN (${EstadoSync.PENDIENTE_CREAR}, " +
                        "${EstadoSync.PENDIENTE_MODIFICAR}, ${EstadoSync.PENDIENTE_ELIMINAR})",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val email = c.getString(3) ?: ""
                    val emailNube = (c.getString(4) ?: "").ifBlank { email }
                    val u = Usuario(c.getInt(0), c.getString(1) ?: "", c.getString(2) ?: "", email)

                    when (c.getInt(5)) {
                        EstadoSync.PENDIENTE_ELIMINAR -> eliminados.add(emailNube)
                        EstadoSync.PENDIENTE_MODIFICAR -> modificados[emailNube] = u
                        EstadoSync.PENDIENTE_CREAR -> creados.add(u)
                    }
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
            return lista
        }

        val resultado = ArrayList<Usuario>()
        for (u in lista) {
            if (u.correo in eliminados) continue
            val m = modificados[u.correo]
            resultado.add(
                if (m != null) u.copy(nombre = m.nombre, apellido = m.apellido, correo = m.correo)
                else u
            )
        }
        // Los creados sin internet que la nube aún no tiene
        for (u in creados) {
            if (resultado.none { it.correo == u.correo }) resultado.add(u)
        }
        return resultado
    }

    // ---------------- Diálogos ----------------

    // CAMBIO: un solo diálogo a la vez (el anterior se cierra antes de mostrar el nuevo)
    private fun mostrarAviso(tipo: Int, titulo: String, mensaje: String) {
        if (isFinishing || isDestroyed) return
        try {
            dialogoActual?.dismiss()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        dialogoActual = SweetAlertDialog(this, tipo)
            .setTitleText(titulo)
            .setContentText(mensaje)
            .setConfirmText("Entiendo")
            .setConfirmClickListener { it.dismissWithAnimation() }
        dialogoActual?.show()
    }

    private fun errorCarga(mensaje: String) {
        mostrarAviso(SweetAlertDialog.ERROR_TYPE, "Error", mensaje)
    }
}
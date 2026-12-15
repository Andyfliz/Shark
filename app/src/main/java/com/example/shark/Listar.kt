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

data class Usuario(
    val id: Int,
    val nombre: String,
    val apellido: String,
    val correo: String,
    val rol: String = "OPERADOR",
    val departamento: String = "SIN_ASIGNAR"
) {
    override fun toString() = "$nombre $apellido\n$correo [$rol - Depto: $departamento]"
}

class Listar : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText
    private lateinit var cola: RequestQueue

    private var todos: List<Usuario> = emptyList()
    private var visibles: ArrayList<Usuario> = ArrayList()
    private lateinit var adapter: ArrayAdapter<Usuario>

    private var version = 0
    private var versionConNube = -1
    private var avisoSinConexionMostrado = false
    private var dialogoActual: SweetAlertDialog? = null

    override fun onStart() {
        super.onStart()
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

        buscador.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filtrar(s?.toString() ?: "")
            }
        })

        listado.setOnItemClickListener { _, _, position, _ ->
            val usuario = visibles[position]
            val intent = Intent(this@Listar, Modificar::class.java).apply {
                putExtra("Id", usuario.id)
                putExtra("Nombre", usuario.nombre)
                putExtra("Apellido", usuario.apellido)
                putExtra("Correo", usuario.correo)
                putExtra("Rol", usuario.rol)
                putExtra("Depto", usuario.departamento)
            }
            startActivity(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        version++
        cola.cancelAll(this)
        dialogoActual?.dismiss()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()

    private fun filtrar(texto: String) {
        val buscado = normalizar(texto)
        val rolUsuario = SesionShark.getRol(this)
        val deptoUsuario = SesionShark.getDepartamento(this)
        val esAdminGlobal = rolUsuario.equals("SUPER_ADMIN", ignoreCase = true) || (rolUsuario.equals("ADMIN", ignoreCase = true) && (deptoUsuario.isBlank() || deptoUsuario.equals("TODOS", ignoreCase = true)))

        visibles.clear()
        val baseList = if (esAdminGlobal) {
            todos
        } else {
            todos.filter { it.departamento.equals(deptoUsuario, ignoreCase = true) }
        }

        if (buscado.isEmpty()) {
            visibles.addAll(baseList)
        } else {
            visibles.addAll(baseList.filter {
                normalizar("${it.nombre} ${it.apellido} ${it.correo} ${it.rol} ${it.departamento}").contains(buscado)
            })
        }
        adapter.notifyDataSetChanged()
    }

    private fun cargarDesdeApi() {
        cola.cancelAll(this)
        val miVersion = ++version
        mostrarLocalInmediato(miVersion)

        val url = "http://52.71.146.29/api_listar_usuarios.php"

        val request = JsonObjectRequest(
            Request.Method.GET, url, null,
            { response ->
                if (miVersion != version) return@JsonObjectRequest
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
                                o.optString("email", ""),
                                o.optString("rol", "OPERADOR"),
                                o.optString("departamento", "SIN_ASIGNAR")
                            )
                        )
                    }

                    Thread {
                        guardarCopiaLocal(lista)
                        val ajustada = aplicarPendientesLocales(lista)
                        runOnUiThread {
                            if (miVersion != version || isFinishing || isDestroyed) {
                                return@runOnUiThread
                            }
                            avisoSinConexionMostrado = false
                            versionConNube = miVersion
                            todos = ajustada
                            filtrar(buscador.text.toString())
                        }
                    }.start()

                } catch (e: Exception) {
                    e.printStackTrace()
                    // Fallback a apilistarusu.php si api_listar_usuarios.php tuviera otra estructura
                    cargarDesdeApiAlternativa(miVersion)
                }
            },
            { error ->
                if (miVersion != version) return@JsonObjectRequest
                error.printStackTrace()
                cargarDesdeApiAlternativa(miVersion)
            }
        )
        request.retryPolicy = DefaultRetryPolicy(5000, 0, 1f)
        request.tag = this
        cola.add(request)
    }

    private fun cargarDesdeApiAlternativa(miVersion: Int) {
        val urlAlt = "http://52.71.146.29/apilistarusu.php"
        val requestAlt = JsonObjectRequest(
            Request.Method.GET, urlAlt, null,
            { response ->
                if (miVersion != version) return@JsonObjectRequest
                try {
                    val arreglo = response.getJSONArray("usuarios")
                    val lista = ArrayList<Usuario>()
                    for (i in 0 until arreglo.length()) {
                        val o = arreglo.getJSONObject(i)
                        lista.add(
                            Usuario(
                                o.getInt("id"),
                                o.optString("nombre", ""),
                                o.optString("apellido", ""),
                                o.optString("email", ""),
                                o.optString("rol", "OPERADOR"),
                                o.optString("departamento", "SIN_ASIGNAR")
                            )
                        )
                    }
                    Thread {
                        guardarCopiaLocal(lista)
                        val ajustada = aplicarPendientesLocales(lista)
                        runOnUiThread {
                            if (miVersion != version || isFinishing || isDestroyed) return@runOnUiThread
                            todos = ajustada
                            filtrar(buscador.text.toString())
                        }
                    }.start()
                } catch (e: Exception) {
                    cargarDesdeLocal("Servidor no disponible", true)
                }
            },
            { cargarDesdeLocal("Sin conexión con el servidor", true) }
        )
        requestAlt.retryPolicy = DefaultRetryPolicy(5000, 0, 1f)
        requestAlt.tag = this
        cola.add(requestAlt)
    }

    private fun cargarDesdeLocal(motivo: String, sinRed: Boolean) {
        val miVersion = version
        Thread {
            val lista = ArrayList<Usuario>()
            try {
                val db = ConexionDbHelper(this).readableDatabase
                db.rawQuery(
                    "SELECT ID, NOMBRE, APELLIDO, EMAIL, ROL, DEPARTAMENTO FROM USUARIOS " +
                            "WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        lista.add(
                            Usuario(
                                c.getInt(0),
                                c.getString(1) ?: "",
                                c.getString(2) ?: "",
                                c.getString(3) ?: "",
                                c.getString(4) ?: "OPERADOR",
                                c.getString(5) ?: "SIN_ASIGNAR"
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
                    errorCarga(motivo)
                    return@runOnUiThread
                }
                todos = lista
                filtrar(buscador.text.toString())
            }
        }.start()
    }

    private fun mostrarLocalInmediato(miVersion: Int) {
        Thread {
            val lista = ArrayList<Usuario>()
            try {
                val db = ConexionDbHelper(this).readableDatabase
                db.rawQuery(
                    "SELECT ID, NOMBRE, APELLIDO, EMAIL, ROL, DEPARTAMENTO FROM USUARIOS " +
                            "WHERE SINCRONIZADO<>${EstadoSync.PENDIENTE_ELIMINAR} ORDER BY NOMBRE",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        lista.add(
                            Usuario(
                                c.getInt(0),
                                c.getString(1) ?: "",
                                c.getString(2) ?: "",
                                c.getString(3) ?: "",
                                c.getString(4) ?: "OPERADOR",
                                c.getString(5) ?: "SIN_ASIGNAR"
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
                            "INSERT INTO USUARIOS (NOMBRE, APELLIDO, EMAIL, ROL, DEPARTAMENTO, CLAVE, SINCRONIZADO, EMAIL_NUBE) " +
                                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(
                                u.nombre, u.apellido, u.correo, u.rol, u.departamento, "",
                                EstadoSync.SINCRONIZADO, u.correo
                            )
                        )
                    } else if (estado == EstadoSync.SINCRONIZADO) {
                        db.execSQL(
                            "UPDATE USUARIOS SET NOMBRE=?, APELLIDO=?, EMAIL=?, ROL=?, DEPARTAMENTO=?, EMAIL_NUBE=? WHERE ID=?",
                            arrayOf<Any>(u.nombre, u.apellido, u.correo, u.rol, u.departamento, u.correo, id)
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
                db.close()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun aplicarPendientesLocales(lista: List<Usuario>): List<Usuario> {
        val eliminados = HashSet<String>()
        val modificados = HashMap<String, Usuario>()
        val creados = ArrayList<Usuario>()

        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery(
                "SELECT ID, NOMBRE, APELLIDO, EMAIL, ROL, DEPARTAMENTO, EMAIL_NUBE, SINCRONIZADO FROM USUARIOS " +
                        "WHERE SINCRONIZADO IN (${EstadoSync.PENDIENTE_CREAR}, " +
                        "${EstadoSync.PENDIENTE_MODIFICAR}, ${EstadoSync.PENDIENTE_ELIMINAR})",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val email = c.getString(3) ?: ""
                    val u = Usuario(
                        c.getInt(0),
                        c.getString(1) ?: "",
                        c.getString(2) ?: "",
                        email,
                        c.getString(4) ?: "OPERADOR",
                        c.getString(5) ?: "SIN_ASIGNAR"
                    )
                    val emailNube = (c.getString(6) ?: "").ifBlank { email }

                    when (c.getInt(7)) {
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
                if (m != null) u.copy(nombre = m.nombre, apellido = m.apellido, correo = m.correo, rol = m.rol, departamento = m.departamento)
                else u
            )
        }
        for (u in creados) {
            if (resultado.none { it.correo == u.correo }) resultado.add(u)
        }
        return resultado
    }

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

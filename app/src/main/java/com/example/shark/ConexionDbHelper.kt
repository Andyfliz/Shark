package com.example.shark

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// =====================================================================
// ESTADOS DE SINCRONIZACIÓN (columna SINCRONIZADO de la tabla local)
// =====================================================================
object EstadoSync {
    const val PENDIENTE_CREAR = 0      // solo existe en el teléfono: falta crearlo en la nube
    const val SINCRONIZADO = 1         // igual en el teléfono y en la nube
    const val PENDIENTE_MODIFICAR = 2  // se modificó sin internet: falta actualizarlo en la nube
    const val PENDIENTE_ELIMINAR = 3   // se eliminó sin internet: falta borrarlo de la nube (la app lo oculta)
}

// =====================================================================
// BASE DE DATOS LOCAL
// =====================================================================
class ConexionDbHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    // SINCRONIZADO: ver EstadoSync
    // EMAIL_NUBE: el correo con el que la nube conoce a este usuario
    val sql = "CREATE TABLE IF NOT EXISTS USUARIOS (ID INTEGER PRIMARY KEY, NOMBRE TEXT, APELLIDO TEXT, EMAIL TEXT, CLAVE TEXT, SINCRONIZADO INTEGER DEFAULT 0, EMAIL_NUBE TEXT)"

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(sql)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Por si la tabla no existe
        db.execSQL(sql)

        // Solo se agregan las columnas que falten, sin borrar usuarios
        if (!columnaExiste(db, "SINCRONIZADO")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN SINCRONIZADO INTEGER DEFAULT 0")
        }
        if (!columnaExiste(db, "EMAIL_NUBE")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN EMAIL_NUBE TEXT")
            // Los que ya estaban sincronizados tienen en la nube el mismo correo que en el teléfono
            db.execSQL("UPDATE USUARIOS SET EMAIL_NUBE = EMAIL WHERE SINCRONIZADO = 1")
        }
    }

    private fun columnaExiste(db: SQLiteDatabase, columna: String): Boolean {
        db.rawQuery("PRAGMA table_info(USUARIOS)", null).use { c ->
            val i = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (c.getString(i).equals(columna, ignoreCase = true)) return true
            }
        }
        return false
    }

    companion object {
        private const val DATABASE_NAME = "CRUD"
        private const val DATABASE_VERSION = 5   // subido de 3 para que onUpgrade se ejecute
    }
}

// =====================================================================
// SINCRONIZACIÓN CON LA NUBE
// =====================================================================
enum class ResultadoNube {
    OK,             // la operación se hizo en la nube
    EXISTE,         // conflicto: el correo ya lo usa otro usuario en la nube
    SIN_CONEXION    // no hubo internet o el servidor no respondió bien
}

// Habla con las APIs de la nube. Son llamadas "bloqueantes": nunca usarlas en el hilo principal.
object ApiNube {
    private const val BASE = "http://52.71.146.29/"

    fun registrar(nombre: String, apellido: String, email: String, clave: String): ResultadoNube =
        interpretar(
            llamar(
                "apiregistrousu.php",
                "nombre" to nombre, "apellido" to apellido, "email" to email, "clave" to clave
            )
        )

    // emailActual = el correo con el que la nube conoce hoy a este usuario
    fun modificar(
        emailActual: String, nombre: String, apellido: String, emailNuevo: String, clave: String
    ): ResultadoNube =
        interpretar(
            llamar(
                "apimodificarusu.php",
                "email_actual" to emailActual, "nombre" to nombre,
                "apellido" to apellido, "email" to emailNuevo, "clave" to clave
            )
        )

    fun eliminar(email: String): ResultadoNube =
        interpretar(llamar("apieliminarusu.php", "email" to email))

    private fun interpretar(estado: String?): ResultadoNube = when (estado) {
        "ok" -> ResultadoNube.OK
        "existe" -> ResultadoNube.EXISTE
        else -> ResultadoNube.SIN_CONEXION
    }

    // Devuelve el campo "estado" de la respuesta, o null si no hubo conexión / respuesta válida
    private fun llamar(archivo: String, vararg params: Pair<String, String>): String? {
        val conexion = URL(BASE + archivo).openConnection() as HttpURLConnection
        return try {
            val cuerpo = params.joinToString("&") { "${enc(it.first)}=${enc(it.second)}" }

            conexion.requestMethod = "POST"
            conexion.connectTimeout = 2500
            conexion.readTimeout = 2500
            conexion.doOutput = true
            conexion.setRequestProperty(
                "Content-Type", "application/x-www-form-urlencoded; charset=UTF-8"
            )
            conexion.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }

            if (conexion.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                val texto = conexion.inputStream.bufferedReader().use { it.readText() }
                JSONObject(texto).getString("estado")
            }
        } catch (e: Exception) {
            null
        } finally {
            conexion.disconnect()
        }
    }

    private fun enc(texto: String) = URLEncoder.encode(texto, "UTF-8")
}

private data class Pendiente(
    val id: Int,
    val nombre: String,
    val apellido: String,
    val email: String,
    val clave: String,
    val emailNube: String
)

// Tarea en segundo plano: sube a la nube todo lo que quedó pendiente en el teléfono
class SincronizarWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val db = ConexionDbHelper(applicationContext).writableDatabase
        try {
            // 1) ELIMINACIONES primero (por si alguien volvió a registrar el mismo correo)
            for (p in leerPendientes(db, EstadoSync.PENDIENTE_ELIMINAR)) {
                val resultado = ApiNube.eliminar(p.emailNube.ifBlank { p.email })
                if (resultado == ResultadoNube.SIN_CONEXION) return Result.retry()

                db.execSQL(
                    "DELETE FROM USUARIOS WHERE ID=? AND SINCRONIZADO=?",
                    arrayOf<Any>(p.id, EstadoSync.PENDIENTE_ELIMINAR)
                )
            }

            // 2) MODIFICACIONES
            for (p in leerPendientes(db, EstadoSync.PENDIENTE_MODIFICAR)) {
                val emailEnNube = p.emailNube.ifBlank { p.email }
                val resultado = ApiNube.modificar(emailEnNube, p.nombre, p.apellido, p.email, p.clave)

                when (resultado) {
                    ResultadoNube.OK ->
                        marcarSincronizado(db, p, EstadoSync.PENDIENTE_MODIFICAR, p.email)
                    // Conflicto de correo: se deja de reintentar y la nube conserva su correo anterior
                    ResultadoNube.EXISTE ->
                        marcarSincronizado(db, p, EstadoSync.PENDIENTE_MODIFICAR, emailEnNube)
                    ResultadoNube.SIN_CONEXION -> return Result.retry()
                }
            }

            // 3) CREACIONES
            for (p in leerPendientes(db, EstadoSync.PENDIENTE_CREAR)) {
                val resultado = ApiNube.registrar(p.nombre, p.apellido, p.email, p.clave)

                when (resultado) {
                    // OK o EXISTE: ya está en la nube, no hay nada más que subir
                    ResultadoNube.OK, ResultadoNube.EXISTE ->
                        marcarSincronizado(db, p, EstadoSync.PENDIENTE_CREAR, p.email)
                    ResultadoNube.SIN_CONEXION -> return Result.retry()
                }
            }

            return Result.success()
        } finally {
            db.close()
        }
    }

    private fun leerPendientes(db: SQLiteDatabase, estado: Int): List<Pendiente> {
        val lista = ArrayList<Pendiente>()
        val c = db.rawQuery(
            "SELECT ID, NOMBRE, APELLIDO, EMAIL, CLAVE, EMAIL_NUBE FROM USUARIOS WHERE SINCRONIZADO=?",
            arrayOf(estado.toString())
        )
        while (c.moveToNext()) {
            lista.add(
                Pendiente(
                    c.getInt(0),
                    c.getString(1) ?: "",
                    c.getString(2) ?: "",
                    c.getString(3) ?: "",
                    c.getString(4) ?: "",
                    c.getString(5) ?: ""
                )
            )
        }
        c.close()
        return lista
    }

    // Solo marca como sincronizado si el usuario NO cambió mientras se subía.
    // Si cambió, queda pendiente y se vuelve a subir en la siguiente pasada.
    private fun marcarSincronizado(
        db: SQLiteDatabase, p: Pendiente, estadoEsperado: Int, emailNube: String
    ) {
        db.execSQL(
            "UPDATE USUARIOS SET SINCRONIZADO=?, EMAIL_NUBE=? " +
                    "WHERE ID=? AND SINCRONIZADO=? AND NOMBRE=? AND APELLIDO=? AND EMAIL=?",
            arrayOf<Any>(
                EstadoSync.SINCRONIZADO, emailNube,
                p.id, estadoEsperado, p.nombre, p.apellido, p.email
            )
        )
    }
}

object Sincronizacion {
    // Programa la subida: WorkManager la ejecuta apenas haya internet, incluso con la app cerrada
    fun programar(context: Context) {
        val restricciones = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val trabajo = OneTimeWorkRequestBuilder<SincronizarWorker>()
            .setConstraints(restricciones)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "sync_usuarios",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            trabajo
        )
    }
}
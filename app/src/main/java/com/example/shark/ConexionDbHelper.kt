package com.example.shark

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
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

    val sqlUsuarios = "CREATE TABLE IF NOT EXISTS USUARIOS (ID INTEGER PRIMARY KEY, NOMBRE TEXT, APELLIDO TEXT, EMAIL TEXT, CLAVE TEXT, ROL TEXT DEFAULT 'OPERADOR', DEPARTAMENTO TEXT DEFAULT 'TODOS', SINCRONIZADO INTEGER DEFAULT 0, EMAIL_NUBE TEXT)"
    val sqlDepartamentos = "CREATE TABLE IF NOT EXISTS DEPARTAMENTOS (ID INTEGER PRIMARY KEY AUTOINCREMENT, NUMERO TEXT, TORRE TEXT, PROPIETARIO TEXT, TELEFONO TEXT)"
    val sqlAccesos = "CREATE TABLE IF NOT EXISTS ACCESOS (ID INTEGER PRIMARY KEY AUTOINCREMENT, FECHA_HORA TEXT, DEPARTAMENTO TEXT, RFID_CODIGO TEXT, TIPO_ACCESO TEXT, ESTADO TEXT)"
    val sqlRfid = "CREATE TABLE IF NOT EXISTS RFID_CARDS (ID INTEGER PRIMARY KEY AUTOINCREMENT, CODIGO TEXT, DEPTO TEXT, USUARIO TEXT, TIPO TEXT, ESTADO TEXT)"

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(sqlUsuarios)
        db.execSQL(sqlDepartamentos)
        db.execSQL(sqlAccesos)
        db.execSQL(sqlRfid)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL(sqlUsuarios)
        db.execSQL(sqlDepartamentos)
        db.execSQL(sqlAccesos)
        db.execSQL(sqlRfid)

        if (!columnaExiste(db, "SINCRONIZADO")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN SINCRONIZADO INTEGER DEFAULT 0")
        }
        if (!columnaExiste(db, "EMAIL_NUBE")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN EMAIL_NUBE TEXT")
            db.execSQL("UPDATE USUARIOS SET EMAIL_NUBE = EMAIL WHERE SINCRONIZADO = 1")
        }
        if (!columnaExiste(db, "ROL")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN ROL TEXT DEFAULT 'OPERADOR'")
        }
        if (!columnaExiste(db, "DEPARTAMENTO")) {
            db.execSQL("ALTER TABLE USUARIOS ADD COLUMN DEPARTAMENTO TEXT DEFAULT 'TODOS'")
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
        private const val DATABASE_VERSION = 7   // actualizado para incluir ROL y DEPARTAMENTO en USUARIOS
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


package com.example.shark

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters

object Sincronizacion {

    fun programar(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "SyncNube",
                ExistingWorkPolicy.KEEP,
                request
            )

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

class SyncWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    private data class UsuarioPendiente(
        val id: Int,
        val nombre: String,
        val apellido: String,
        val email: String,
        val clave: String,
        val emailNube: String,
        val estado: Int
    )

    override fun doWork(): Result {

        val dbHelper = ConexionDbHelper(applicationContext)
        var db: SQLiteDatabase? = null

        return try {

            db = dbHelper.writableDatabase

            // 1. Obtener todos los usuarios pendientes.
            val pendientes = mutableListOf<UsuarioPendiente>()

            db.rawQuery(
                """
                SELECT ID, NOMBRE, APELLIDO, EMAIL, CLAVE,
                       EMAIL_NUBE, SINCRONIZADO
                FROM USUARIOS
                WHERE SINCRONIZADO IN (
                    ${EstadoSync.PENDIENTE_CREAR},
                    ${EstadoSync.PENDIENTE_MODIFICAR},
                    ${EstadoSync.PENDIENTE_ELIMINAR}
                )
                ORDER BY ID
                """.trimIndent(),
                null
            ).use { cursor ->

                while (cursor.moveToNext()) {

                    val email = cursor.getString(3) ?: ""

                    pendientes.add(
                        UsuarioPendiente(
                            id = cursor.getInt(0),
                            nombre = cursor.getString(1) ?: "",
                            apellido = cursor.getString(2) ?: "",
                            email = email,
                            clave = cursor.getString(4) ?: "",
                            emailNube = (cursor.getString(5) ?: "")
                                .ifBlank { email },
                            estado = cursor.getInt(6)
                        )
                    )
                }
            }

            // 2. Procesar cada usuario pendiente.
            for (usuario in pendientes) {

                val resultado = when (usuario.estado) {

                    // CREAR USUARIO EN LA NUBE
                    EstadoSync.PENDIENTE_CREAR -> {

                        ApiNube.registrar(
                            usuario.nombre,
                            usuario.apellido,
                            usuario.email,
                            usuario.clave
                        )
                    }

                    // MODIFICAR USUARIO EN LA NUBE
                    EstadoSync.PENDIENTE_MODIFICAR -> {

                        ApiNube.modificar(
                            usuario.emailNube,
                            usuario.nombre,
                            usuario.apellido,
                            usuario.email,
                            ""
                        )
                    }

                    // ELIMINAR USUARIO DE LA NUBE
                    EstadoSync.PENDIENTE_ELIMINAR -> {

                        ApiNube.eliminar(usuario.emailNube)
                    }

                    else -> continue
                }

                when (resultado) {

                    ResultadoNube.OK -> {

                        when (usuario.estado) {

                            // El usuario ya existe en ambos lados.
                            EstadoSync.PENDIENTE_CREAR,
                            EstadoSync.PENDIENTE_MODIFICAR -> {

                                db.execSQL(
                                    """
                                    UPDATE USUARIOS
                                    SET SINCRONIZADO = ?,
                                        EMAIL_NUBE = EMAIL
                                    WHERE ID = ?
                                    """.trimIndent(),
                                    arrayOf<Any>(
                                        EstadoSync.SINCRONIZADO,
                                        usuario.id
                                    )
                                )
                            }

                            // El usuario ya fue eliminado de la nube.
                            EstadoSync.PENDIENTE_ELIMINAR -> {

                                db.delete(
                                    "USUARIOS",
                                    "ID = ?",
                                    arrayOf(usuario.id.toString())
                                )
                            }
                        }
                    }

                    // No hay conexión o el servidor no respondió.
                    ResultadoNube.SIN_CONEXION -> {
                        return Result.retry()
                    }

                    // Conflicto de correo: se conserva el pendiente
                    // para no perder ni sobrescribir información.
                    ResultadoNube.EXISTE -> {
                        // No se modifica el estado local.
                    }
                }
            }

            // Todas las operaciones se procesaron.
            // Los posibles conflictos permanecen pendientes.
            Result.success()

        } catch (e: Exception) {

            e.printStackTrace()
            Result.retry()

        } finally {

            db?.close()
            dbHelper.close()
        }
    }
}


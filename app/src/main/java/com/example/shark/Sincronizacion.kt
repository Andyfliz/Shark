
package com.example.shark

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf

private const val TAG_SYNC = "SYNC_SHARK"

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

            Log.i(TAG_SYNC, "Solicitud de sincronización programada")

        } catch (e: Exception) {
            Log.e(TAG_SYNC, "Error al programar sincronización", e)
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

        Log.i(TAG_SYNC, "========== INICIO SYNC WORKER ==========")

        val dbHelper = ConexionDbHelper(applicationContext)
        var db: SQLiteDatabase? = null

        return try {

            db = dbHelper.writableDatabase

            val pendientes = mutableListOf<UsuarioPendiente>()
            val conflictos = mutableListOf<Int>()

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

            Log.i(
                TAG_SYNC,
                "Usuarios pendientes encontrados: ${pendientes.size}"
            )

            for (usuario in pendientes) {

                Log.i(
                    TAG_SYNC,
                    "Procesando ID=${usuario.id}, estado=${usuario.estado}"
                )

                val resultado = when (usuario.estado) {

                    EstadoSync.PENDIENTE_CREAR -> {
                        ApiNube.registrar(
                            usuario.nombre,
                            usuario.apellido,
                            usuario.email,
                            usuario.clave
                        )
                    }

                    EstadoSync.PENDIENTE_MODIFICAR -> {
                        ApiNube.modificar(
                            usuario.emailNube,
                            usuario.nombre,
                            usuario.apellido,
                            usuario.email,
                            ""
                        )
                    }

                    EstadoSync.PENDIENTE_ELIMINAR -> {
                        ApiNube.eliminar(usuario.emailNube)
                    }

                    else -> continue
                }

                Log.i(
                    TAG_SYNC,
                    "Resultado ID=${usuario.id}: $resultado"
                )

                when (resultado) {

                    ResultadoNube.OK -> {

                        when (usuario.estado) {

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

                                Log.i(
                                    TAG_SYNC,
                                    "ID=${usuario.id} sincronizado correctamente"
                                )
                            }

                            EstadoSync.PENDIENTE_ELIMINAR -> {

                                db.delete(
                                    "USUARIOS",
                                    "ID = ?",
                                    arrayOf(usuario.id.toString())
                                )

                                Log.i(
                                    TAG_SYNC,
                                    "ID=${usuario.id} eliminado localmente"
                                )
                            }
                        }
                    }

                    ResultadoNube.SIN_CONEXION -> {

                        Log.e(
                            TAG_SYNC,
                            "Error de comunicación. Se reintentará."
                        )

                        return Result.retry()
                    }

                    ResultadoNube.EXISTE -> {

                        conflictos.add(usuario.id)

                        Log.w(
                            TAG_SYNC,
                            "Conflicto en ID=${usuario.id}. " +
                                    "Se conserva como pendiente."
                        )
                    }
                }
            }

            if (conflictos.isNotEmpty()) {

                val ids = conflictos.joinToString(",")

                Log.e(
                    TAG_SYNC,
                    "Sincronización finalizada con conflictos. IDs: $ids"
                )

                Result.failure(
                    workDataOf("conflictos_ids" to ids)
                )

            } else {

                Log.i(
                    TAG_SYNC,
                    "========== SINCRONIZACIÓN COMPLETADA =========="
                )

                Result.success()
            }

        } catch (e: Exception) {

            Log.e(TAG_SYNC, "Error durante la sincronización", e)

            Result.retry()

        } finally {

            db?.close()
            dbHelper.close()
        }
    }
}

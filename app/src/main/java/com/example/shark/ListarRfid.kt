package com.example.shark

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

data class DispositivoRfid(
    val id: Int,
    val codigo: String,
    val depto: String,
    val usuario: String,
    val tipo: String,
    val estado: String
) {
    override fun toString(): String = "[$tipo] UID: $codigo\nDepto $depto - Usuario: $usuario\nEstado: $estado"
}

class ListarRfid : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText

    private val todos = ArrayList<DispositivoRfid>()
    private val visibles = ArrayList<DispositivoRfid>()
    private lateinit var adapter: ArrayAdapter<DispositivoRfid>

    override fun onResume() {
        super.onResume()
        cargarRfid()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_listar_rfid)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        listado = findViewById(R.id.listaRfid)
        buscador = findViewById(R.id.buscadorRfid)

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
            val item = visibles[position]
            val intent = Intent(this, ModificarRfid::class.java).apply {
                putExtra("id", item.id)
                putExtra("codigo", item.codigo)
                putExtra("depto", item.depto)
                putExtra("usuario", item.usuario)
                putExtra("tipo", item.tipo)
                putExtra("estado", item.estado)
            }
            startActivity(intent)
        }
    }

    private fun cargarRfid() {
        todos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, CODIGO, DEPTO, USUARIO, TIPO, ESTADO FROM RFID_CARDS ORDER BY ID DESC", null).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        DispositivoRfid(
                            c.getInt(0),
                            c.getString(1),
                            c.getString(2),
                            c.getString(3),
                            c.getString(4),
                            c.getString(5)
                        )
                    )
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        filtrar(buscador.text.toString())
    }

    private fun filtrar(texto: String) {
        val query = texto.lowercase().trim()
        visibles.clear()
        if (query.isEmpty()) {
            visibles.addAll(todos)
        } else {
            visibles.addAll(todos.filter {
                it.codigo.lowercase().contains(query) ||
                        it.usuario.lowercase().contains(query) ||
                        it.depto.lowercase().contains(query) ||
                        it.tipo.lowercase().contains(query) ||
                        it.estado.lowercase().contains(query)
            })
        }
        adapter.notifyDataSetChanged()
    }
}

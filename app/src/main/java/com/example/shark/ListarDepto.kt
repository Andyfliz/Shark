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

data class DeptoItem(
    val id: Int,
    val numero: String,
    val torre: String,
    val propietario: String,
    val telefono: String
) {
    override fun toString(): String = "Depto $numero ($torre)\nPropietario: $propietario - Tel: $telefono"
}

class ListarDepto : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText

    private val todos = ArrayList<DeptoItem>()
    private val visibles = ArrayList<DeptoItem>()
    private lateinit var adapter: ArrayAdapter<DeptoItem>

    override fun onResume() {
        super.onResume()
        cargarDepartamentos()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_listar_depto)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        listado = findViewById(R.id.listaDepto)
        buscador = findViewById(R.id.buscadorDepto)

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
            val intent = Intent(this, ModificarDepto::class.java).apply {
                putExtra("id", item.id)
                putExtra("numero", item.numero)
                putExtra("torre", item.torre)
                putExtra("propietario", item.propietario)
                putExtra("telefono", item.telefono)
            }
            startActivity(intent)
        }
    }

    private fun cargarDepartamentos() {
        todos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, NUMERO, TORRE, PROPIETARIO, TELEFONO FROM DEPARTAMENTOS ORDER BY TORRE, NUMERO", null).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        DeptoItem(
                            c.getInt(0),
                            c.getString(1),
                            c.getString(2),
                            c.getString(3),
                            c.getString(4)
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
                it.numero.lowercase().contains(query) ||
                        it.torre.lowercase().contains(query) ||
                        it.propietario.lowercase().contains(query) ||
                        it.telefono.lowercase().contains(query)
            })
        }
        adapter.notifyDataSetChanged()
    }
}

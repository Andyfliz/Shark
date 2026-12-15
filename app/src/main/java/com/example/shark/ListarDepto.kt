package com.example.shark

import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException

data class DeptoItem(
    val id: Int,
    val numero: String,
    val torre: String,
    val propietario: String,
    val telefono: String
)

class DeptoAdapter(
    context: android.content.Context,
    private val items: List<DeptoItem>
) : ArrayAdapter<DeptoItem>(context, R.layout.item_depto, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: android.view.LayoutInflater.from(context)
            .inflate(R.layout.item_depto, parent, false)
        val item = getItem(position) ?: return view

        val num = view.findViewById<TextView>(R.id.txtDeptoNum)
        val torre = view.findViewById<TextView>(R.id.txtDeptoTorre)
        val prop = view.findViewById<TextView>(R.id.txtDeptoPropietario)
        val tel = view.findViewById<TextView>(R.id.txtDeptoTelefono)

        num.text = "Departamento ${item.numero}"
        torre.text = item.torre
        prop.text = "Propietario: ${item.propietario}"
        tel.text = "Tel: ${item.telefono}"

        return view
    }
}

class ListarDepto : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText
    private lateinit var lblVacio: TextView
    private lateinit var cola: RequestQueue

    private val todos = ArrayList<DeptoItem>()
    private val visibles = ArrayList<DeptoItem>()
    private lateinit var adapter: DeptoAdapter

    override fun onResume() {
        super.onResume()
        cargarDeptosDesdeApi()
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
        lblVacio = findViewById(R.id.lblVacioDepto)
        cola = Volley.newRequestQueue(this)

        adapter = DeptoAdapter(this, visibles)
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

    private fun cargarDeptosDesdeApi() {
        val url = "http://52.71.146.29/api_listar_deptos.php"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                try {
                    if (response.optString("estado") == "ok") {
                        val arreglo = response.getJSONArray("departamentos")
                        val listaRemota = ArrayList<DeptoItem>()
                        for (i in 0 until arreglo.length()) {
                            val o = arreglo.getJSONObject(i)
                            listaRemota.add(
                                DeptoItem(
                                    id = o.optInt("id", i),
                                    numero = o.optString("numero", ""),
                                    torre = o.optString("torre", ""),
                                    propietario = o.optString("propietario", ""),
                                    telefono = o.optString("telefono", "")
                                )
                            )
                        }
                        sincronizarCopiaLocal(listaRemota)
                        todos.clear()
                        todos.addAll(listaRemota)
                        filtrar(buscador.text.toString())
                    } else {
                        cargarDepartamentosLocales()
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    cargarDepartamentosLocales()
                }
            },
            { error ->
                error.printStackTrace()
                cargarDepartamentosLocales()
            }
        )
        cola.add(request)
    }

    private fun cargarDepartamentosLocales() {
        todos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, NUMERO, TORRE, PROPIETARIO, TELEFONO FROM DEPARTAMENTOS ORDER BY TORRE, NUMERO", null).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        DeptoItem(
                            c.getInt(0),
                            c.getString(1) ?: "",
                            c.getString(2) ?: "",
                            c.getString(3) ?: "",
                            c.getString(4) ?: ""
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

    private fun sincronizarCopiaLocal(lista: List<DeptoItem>) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.beginTransaction()
            try {
                for (item in lista) {
                    val exists = db.rawQuery("SELECT 1 FROM DEPARTAMENTOS WHERE NUMERO=?", arrayOf(item.numero)).use { it.count > 0 }
                    val values = ContentValues().apply {
                        put("NUMERO", item.numero)
                        put("TORRE", item.torre)
                        put("PROPIETARIO", item.propietario)
                        put("TELEFONO", item.telefono)
                    }
                    if (exists) {
                        db.update("DEPARTAMENTOS", values, "NUMERO=?", arrayOf(item.numero))
                    } else {
                        db.insert("DEPARTAMENTOS", null, values)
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

    private fun filtrar(texto: String) {
        val query = texto.lowercase().trim()
        val rol = SesionShark.getRol(this)
        val deptoUsuario = SesionShark.getDepartamento(this)
        val esAdminGlobal = rol.equals("SUPER_ADMIN", ignoreCase = true) || (rol.equals("ADMIN", ignoreCase = true) && (deptoUsuario.isBlank() || deptoUsuario.equals("TODOS", ignoreCase = true)))

        visibles.clear()
        val baseList = if (esAdminGlobal) {
            todos
        } else {
            todos.filter { it.numero.equals(deptoUsuario, ignoreCase = true) }
        }

        if (query.isEmpty()) {
            visibles.addAll(baseList)
        } else {
            visibles.addAll(baseList.filter {
                it.numero.lowercase().contains(query) ||
                        it.torre.lowercase().contains(query) ||
                        it.propietario.lowercase().contains(query) ||
                        it.telefono.lowercase().contains(query)
            })
        }
        adapter.notifyDataSetChanged()

        if (visibles.isEmpty()) {
            lblVacio.visibility = View.VISIBLE
            listado.visibility = View.GONE
        } else {
            lblVacio.visibility = View.GONE
            listado.visibility = View.VISIBLE
        }
    }
}

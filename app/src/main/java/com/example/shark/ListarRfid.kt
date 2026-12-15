package com.example.shark

import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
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

data class DispositivoRfid(
    val id: Int,
    val codigo: String,
    val depto: String,
    val usuario: String,
    val tipo: String,
    val estado: String
)

class RfidAdapter(
    context: android.content.Context,
    private val items: List<DispositivoRfid>
) : ArrayAdapter<DispositivoRfid>(context, R.layout.item_rfid, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: android.view.LayoutInflater.from(context)
            .inflate(R.layout.item_rfid, parent, false)
        val item = getItem(position) ?: return view

        val codigo = view.findViewById<TextView>(R.id.txtRfidCodigo)
        val estado = view.findViewById<TextView>(R.id.txtRfidEstado)
        val usuario = view.findViewById<TextView>(R.id.txtRfidUsuario)
        val tipo = view.findViewById<TextView>(R.id.txtRfidTipo)
        val depto = view.findViewById<TextView>(R.id.txtRfidDepto)

        codigo.text = "UID: ${item.codigo}"
        usuario.text = "Usuario: ${item.usuario}"
        tipo.text = "Tipo: ${item.tipo}"
        depto.text = "Depto: ${item.depto}"
        estado.text = item.estado

        when (item.estado.uppercase()) {
            "ACTIVO" -> {
                estado.setTextColor(Color.parseColor("#2E7D32"))
                estado.setBackgroundColor(Color.parseColor("#E8F5E9"))
            }
            "BLOQUEADO" -> {
                estado.setTextColor(Color.parseColor("#C62828"))
                estado.setBackgroundColor(Color.parseColor("#FFEBEE"))
            }
            "PERDIDO" -> {
                estado.setTextColor(Color.parseColor("#E65100"))
                estado.setBackgroundColor(Color.parseColor("#FFF3E0"))
            }
            else -> {
                estado.setTextColor(Color.parseColor("#757575"))
                estado.setBackgroundColor(Color.parseColor("#EEEEEE"))
            }
        }

        return view
    }
}

class ListarRfid : AppCompatActivity() {

    private lateinit var listado: ListView
    private lateinit var buscador: EditText
    private lateinit var lblVacio: TextView
    private lateinit var cola: RequestQueue

    private val todos = ArrayList<DispositivoRfid>()
    private val visibles = ArrayList<DispositivoRfid>()
    private lateinit var adapter: RfidAdapter

    override fun onResume() {
        super.onResume()
        cargarRfidDesdeApi()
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
        lblVacio = findViewById(R.id.lblVacioRfid)
        cola = Volley.newRequestQueue(this)

        adapter = RfidAdapter(this, visibles)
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

    private fun cargarRfidDesdeApi() {
        val url = "http://52.71.146.29/api_listar_tarjetas.php"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                try {
                    val arreglo = response.optJSONArray("tarjetas")
                    if (arreglo != null && arreglo.length() > 0) {
                        val listaRemota = ArrayList<DispositivoRfid>()
                        for (i in 0 until arreglo.length()) {
                            val o = arreglo.getJSONObject(i)
                            listaRemota.add(
                                DispositivoRfid(
                                    id = o.optInt("id", i + 1),
                                    codigo = o.optString("codigo", ""),
                                    depto = o.optString("depto", ""),
                                    usuario = o.optString("usuario", ""),
                                    tipo = o.optString("tipo", "Tarjeta"),
                                    estado = o.optString("estado", "ACTIVO")
                                )
                            )
                        }
                        sincronizarCopiaLocal(listaRemota)
                        todos.clear()
                        todos.addAll(listaRemota)
                        filtrar(buscador.text.toString())
                    } else {
                        cargarRfidDesdeLocal()
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    cargarRfidDesdeLocal()
                }
            },
            { error ->
                error.printStackTrace()
                cargarRfidDesdeLocal()
            }
        )
        cola.add(request)
    }

    private fun cargarRfidDesdeLocal() {
        todos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, CODIGO, DEPTO, USUARIO, TIPO, ESTADO FROM RFID_CARDS ORDER BY ID DESC", null).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        DispositivoRfid(
                            c.getInt(0),
                            c.getString(1) ?: "",
                            c.getString(2) ?: "",
                            c.getString(3) ?: "",
                            c.getString(4) ?: "Tarjeta",
                            c.getString(5) ?: "ACTIVO"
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

    private fun sincronizarCopiaLocal(lista: List<DispositivoRfid>) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.beginTransaction()
            try {
                for (item in lista) {
                    val exists = db.rawQuery("SELECT 1 FROM RFID_CARDS WHERE CODIGO=?", arrayOf(item.codigo)).use { it.count > 0 }
                    val values = ContentValues().apply {
                        put("CODIGO", item.codigo)
                        put("DEPTO", item.depto)
                        put("USUARIO", item.usuario)
                        put("TIPO", item.tipo)
                        put("ESTADO", item.estado)
                    }
                    if (exists) {
                        db.update("RFID_CARDS", values, "CODIGO=?", arrayOf(item.codigo))
                    } else {
                        db.insert("RFID_CARDS", null, values)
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
        val mostrarTodo = rol.equals("SUPER_ADMIN", ignoreCase = true) ||
                deptoUsuario.equals("TODOS", ignoreCase = true) ||
                deptoUsuario.equals("SIN_ASIGNAR", ignoreCase = true) ||
                deptoUsuario.isBlank()

        val baseList = if (mostrarTodo) {
            todos
        } else {
            todos.filter { it.depto.equals(deptoUsuario, ignoreCase = true) }
        }

        visibles.clear()
        if (query.isEmpty()) {
            visibles.addAll(baseList)
        } else {
            visibles.addAll(baseList.filter {
                it.codigo.lowercase().contains(query) ||
                        it.usuario.lowercase().contains(query) ||
                        it.depto.lowercase().contains(query) ||
                        it.tipo.lowercase().contains(query) ||
                        it.estado.lowercase().contains(query)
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

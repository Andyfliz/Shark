package com.example.shark

import android.content.ContentValues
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
import java.text.SimpleDateFormat
import java.util.*

data class Acceso(
    val id: Int,
    val fechaHora: String,
    val departamento: String,
    val rfidCodigo: String,
    val tipoAcceso: String,
    val estado: String
)

class AccesoAdapter(
    context: android.content.Context,
    private val items: List<Acceso>
) : ArrayAdapter<Acceso>(context, R.layout.item_acceso, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: android.view.LayoutInflater.from(context)
            .inflate(R.layout.item_acceso, parent, false)

        val acceso = getItem(position) ?: return view

        val txtRfid = view.findViewById<TextView>(R.id.txtItemRfid)
        val txtEstado = view.findViewById<TextView>(R.id.txtItemEstado)
        val txtDepto = view.findViewById<TextView>(R.id.txtItemDepto)
        val txtTipo = view.findViewById<TextView>(R.id.txtItemTipo)
        val txtFecha = view.findViewById<TextView>(R.id.txtItemFecha)

        txtRfid.text = "UID: ${acceso.rfidCodigo}"
        txtDepto.text = "Depto: ${acceso.departamento}"
        txtTipo.text = "Tipo: ${acceso.tipoAcceso}"
        txtFecha.text = acceso.fechaHora
        txtEstado.text = acceso.estado

        if (acceso.estado.uppercase().contains("PERMITIDO")) {
            txtEstado.setTextColor(Color.parseColor("#2E7D32"))
            txtEstado.setBackgroundColor(Color.parseColor("#E8F5E9"))
        } else {
            txtEstado.setTextColor(Color.parseColor("#C62828"))
            txtEstado.setBackgroundColor(Color.parseColor("#FFEBEE"))
        }

        return view
    }
}

class HistorialAccesos : AppCompatActivity() {

    private lateinit var listaAccesos: ListView
    private lateinit var buscador: EditText
    private lateinit var btnSimular: Button
    private lateinit var lblVacio: TextView
    private lateinit var cola: RequestQueue

    private val todos = ArrayList<Acceso>()
    private val visibles = ArrayList<Acceso>()
    private lateinit var adapter: AccesoAdapter

    override fun onResume() {
        super.onResume()
        cargarAccesosDesdeApi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_historial_accesos)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        listaAccesos = findViewById(R.id.listaAccesos)
        buscador = findViewById(R.id.buscadorHistorial)
        btnSimular = findViewById(R.id.btnSimularAcceso)
        lblVacio = findViewById(R.id.lblVacioHistorial)
        cola = Volley.newRequestQueue(this)

        adapter = AccesoAdapter(this, visibles)
        listaAccesos.adapter = adapter

        buscador.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filtrar(s?.toString() ?: "")
            }
        })

        btnSimular.setOnClickListener {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            val deptoUsuario = SesionShark.getDepartamento(this)
            val deptoAleatorio = if (deptoUsuario.isNotBlank() && deptoUsuario != "TODOS" && deptoUsuario != "ADMIN") {
                deptoUsuario
            } else {
                arrayOf("101", "204", "305", "512", "1001").random()
            }
            val rfidAleatorio = "RFID-" + (100000..999999).random()
            val tipos = arrayOf("RFID", "Tarjeta", "Llavero")
            val tipoAleatorio = tipos.random()
            val estados = arrayOf("PERMITIDO", "PERMITIDO", "DENEGADO")
            val estadoAleatorio = estados.random()

            guardarAccesoLocal(time, deptoAleatorio, rfidAleatorio, tipoAleatorio, estadoAleatorio)
            cargarAccesosDesdeApi()
            Toast.makeText(this, "Acceso registrado localmente", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cargarAccesosDesdeApi() {
        val url = "http://52.71.146.29/api_listar_accesos.php?limite=50"
        val request = JsonObjectRequest(Request.Method.GET, url, null,
            { response ->
                try {
                    if (response.optString("estado") == "ok") {
                        val arreglo = response.getJSONArray("accesos")
                        val listaRemota = ArrayList<Acceso>()
                        for (i in 0 until arreglo.length()) {
                            val o = arreglo.getJSONObject(i)
                            listaRemota.add(
                                Acceso(
                                    id = o.optInt("id", i),
                                    fechaHora = o.optString("fecha_hora", ""),
                                    departamento = o.optString("departamento", ""),
                                    rfidCodigo = o.optString("rfid_codigo", ""),
                                    tipoAcceso = o.optString("tipo_acceso", "RFID"),
                                    estado = o.optString("estado", "PERMITIDO")
                                )
                            )
                        }
                        sincronizarCopiaLocal(listaRemota)
                        todos.clear()
                        todos.addAll(listaRemota)
                        filtrar(buscador.text.toString())
                    } else {
                        cargarAccesosDesdeLocal()
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    cargarAccesosDesdeLocal()
                }
            },
            { error ->
                error.printStackTrace()
                cargarAccesosDesdeLocal()
            }
        )
        cola.add(request)
    }

    private fun cargarAccesosDesdeLocal() {
        todos.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, FECHA_HORA, DEPARTAMENTO, RFID_CODIGO, TIPO_ACCESO, ESTADO FROM ACCESOS ORDER BY ID DESC", null).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        Acceso(
                            id = c.getInt(0),
                            fechaHora = c.getString(1) ?: "",
                            departamento = c.getString(2) ?: "",
                            rfidCodigo = c.getString(3) ?: "",
                            tipoAcceso = c.getString(4) ?: "",
                            estado = c.getString(5) ?: ""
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

    private fun sincronizarCopiaLocal(lista: List<Acceso>) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.beginTransaction()
            try {
                for (a in lista) {
                    val exists = db.rawQuery("SELECT 1 FROM ACCESOS WHERE ID=?", arrayOf(a.id.toString())).use { it.count > 0 }
                    if (!exists) {
                        val values = ContentValues().apply {
                            put("ID", a.id)
                            put("FECHA_HORA", a.fechaHora)
                            put("DEPARTAMENTO", a.departamento)
                            put("RFID_CODIGO", a.rfidCodigo)
                            put("TIPO_ACCESO", a.tipoAcceso)
                            put("ESTADO", a.estado)
                        }
                        db.insert("ACCESOS", null, values)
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
            todos.filter { it.departamento.equals(deptoUsuario, ignoreCase = true) }
        }

        if (query.isEmpty()) {
            visibles.addAll(baseList)
        } else {
            visibles.addAll(baseList.filter {
                it.rfidCodigo.lowercase().contains(query) ||
                        it.departamento.lowercase().contains(query) ||
                        it.estado.lowercase().contains(query) ||
                        it.tipoAcceso.lowercase().contains(query) ||
                        it.fechaHora.lowercase().contains(query)
            })
        }
        adapter.notifyDataSetChanged()

        if (visibles.isEmpty()) {
            lblVacio.visibility = View.VISIBLE
            listaAccesos.visibility = View.GONE
        } else {
            lblVacio.visibility = View.GONE
            listaAccesos.visibility = View.VISIBLE
        }
    }

    private fun guardarAccesoLocal(fechaHora: String, depto: String, rfid: String, tipo: String, estado: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("FECHA_HORA", fechaHora)
                put("DEPARTAMENTO", depto)
                put("RFID_CODIGO", rfid)
                put("TIPO_ACCESO", tipo)
                put("ESTADO", estado)
            }
            db.insert("ACCESOS", null, values)
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

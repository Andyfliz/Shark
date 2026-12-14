package com.example.shark

import android.graphics.Color
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import org.json.JSONArray
import org.json.JSONObject

data class SensorRfid(
    val codigo: String,
    val depto: String,
    val usuario: String,
    val tipo: String,
    var estado: String
)

class Sensores : AppCompatActivity() {

    private val tipos = arrayOf("Tarjeta", "Llavero")
    private val estados = arrayOf("ACTIVO", "INACTIVO", "PERDIDO", "BLOQUEADO")
    private val sensores = ArrayList<SensorRfid>()
    private lateinit var lista: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_sensores)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val codigo = findViewById<EditText>(R.id.txt_codigo)
        val depto = findViewById<EditText>(R.id.txt_depto)
        val usuario = findViewById<EditText>(R.id.txt_usuario)
        val tipo = findViewById<Spinner>(R.id.sp_tipo)
        val estado = findViewById<Spinner>(R.id.sp_estado)
        lista = findViewById(R.id.lista_sensores)

        tipo.adapter = ArrayAdapter(tipo.context, android.R.layout.simple_spinner_dropdown_item, tipos)
        estado.adapter = ArrayAdapter(estado.context, android.R.layout.simple_spinner_dropdown_item, estados)

        cargar()
        dibujar()

        findViewById<Button>(R.id.boton_guardar).setOnClickListener {
            val uid = codigo.text.toString().replace(" ", "").replace(":", "").uppercase()
            val dep = depto.text.toString().trim()
            val usu = usuario.text.toString().trim()

            when {
                uid.isEmpty() || dep.isEmpty() || usu.isEmpty() ->
                    aviso("Faltan datos", "Completa todos los campos.")
                !uid.matches(Regex("[0-9A-F]{8}|[0-9A-F]{14}|[0-9A-F]{20}")) ->
                    aviso("Código inválido", "Usa 8, 14 o 20 caracteres (0-9 y A-F).")
                sensores.any { it.codigo == uid } ->
                    aviso("Sensor repetido", "Ese código ya está registrado.")
                else -> {
                    sensores.add(
                        SensorRfid(uid, dep, usu, tipo.selectedItem.toString(), estado.selectedItem.toString())
                    )
                    guardar()
                    dibujar()
                    codigo.text.clear()
                    depto.text.clear()
                    usuario.text.clear()
                    Toast.makeText(this, "Sensor registrado", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun dibujar() {
        lista.removeAllViews()
        sensores.forEach { sensor ->
            val item = layoutInflater.inflate(R.layout.item_sensor, lista, false)
            item.findViewById<TextView>(R.id.item_titulo).text = "${sensor.tipo} ${sensor.codigo}"
            item.findViewById<TextView>(R.id.item_detalle).text =
                "Depto ${sensor.depto}, ${sensor.usuario}"

            val txtEstado = item.findViewById<TextView>(R.id.item_estado)
            txtEstado.text = sensor.estado
            txtEstado.setTextColor(
                Color.parseColor(
                    when (sensor.estado) {
                        "ACTIVO" -> "#2E7D32"
                        "INACTIVO" -> "#757575"
                        "PERDIDO" -> "#E65100"
                        else -> "#C62828"
                    }
                )
            )

            item.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Estado de ${sensor.codigo}")
                    .setItems(estados) { _, i ->
                        sensor.estado = estados[i]
                        guardar()
                        dibujar()
                    }
                    .show()
            }
            lista.addView(item)
        }
    }

    private fun guardar() {
        val datos = JSONArray()
        sensores.forEach {
            datos.put(
                JSONObject()
                    .put("codigo", it.codigo)
                    .put("depto", it.depto)
                    .put("usuario", it.usuario)
                    .put("tipo", it.tipo)
                    .put("estado", it.estado)
            )
        }
        getSharedPreferences("shark", MODE_PRIVATE).edit()
            .putString("sensores", datos.toString()).apply()
    }

    private fun cargar() {
        val texto = getSharedPreferences("shark", MODE_PRIVATE).getString("sensores", "[]")
        val datos = JSONArray(texto)
        for (i in 0 until datos.length()) {
            val o = datos.getJSONObject(i)
            sensores.add(
                SensorRfid(
                    o.getString("codigo"), o.getString("depto"), o.getString("usuario"),
                    o.getString("tipo"), o.getString("estado")
                )
            )
        }
    }

    private fun aviso(titulo: String, mensaje: String) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText(titulo)
            .setContentText(mensaje)
            .setConfirmText("Entiendo")
            .show()
    }
}
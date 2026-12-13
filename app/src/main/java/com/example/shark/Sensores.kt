package com.example.shark

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException
import org.json.JSONObject

class Sensores : AppCompatActivity() {

    // Todo vive DENTRO de la Activity: al cerrarla, nada queda corriendo por su cuenta
    private lateinit var fecha: TextView
    private lateinit var temp: TextView
    private lateinit var hum: TextView
    private lateinit var imagenTemp: ImageView
    private lateinit var ampolleta_off: ImageView
    private lateinit var linterna_off: ImageView
    private lateinit var datos: RequestQueue

    private val mHandler = Handler(Looper.getMainLooper())

    // true mientras hay una petición en curso (evita acumular peticiones si el servidor tarda)
    private var pidiendo = false

    private var estadoAmpolleta = false
    private var estadoLinterna = false

    companion object {
        private const val INTERVALO_MS = 2000L   // cada cuánto se refrescan los datos
    }

    // Ciclo de refresco: se ejecuta, pide los datos y se vuelve a programar
    private val refrescar = object : Runnable {
        override fun run() {
            fecha.text = fechahora()
            obtenerDatos()
            mHandler.postDelayed(this, INTERVALO_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_sensores)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        fecha = findViewById(R.id.txt_fecha)
        temp = findViewById(R.id.txt_temp)
        hum = findViewById(R.id.txt_humedad)
        imagenTemp = findViewById(R.id.imagen_temp)
        ampolleta_off = findViewById(R.id.ampolleta_off)
        linterna_off = findViewById(R.id.linterna_off)

        datos = Volley.newRequestQueue(this)

        ampolleta_off.setOnClickListener {
            if (estadoAmpolleta) {
                ampolleta_off.setImageResource(R.drawable.bombilla_apagada)
                estadoAmpolleta = false
            } else {
                ampolleta_off.setImageResource(R.drawable.bombilla_encendida)
                estadoAmpolleta = true
            }
        }

        linterna_off.setOnClickListener {
            if (estadoLinterna) {
                linterna_off.setImageResource(R.drawable.linterna_apagada)
                apagarLinterna()
                estadoLinterna = false
            } else {
                linterna_off.setImageResource(R.drawable.linterna_encendida)
                encenderLinterna()
                estadoLinterna = true
            }
        }
    }

    // El refresco corre solo mientras la pantalla está visible
    override fun onResume() {
        super.onResume()
        // Quita cualquier ciclo pendiente antes de empezar, así nunca hay dos a la vez
        mHandler.removeCallbacks(refrescar)
        mHandler.post(refrescar)
    }

    override fun onPause() {
        super.onPause()
        mHandler.removeCallbacks(refrescar)
        datos.cancelAll(this)
        pidiendo = false
    }

    fun fechahora(): String {
        val c: Calendar = Calendar.getInstance()
        // yyyy = año normal (YYYY es el "año de la semana" y falla a fin de año)
        val sdf = SimpleDateFormat("dd MMMM yyyy, hh:mm:ss a")
        return sdf.format(c.time)
    }

    private fun obtenerDatos() {
        // Si la petición anterior aún no responde, no se lanza otra
        if (pidiendo) return
        pidiendo = true

        val url = "https://www.pnk.cl/muestra_datos.php"
        val request = JsonObjectRequest(
            Request.Method.GET, url, null,
            { response: JSONObject ->
                pidiendo = false
                try {
                    temp.text = "${response.getString("temperatura")} C"
                    hum.text = "${response.getString("humedad")} %"

                    val valor = response.getString("temperatura").toFloat()
                    cambiarImagen(valor)

                } catch (e: JSONException) {
                    e.printStackTrace()
                } catch (e: NumberFormatException) {
                    e.printStackTrace()
                }
            },
            { error: VolleyError ->
                pidiendo = false
                error.printStackTrace()
            }
        )

        // Sin reintentos: el siguiente ciclo ya vuelve a pedir los datos
        request.retryPolicy = DefaultRetryPolicy(3000, 0, 1f)
        request.tag = this
        datos.add(request)
    }

    private fun cambiarImagen(valor: Float) {
        if (valor >= 20) {
            imagenTemp.setImageResource(R.drawable.temperatura_alta)
        } else {
            imagenTemp.setImageResource(R.drawable.temperatura_baja)
        }
    }

    private fun encenderLinterna() {
        cambiarLinterna(true)
    }

    private fun apagarLinterna() {
        cambiarLinterna(false)
    }

    private fun cambiarLinterna(encendida: Boolean) {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager

            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (cameraId != null) {
                cameraManager.setTorchMode(cameraId, encendida)
            } else {
                Toast.makeText(this, "No hay flash disponible", Toast.LENGTH_SHORT).show()
            }

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "No se pudo cambiar la linterna", Toast.LENGTH_SHORT).show()
        }
    }
}
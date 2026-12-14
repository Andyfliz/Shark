package com.example.shark

import android.content.ContentValues
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog

data class Departamento(val id: Int, val numero: String, val torre: String, val propietario: String, val telefono: String) {
    override fun toString(): String = "Depto $numero ($torre)\nPropietario: $propietario - Tel: $telefono"
}

class Departamentos : AppCompatActivity() {

    private lateinit var txtNumero: EditText
    private lateinit var txtTorre: EditText
    private lateinit var txtPropietario: EditText
    private lateinit var txtTelefono: EditText
    private lateinit var btnGuardar: Button
    private lateinit var listaDeptos: ListView

    private val lista = ArrayList<Departamento>()
    private lateinit var adapter: ArrayAdapter<Departamento>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_departamentos)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        txtNumero = findViewById(R.id.txtDeptoNum)
        txtTorre = findViewById(R.id.txtTorre)
        txtPropietario = findViewById(R.id.txtPropietario)
        txtTelefono = findViewById(R.id.txtTelefono)
        btnGuardar = findViewById(R.id.btnGuardarDepto)
        listaDeptos = findViewById(R.id.listaDeptos)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, lista)
        listaDeptos.adapter = adapter

        cargarDepartamentos()

        btnGuardar.setOnClickListener {
            val num = txtNumero.text.toString().trim()
            val torre = txtTorre.text.toString().trim()
            val prop = txtPropietario.text.toString().trim()
            val tel = txtTelefono.text.toString().trim()

            if (num.isEmpty() || torre.isEmpty() || prop.isEmpty() || tel.isEmpty()) {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Campos incompletos")
                    .setContentText("Por favor completa todos los campos del departamento.")
                    .setConfirmText("Entiendo")
                    .show()
            } else {
                guardarDepartamento(num, torre, prop, tel)
            }
        }

        listaDeptos.setOnItemClickListener { _, _, position, _ ->
            val depto = lista[position]
            SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                .setTitleText("Eliminar Departamento")
                .setContentText("¿Deseas eliminar el departamento ${depto.numero} (${depto.torre})?")
                .setConfirmText("Sí, eliminar")
                .setCancelText("Cancelar")
                .setConfirmClickListener { dialog ->
                    dialog.dismissWithAnimation()
                    eliminarDepartamento(depto.id)
                }
                .show()
        }
    }

    private fun cargarDepartamentos() {
        lista.clear()
        try {
            val db = ConexionDbHelper(this).readableDatabase
            db.rawQuery("SELECT ID, NUMERO, TORRE, PROPIETARIO, TELEFONO FROM DEPARTAMENTOS ORDER BY TORRE, NUMERO", null).use { c ->
                while (c.moveToNext()) {
                    lista.add(Departamento(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)))
                }
            }
            db.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        adapter.notifyDataSetChanged()
    }

    private fun guardarDepartamento(num: String, torre: String, prop: String, tel: String) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            val values = ContentValues().apply {
                put("NUMERO", num)
                put("TORRE", torre)
                put("PROPIETARIO", prop)
                put("TELEFONO", tel)
            }
            val id = db.insert("DEPARTAMENTOS", null, values)
            db.close()
            if (id != -1L) {
                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                    .setTitleText("¡Éxito!")
                    .setContentText("Departamento registrado correctamente.")
                    .setConfirmText("Aceptar")
                    .setConfirmClickListener {
                        it.dismissWithAnimation()
                        txtNumero.text.clear()
                        txtTorre.text.clear()
                        txtPropietario.text.clear()
                        txtTelefono.text.clear()
                        cargarDepartamentos()
                    }
                    .show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun eliminarDepartamento(id: Int) {
        try {
            val db = ConexionDbHelper(this).writableDatabase
            db.delete("DEPARTAMENTOS", "ID=?", arrayOf(id.toString()))
            db.close()
            cargarDepartamentos()
            Toast.makeText(this, "Departamento eliminado", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

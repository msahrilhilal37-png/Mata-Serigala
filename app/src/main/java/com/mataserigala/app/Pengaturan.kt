package com.mataserigala.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.text.InputType
import android.widget.*

object Atur {
    private var p: SharedPreferences? = null
    private val saklar = listOf(
        Triple("ema", "Garis EMA (kuning & biru)", true),
        Triple("sma", "Garis SMA (putih)", false),
        Triple("bb", "Bollinger Bands (ungu)", true),
        Triple("rsi", "Panel RSI", true),
        Triple("macd", "Panel MACD", false),
        Triple("tren", "Sinyal: filter tren kuat", true),
        Triple("ketat", "Sinyal: konfirmasi ketat", true))
    private val nilai = listOf(
        Triple("ema1", "EMA cepat", 9f), Triple("ema2", "EMA lambat", 21f),
        Triple("smaP", "Periode SMA", 50f),
        Triple("bbP", "Periode Bollinger", 20f), Triple("bbD", "Deviasi Bollinger", 2f),
        Triple("rsiP", "Periode RSI", 14f),
        Triple("rsiB", "RSI batas BUY", 32f), Triple("rsiA", "RSI batas SELL", 68f),
        Triple("m1", "MACD cepat", 12f), Triple("m2", "MACD lambat", 26f),
        Triple("m3", "MACD sinyal", 9f))

    fun siap(c: Context) { p = c.getSharedPreferences("atur", 0) }
    fun on(k: String) = p?.getBoolean(k, saklar.first { it.first == k }.third) ?: false
    fun a(k: String) = p?.getFloat(k, nilai.first { it.first == k }.third) ?: 0f
    fun n(k: String) = a(k).toInt().coerceIn(2, 90)

    fun dialog(act: Activity, selesai: () -> Unit) {
        val isi = LinearLayout(act)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(48, 24, 48, 24)
        val cek = saklar.map { s ->
            CheckBox(act).also { it.text = s.second; it.isChecked = on(s.first); isi.addView(it) }
        }
        val kolom = nilai.map { v ->
            isi.addView(TextView(act).apply { text = v.second })
            EditText(act).also {
                it.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                it.setText(a(v.first).toString().removeSuffix(".0"))
                isi.addView(it)
            }
        }
        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Atur Indikator")
            .setView(ScrollView(act).apply { addView(isi) })
            .setPositiveButton("SIMPAN") { _, _ ->
                val e = p!!.edit()
                saklar.forEachIndexed { i, s -> e.putBoolean(s.first, cek[i].isChecked) }
                nilai.forEachIndexed { i, v ->
                    kolom[i].text.toString().toFloatOrNull()?.let { e.putFloat(v.first, it) }
                }
                e.apply()
                selesai()
            }
            .setNeutralButton("AWAL") { _, _ -> p!!.edit().clear().apply(); selesai() }
            .setNegativeButton("BATAL", null)
            .show()
    }
}

fun ema(x: List<Float>, n: Int): List<Float> {
    var e = x.first()
    return x.map { e += (it - e) * 2f / (n + 1); e }
}

fun sma(x: List<Float>, n: Int) = x.indices.map {
    if (it < n - 1) Float.NaN else x.subList(it - n + 1, it + 1).average().toFloat()
}

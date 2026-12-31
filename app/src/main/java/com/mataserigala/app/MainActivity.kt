package com.mataserigala.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val teks = TextView(this)
        teks.text = "🐺\nMATA SERIGALA\nVersi 0.1"
        teks.textSize = 28f
        teks.gravity = Gravity.CENTER
        teks.setTextColor(Color.rgb(212, 175, 55))
        teks.setBackgroundColor(Color.BLACK)

        setContentView(teks)
    }
}

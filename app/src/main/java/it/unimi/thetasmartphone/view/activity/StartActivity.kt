package it.unimi.thetasmartphone.view.activity

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences
import it.unimi.thetasmartphone.utils.Logger

class StartActivity : AppCompatActivity() {
    private val config by lazy { ConfigPreferences(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        Logger.init(this)
        super.onCreate(savedInstanceState)

        val nextActivity = if (config.room != null) {
            UsernameActivity::class.java
        } else {
            RoomCodeActivity::class.java
        }

        startActivity(Intent(this, nextActivity))
        finish()
    }
}
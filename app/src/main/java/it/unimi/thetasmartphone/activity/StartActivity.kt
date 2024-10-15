package it.unimi.thetasmartphone.activity

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle

class StartActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedPreferences = getSharedPreferences("Preferences", Context.MODE_PRIVATE)
        val sharedCameraCode = sharedPreferences.getString("room", null)
        //if sharedCameraCode is checked then we can go directly to UsernameActivity
        if (sharedCameraCode != null) {
            // User is logged in, navigate to the desired activity
            val intent = Intent(this, UsernameActivity::class.java)
            startActivity(intent)
            finish()
        }else {
            // User is not logged in, proceed with the setup flow
            val intent = Intent(this, SetupActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}
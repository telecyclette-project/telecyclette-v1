package it.unimi.thetasmartphone.activity

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.databinding.ActivitySetupBinding

class SetupActivity : AppCompatActivity() {

    private val tag = "it.unimi.thetasmartphone." + this::class.simpleName
    private lateinit var binding : ActivitySetupBinding
    private lateinit var btnLogin : Button
    private lateinit var etCameraCode : EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        binding = ActivitySetupBinding.inflate(layoutInflater)
        val view = binding.root
        setContentView(view)

        btnLogin = binding.btnSetup
        etCameraCode = binding.etCameraCode

        //disable and re-enable the button if code edit text is empty or not
        val textWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val cameraCode = etCameraCode.text.toString().trim()

                // Enable the button only if code is not empty
                btnLogin.isEnabled = cameraCode.isNotEmpty()
            }
        }
        etCameraCode.addTextChangedListener(textWatcher)

        btnLogin.setOnClickListener{
            if (btnLogin.isEnabled) {
                val cameraCode = etCameraCode.text.toString().trim()

                // Save the session token upon successful login
                val sharedPreferences = getSharedPreferences("Preferences", Context.MODE_PRIVATE)
                val editor = sharedPreferences.edit()
                editor.putString("room", cameraCode)
                editor.apply()

                //create the intent passing users list
                val intent = Intent(this@SetupActivity, UsernameActivity::class.java)
                startActivity(intent)
                finish()
            }
        }
    }
}
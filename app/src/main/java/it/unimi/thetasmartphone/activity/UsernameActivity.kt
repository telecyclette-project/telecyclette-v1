package it.unimi.thetasmartphone.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.databinding.ActivitySetupBinding
import it.unimi.thetasmartphone.databinding.ActivityUsernameBinding

class UsernameActivity : AppCompatActivity() {
    private val tag = "it.unimi.thetasmartphone." + this::class.simpleName
    private lateinit var binding : ActivityUsernameBinding
    private lateinit var btnLogin : Button
    private lateinit var etUsername : EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        binding = ActivityUsernameBinding.inflate(layoutInflater)
        val view = binding.root
        setContentView(view)

        btnLogin = binding.btnUsername
        etUsername = binding.etUsername

        //disable and re-enable the button if username and password edit texts are empty
        val textWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val username = etUsername.text.toString().trim()

                // Enable the button only if both username and password are not empty
                btnLogin.isEnabled = username.isNotEmpty()
            }
        }
        etUsername.addTextChangedListener(textWatcher)

        btnLogin.setOnClickListener{
            if (btnLogin.isEnabled) {
                val username = etUsername.text.toString().trim()

                //create the intent passing users list
                val intent = Intent(this@UsernameActivity, LiveActivity::class.java)
                intent.putExtra("username", username)
                startActivity(intent)
            }
        }
    }
}
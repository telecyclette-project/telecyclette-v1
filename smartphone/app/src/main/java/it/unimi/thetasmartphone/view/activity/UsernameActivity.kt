package it.unimi.thetasmartphone.view.activity

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import androidx.appcompat.app.AppCompatActivity
import it.unimi.thetasmartphone.databinding.ActivityUsernameBinding
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences
import it.unimi.thetasmartphone.utils.Logger

class UsernameActivity : AppCompatActivity() {
    companion object {
        private val TAG = UsernameActivity::class.simpleName
    }

    private val binding by lazy { ActivityUsernameBinding.inflate(layoutInflater) }
    private val config by lazy { ConfigPreferences(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        binding.usernameEditText.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.usernameConfirm.isEnabled = s?.trim()?.isNotEmpty() == true
            }
        })

        binding.usernameEditText.setText(config.username)

        binding.usernameConfirm.isEnabled =
            binding.usernameEditText.text.toString().trim().isNotEmpty()

        binding.usernameConfirm.setOnClickListener {
            val username = binding.usernameEditText.text.toString().trim()

            if (username != config.username) {
                Logger.log(CallActivity.TAG, "Username changed to $username")
                config.username = username
            }

            startActivity(Intent(this, CallActivity::class.java))
        }
    }
}
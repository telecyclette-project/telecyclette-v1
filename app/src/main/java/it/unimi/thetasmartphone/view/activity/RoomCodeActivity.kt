package it.unimi.thetasmartphone.view.activity

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import androidx.appcompat.app.AppCompatActivity
import it.unimi.thetasmartphone.databinding.ActivityRoomCodeBinding
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences

class RoomCodeActivity : AppCompatActivity() {
    companion object {
        private val TAG = RoomCodeActivity::class.simpleName
    }

    private val binding by lazy { ActivityRoomCodeBinding.inflate(layoutInflater) }
    private val config by lazy { ConfigPreferences(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        binding.roomCodeEditView.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                binding.roomCodeConfirm.isEnabled = s?.trim()?.isNotEmpty() == true
            }
        })

        binding.roomCodeEditView.setText(config.room ?: "")
        binding.roomCodeConfirm.isEnabled = binding.roomCodeEditView.text.trim().isNotEmpty()

        binding.roomCodeConfirm.setOnClickListener {
            val cameraCode = binding.roomCodeEditView.text.toString().trim()
            config.room = cameraCode
            startActivity(Intent(this, UsernameActivity::class.java))
            finish()
        }
    }
}
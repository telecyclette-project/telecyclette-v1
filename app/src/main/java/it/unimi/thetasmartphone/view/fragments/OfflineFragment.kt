package it.unimi.thetasmartphone.view.fragments

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat.getSystemService
import androidx.fragment.app.Fragment
import it.unimi.thetasmartphone.CallService
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.databinding.FragmentOfflineBinding
import java.util.Timer
import kotlin.concurrent.timer

class OfflineFragment : Fragment() {
    companion object {
        private val TAG = OfflineFragment::class.simpleName
        private const val FEEDBACK_INTERVAL = 2500L
        private const val VIBRATION_DURATION = 1000L
    }

    private val binding by lazy { FragmentOfflineBinding.inflate(layoutInflater) }

    private lateinit var mediaPlayer: MediaPlayer
    private lateinit var vibrator: Vibrator

    private val vibrationEffect = VibrationEffect.createOneShot(
        VIBRATION_DURATION,
        VibrationEffect.DEFAULT_AMPLITUDE
    )

    private var feedbackTimer: Timer? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val audioAttributes = AudioAttributes.Builder().run {
            setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            build()
        }

        mediaPlayer = MediaPlayer.create(requireContext(), R.raw.reconnecting).apply {
            setAudioAttributes(audioAttributes)
        }

        vibrator = getSystemService(requireContext(), Vibrator::class.java)!!

        binding.reconnectButton.setOnClickListener {
            reconnect()
        }
    }

    /**
     * Send a request to the service to reconnect
     */
    private fun reconnect() {
        CallService.Action.INIT_SERVICES.launch(requireContext())
    }

    override fun onResume() {
        super.onResume()

        feedbackTimer = timer(period = FEEDBACK_INTERVAL) {
            if (!mediaPlayer.isPlaying)
                mediaPlayer.start()
            vibrator.vibrate(vibrationEffect)
        }
    }

    override fun onPause() {
        super.onPause()

        feedbackTimer?.cancel()
    }
}
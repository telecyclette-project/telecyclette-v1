package it.unimi.thetasmartphone.view.fragments

import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat.getSystemService
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import it.unimi.thetasmartphone.BuildConfig
import it.unimi.thetasmartphone.CallService
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.databinding.FragmentOnlineBinding
import it.unimi.thetasmartphone.model.preferences.CallPreferences
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences
import it.unimi.thetasmartphone.utils.Logger
import it.unimi.thetasmartphone.view.AudioFeedbackController
import it.unimi.thetasmartphone.view.activity.RoomCodeActivity
import it.unimi.thetasmartphone.view_model.CallEventListener.CallStatus
import it.unimi.thetasmartphone.view_model.CallViewModel
import it.unimi.thetasmartphone.view_model.CallViewModel.PeerStatus
import it.unimi.thetasmartphone.view_model.CallViewModel.SensorDataStatus

class OnlineFragment : Fragment() {
    companion object {
        private val TAG = OnlineFragment::class.simpleName
        private const val DEFAULT_VOLUME = 80
    }

    private val binding by lazy { FragmentOnlineBinding.inflate(layoutInflater) }

    private val config: ConfigPreferences by lazy { ConfigPreferences(requireActivity().applicationContext) }
    private val callData: CallPreferences by lazy { CallPreferences(requireActivity().applicationContext) }

    private val callViewModel: CallViewModel by activityViewModels()

    private val audioManager: AudioManager by lazy {
        getSystemService(requireContext(), AudioManager::class.java)!!
    }
    private var isMuted
        get() = audioManager.isMicrophoneMute
        set(value) { audioManager.isMicrophoneMute = value }

    private var volumeEnabled : Boolean = true

    private lateinit var audioFeedbackManager: AudioFeedbackController

    private lateinit var loadingDialog : AlertDialog

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.loading_dialog, null)

        loadingDialog = AlertDialog.Builder(requireContext()).run {
            setView(dialogView)
            setCancelable(false)
            create()
        }.apply { window?.setBackgroundDrawableResource(android.R.color.transparent) }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        audioFeedbackManager = AudioFeedbackController(requireContext())

        setupCallEventListeners()
        setupButtonListeners()
    }

    override fun onResume() {
        super.onResume()
        Logger.log(TAG, "onResume")

        onCallStatusUpdate(callViewModel.callStatus.value ?: CallStatus.ConnectingToServer)
        onCameraStatusUpdate(callViewModel.cameraStatus.value ?: PeerStatus.Disconnected)
        onHeadsetStatusUpdate(callViewModel.headsetStatus.value ?: PeerStatus.Disconnected)

        audioManager.requestAudioFocus(AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).build())
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, DEFAULT_VOLUME, AudioManager.FLAG_SHOW_UI)

        setMicrophoneMuted(false)

        ensureServiceStarted()
    }

    /**
     * Ensure the call service is started
     * If it is already started, this method will do nothing
     * Otherwise, it will start the service
     */
    private fun ensureServiceStarted() {
        // This will do nothing if the service is already started
        CallService.Action.INIT_SERVICES.launch(requireContext())
    }

    private fun setupCallEventListeners() {
        callViewModel.callStatus.observe(viewLifecycleOwner) {
            onCallStatusUpdate(it)
        }

        callViewModel.cameraStatus.observe(viewLifecycleOwner) {
            onCameraStatusUpdate(it)
        }

        callViewModel.headsetStatus.observe(viewLifecycleOwner) {
            onHeadsetStatusUpdate(it)
        }

        callViewModel.sensorDataStatus.observe(viewLifecycleOwner) {
            onSensorDataStatusUpdate(it)
        }
    }

    private fun setupButtonListeners() {
        val alertDialog = AlertDialog.Builder(requireContext()).apply {
            setCancelable(true)
            setTitle(R.string.info_alert_title)
            setMessage(resources.getString(R.string.info_alert_message, config.room, BuildConfig.VERSION_NAME))
            setPositiveButton(android.R.string.ok) { dialog, _ -> dialog.dismiss() }
            setNegativeButton(R.string.change_room_code) { dialog, _ ->
                dialog.dismiss()
                startActivity(Intent(requireContext(), RoomCodeActivity::class.java))
                activity?.finish()
            }
            create()
        }
        binding.info.setOnClickListener { alertDialog.show() }

        val confirmStopDialog = AlertDialog.Builder(requireContext()).run {
            setCancelable(true)
            setTitle(R.string.stop_call_dialog_title)
            setMessage(R.string.stop_call_dialog_message)
            setPositiveButton(android.R.string.ok) { dialog, _ ->
                dialog.dismiss()
                CallService.Action.STOP_CALL.launch(requireContext())
            }
            setNegativeButton(android.R.string.cancel) { dialog, _ ->
                dialog.dismiss()
            }
            create()
        }

        binding.startStopButton.setOnClickListener {
            if (callData.isCallStarted)
                confirmStopDialog.show()
            else
                CallService.Action.START_CALL.launch(requireContext())
        }

        binding.mic.setOnClickListener {
            setMicrophoneMuted(!isMuted)
        }

        binding.volume.setOnClickListener {
            Logger.log(TAG, volumeEnabled.toString())
            toggleVolume()
        }

        val headsetInfoDialog = AlertDialog.Builder(requireContext()).run {
            setCancelable(true)
            setTitle(R.string.connection_info_dialog)
            setMessage(R.string.headset_reconnection_info)
            setPositiveButton(android.R.string.ok) { dialog, _ -> dialog.dismiss() }
            create()
        }
        binding.headsetDisconnectedInfo.setOnClickListener { headsetInfoDialog.show() }

        val cameraInfoDialog = AlertDialog.Builder(requireContext()).run {
            setCancelable(true)
            setTitle(R.string.connection_info_dialog)
            setMessage(R.string.camera_reconnection_info)
            setPositiveButton(android.R.string.ok) { dialog, _ -> dialog.dismiss() }
            create()
        }
        binding.cameraDisconnectedInfo.setOnClickListener { cameraInfoDialog.show() }
    }

    /**
     * Set the volume to the previous value after muting it
     */
    private fun toggleVolume() {
        volumeEnabled = !volumeEnabled
        val drawable = if (volumeEnabled) R.drawable.volume_up else R.drawable.volume_off
        binding.volume.setImageResource(drawable)

        val action = if (volumeEnabled) CallService.Action.ENABLE_VOLUME else CallService.Action.DISABLE_VOLUME
        action.launch(requireContext())
    }

    private fun setMicrophoneMuted(muted : Boolean) {
        isMuted = muted
        val drawable = if (muted) R.drawable.mic_off else R.drawable.mic_on
        binding.mic.setImageResource(drawable)
    }

    private fun onCameraStatusUpdate(status: PeerStatus) {
        binding.cameraConnectionStatus.text = status.text
        binding.cameraConnectionStatus.setTextColor(status.textColor)

        if (status == PeerStatus.Connected) {
            binding.cameraImg.setImageResource(R.drawable.camera_on)
            binding.cameraDisconnectedInfo.visibility = View.GONE
        } else {
            binding.cameraImg.setImageResource(R.drawable.camera_off)
            binding.cameraDisconnectedInfo.visibility = View.VISIBLE
        }
    }

    private fun onHeadsetStatusUpdate(status: PeerStatus) {
        binding.headsetConnectionStatus.text = status.text
        binding.headsetConnectionStatus.setTextColor(status.textColor)

        if (status == PeerStatus.Connected) {
            binding.headsetImg.setImageResource(R.drawable.headset_on)
            binding.headsetDisconnectedInfo.visibility = View.GONE
        } else {
            binding.headsetImg.setImageResource(R.drawable.headset_off)
            binding.headsetDisconnectedInfo.visibility = View.VISIBLE
        }

    }

    /**
     * Update the UI based on the call status
     */
    private fun onCallStatusUpdate(callStatus: CallStatus) {
        Logger.log(TAG, "Call status: $callStatus")

        if (callStatus == CallStatus.Started)
        {
            val action = if (volumeEnabled) CallService.Action.ENABLE_VOLUME else CallService.Action.DISABLE_VOLUME
            action.launch(requireContext())
        }

        binding.statusLabel.text = callStatus.statusText

        var buttonTextResource = R.string.start_call
        if (callData.isCallStarted)
            buttonTextResource = R.string.stop_call

        // In the WaitingPeers state the button is enabled only during the call (to stop it)
        // In the ConnectingToServer state the button is disabled
        binding.startStopButton.isEnabled = callStatus != CallStatus.ConnectingToServer && (callStatus != CallStatus.WaitingPeers || callData.isCallStarted)
        binding.startStopButton.text = resources.getString(buttonTextResource)
    }


    private fun onSensorDataStatusUpdate(status: SensorDataStatus) {
        if (status == SensorDataStatus.Acquiring)
            return

        if (status == SensorDataStatus.Sending)
            return loadingDialog.show()

        loadingDialog.dismiss()

        val toastText = if (status == SensorDataStatus.Failed)
            R.string.stats_data_failed
        else
            R.string.stats_data_saved

        Toast.makeText(requireContext(), toastText, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()

        audioFeedbackManager.unload()
    }


    /**
     * Extension function to get the text to show on the camera display based on the call status
     */
    private val CallStatus.statusText: String
        get() = when (this) {
            CallStatus.ConnectingToServer -> resources.getString(R.string.connecting_to_server)
            CallStatus.CanStart -> resources.getString(R.string.connected)
            CallStatus.WaitingPeers -> resources.getString(R.string.waiting_peers)
            CallStatus.Started -> resources.getString(R.string.call_started)
            CallStatus.ConnectionFailed -> resources.getString(R.string.connection_lost)
            CallStatus.Disconnected -> resources.getString(R.string.not_connected)
        }

    private val PeerStatus.textColor: Int
        get() = when (this) {
            PeerStatus.Connected -> resources.getColor(R.color.green, requireContext().theme)
            PeerStatus.Disconnected -> resources.getColor(R.color.red, requireContext().theme)
        }

    private val PeerStatus.text: String
        get() = when (this) {
            PeerStatus.Connected -> resources.getString(R.string.connected)
            PeerStatus.Disconnected -> resources.getString(R.string.not_connected)
        }
}
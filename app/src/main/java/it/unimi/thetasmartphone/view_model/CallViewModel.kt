package it.unimi.thetasmartphone.view_model

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import it.unimi.thetasmartphone.CallService
import it.unimi.thetasmartphone.view_model.CallEventListener.CallStatus
import it.unimi.thetasmartphone.view_model.CallEventListener.Peer

class CallViewModel : ViewModel(), CallEventListener {

    enum class PeerStatus {
        Connected,
        Disconnected
    }

    enum class SensorDataStatus {
        Acquiring,
        Sending,
        Sent,
        Failed
    }

    private val _cameraStatus = MutableLiveData(PeerStatus.Disconnected)
    val cameraStatus: LiveData<PeerStatus> get() = _cameraStatus

    private val _headsetStatus = MutableLiveData(PeerStatus.Disconnected)
    val headsetStatus: LiveData<PeerStatus> get() = _headsetStatus

    private val _callStatus = MutableLiveData(CallStatus.ConnectingToServer)
    val callStatus: LiveData<CallStatus> get() = _callStatus
    fun isConnected() = callStatus.value?.isConnected == true

    private val _sensorDataStatus = MutableLiveData(SensorDataStatus.Acquiring)
    val sensorDataStatus: LiveData<SensorDataStatus> get() = _sensorDataStatus

    init {
        CallService.CallbackHandler.callback = this
    }

    override fun onCleared() {
        super.onCleared()
        CallService.CallbackHandler.callback = null
    }

    override fun onPeerConnected(peer: Peer) {
        if (peer == Peer.Camera)
            _cameraStatus.postValue(PeerStatus.Connected)
        else if (peer == Peer.Headset)
            _headsetStatus.postValue(PeerStatus.Connected)
    }

    override fun onPeerDisconnected(peer: Peer) {
        if (peer == Peer.Camera)
            _cameraStatus.postValue(PeerStatus.Disconnected)
        else if (peer == Peer.Headset)
            _headsetStatus.postValue(PeerStatus.Disconnected)
    }

    override fun onCallStatusUpdate(callStatus: CallStatus) {
        _callStatus.postValue(callStatus)
    }

    override fun onStatsUploadedToServer() {
        _sensorDataStatus.postValue(SensorDataStatus.Sent)
    }

    override fun onUploadingStatsToServer() {
        _sensorDataStatus.postValue(SensorDataStatus.Sending)
    }

    override fun onFailedToUploadStatsToServer() {
        _sensorDataStatus.postValue(SensorDataStatus.Failed)
    }
}
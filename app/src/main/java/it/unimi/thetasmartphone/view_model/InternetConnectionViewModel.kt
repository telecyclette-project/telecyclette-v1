package it.unimi.thetasmartphone.view_model

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.Timer
import kotlin.concurrent.timer

class InternetConnectionViewModel : ViewModel() {
    companion object {
        private const val CONNECTION_CHECK_INTERVAL = 5000L
    }

    private var timerReconnection: Timer? = null

    private val _connection = MutableLiveData(true)
    val connection: LiveData<Boolean> get() = _connection

    fun hasConnection(): Boolean = _connection.value ?: false

    /**
     * Setup a timer to check the connection every 10 seconds
     */
    fun startInternetConnectionChecks(connectivityManager: ConnectivityManager) {
        // Initialize the timer for controlling the connection every 10 seconds
        timerReconnection = timer(period = CONNECTION_CHECK_INTERVAL) {
            checkConnection(connectivityManager)
        }
    }

    /**
     * Check if the connection is still available
     */
    private fun checkConnection(connectivityManager: ConnectivityManager) {
        CoroutineScope(Dispatchers.IO).launch {
            val isConnected = hasInternetConnection(connectivityManager)
            if (_connection.value != isConnected)
                _connection.postValue(isConnected)
        }
    }

    /**
     * Checks if the phone is connected to the internet
     */
    private fun hasInternetConnection(connectivityManager: ConnectivityManager): Boolean {
        if (!isConnectedToNetwork(connectivityManager))
            return false

        return try {
            val url = URL("https://www.google.com").openConnection() as HttpURLConnection
            url.connectTimeout = 5000
            url.connect()
            url.responseCode == 200
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks if the phone is connected to a network
     */
    private fun isConnectedToNetwork(connectivityManager: ConnectivityManager): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val activeNetwork = connectivityManager.getNetworkCapabilities(network) ?: return false

        return when {
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
            else -> false
        }
    }

    fun stopInternetConnectionChecks() {
        timerReconnection?.cancel()
    }
}
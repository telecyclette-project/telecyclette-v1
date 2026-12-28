package it.unimi.thetasmartphone.view.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Build.VERSION.SDK_INT
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import it.unimi.thetasmartphone.CallService
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.view_model.CallViewModel
import it.unimi.thetasmartphone.view_model.InternetConnectionViewModel
import it.unimi.thetasmartphone.databinding.ActivityCallBinding
import it.unimi.thetasmartphone.utils.Logger


class CallActivity : AppCompatActivity() {

    companion object {
        const val PERMISSIONS_REQUEST_CODE = 111
        val TAG = CallActivity::class.simpleName

        val requiredPermissions = mutableListOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.VIBRATE,
            ).run {
                if (SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    add(Manifest.permission.POST_NOTIFICATIONS)
                toTypedArray()
            }
    }

    private val binding by lazy { ActivityCallBinding.inflate(layoutInflater) }
    private lateinit var navController: NavController

    private val internetConnectionViewModel: InternetConnectionViewModel by viewModels()
    private val callViewModel: CallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        val navHostFragment = binding.navHostFragment.getFragment() as NavHostFragment
        navController = navHostFragment.navController

        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        internetConnectionViewModel.startInternetConnectionChecks(connectivityManager)

        internetConnectionViewModel.connection.observe(this) {
            onConnectionStatusChanged()
        }

        callViewModel.callStatus.observe(this) {
            updateFragment()
        }
    }

    override fun onResume() {
        super.onResume()
        Logger.log(TAG, "onResume")

        if (hasPermissions())
            onPermissionsGranted()
        else if (canAskPermissions())
            requestPermissions()
        else
            onPermissionsNotGranted()
    }

    /**
     * Connect to the signaling server and starts the WebRTC process
     * If the service is already running, it will do nothing
     * This method requires the permissions to be granted
     */
    private fun startCallService() {
        // Start the call service in the background
        CallService.Action.INIT_SERVICES.launch(this)
    }

    /**
     * Stop the call and disconnects from the signaling server
     */
    private fun stopCallService() {
        Logger.log(TAG, "Stopping call service")
        // Stop the call service and release the callback when the Activity is destroyed
        stopService(Intent(this, CallService::class.java))
    }

    /**
     * Check if required permissions have already been granted
     */
    private fun hasPermissions(): Boolean {
        return requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Check if the app can ask for permissions
     */
    private fun canAskPermissions(): Boolean {
        return requiredPermissions.none {
            // This is true when the user has denied the permission
            // In this case, we cannot ask for the permission again but we should show the permission fragment
            ActivityCompat.shouldShowRequestPermissionRationale(this, it)
        }
    }

    /**
     * Ask the user to grant the permissions required by the app
     */
    private fun requestPermissions() {
        Logger.log(TAG, "Requesting permissions")

        ActivityCompat.requestPermissions(
            this,
            requiredPermissions,
            PERMISSIONS_REQUEST_CODE
        )
    }

    /**
     * Handles request permissions responses
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != PERMISSIONS_REQUEST_CODE) return

        val denied = grantResults.withIndex().filter { it.value == PackageManager.PERMISSION_DENIED }

        if (denied.isEmpty())
            onPermissionsGranted()
        else
            onPermissionsNotGranted()
    }

    private fun onPermissionsGranted() {
        // startCallService()
        updateFragment()
    }

    private fun onPermissionsNotGranted() {
        Logger.log(TAG, "Permissions not granted")
        stopCallService()    // The call service cannot function without permissions
        showPermissionFragment()
    }

    private fun showPermissionFragment() {
        if (navController.currentDestination?.id != R.id.permissionsFragment) {
            Logger.log(TAG, "Showing permissions fragment")
            navController.navigate(R.id.permissionsFragment)
        }
    }

    private fun showOnlineFragment() {
        if (navController.currentDestination?.id != R.id.onlineFragment) {
            Logger.log(TAG, "Showing online fragment")
            navController.navigate(R.id.onlineFragment)
        }
    }

    private fun showOfflineFragment() {
        if (navController.currentDestination?.id != R.id.offlineFragment) {
            Logger.log(TAG, "Showing offline fragment")
            navController.navigate(R.id.offlineFragment)
        }
    }

    private fun onConnectionStatusChanged() {
        updateFragment()
    }

    /**
     * Update the fragment based on the current status of the call and the internet connection
     */
    private fun updateFragment() {
        if (!hasPermissions())
            showPermissionFragment()
        else if (callViewModel.isConnected() && internetConnectionViewModel.hasConnection())
            showOnlineFragment()
        else
            showOfflineFragment()
    }

    override fun onDestroy() {
        Logger.log(TAG, "onDestroy")
        super.onDestroy()

        stopCallService()
        internetConnectionViewModel.stopInternetConnectionChecks()
    }
}
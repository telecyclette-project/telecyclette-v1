package it.unimi.thetacamera.network.bitrate_policy

import it.unimi.thetacamera.utils.Logger
import it.unimi.thetacamera.utils.TimestampQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Timer
import kotlin.concurrent.timer
import kotlin.math.sqrt

class BitratePolicyManager(
    private val policy: BitratePolicy,
    private val listener: PolicyListener
) {
    companion object {
        private val TAG = BitratePolicyManager::class.simpleName
    }

    private var currentBitrate: Double = policy.defaultTargetBirate
    private val fpsQueue = TimestampQueue<Double>(policy.fpsQueueMaxLife)
    private var adjustmentsTimer: Timer? = null
    private var coroutine: Job? = null
    val isRunning: Boolean
        @Synchronized get() = (coroutine != null && coroutine?.isActive == true) || adjustmentsTimer != null

    fun onFpsUpdate(fps: Double) {
        fpsQueue.push(fps)
    }

    fun interface PolicyListener {
        fun onBitrateUpdate(bitrate: Double)
    }

    @Synchronized
    fun startAdjustments() {
        if (isRunning) return

        currentBitrate = policy.defaultTargetBirate

        Logger.log(TAG, "Starting bitrate adjustments with initial bitrate: $currentBitrate")

        coroutine = CoroutineScope(Dispatchers.Main).launch {
            // Wait for the first FPS to be received
            delay((policy.startDelay  * 1000L).toLong())

            adjustmentsTimer = timer(period = (policy.adjustInterval * 1000).toLong()) { adjustBitrate() }
        }
    }

    @Synchronized
    private fun adjustBitrate() {
        val averageFps = getAverageFps()

        val bitrate = policy.adjustBitrate(currentBitrate, averageFps)

        currentBitrate = bitrate.coerceIn(policy.targetBitrateMin, policy.targetBitrateMax)

        Logger.log(TAG, "Average FPS: $averageFps, Adjusting bitrate to: $currentBitrate")

        listener.onBitrateUpdate(currentBitrate)
    }

    @Synchronized
    fun stopAdjustments() {
        if (!isRunning) return

        Logger.log(TAG, "Stopping bitrate adjustments")

        adjustmentsTimer?.cancel()
        adjustmentsTimer = null

        coroutine?.cancel()
        coroutine = null
    }

    private fun getAverageFps(): Double {
        var fpsList = fpsQueue.toList()

        if (policy.excludeFpsOutliers)
            fpsList = removeOutliers(fpsList)

        return fpsList.average()
    }
}

fun removeOutliers(data: List<Double>, threshold: Double = 2.0): List<Double> {
    if (data.size < 2) return data

    val mean = data.average()
    val stdDev = sqrt(data.sumOf { (it - mean) * (it - mean) } / data.size)

    val lowerBound = mean - threshold * stdDev
    val upperBound = mean + threshold * stdDev

    return data.filter { it in lowerBound..upperBound }
}
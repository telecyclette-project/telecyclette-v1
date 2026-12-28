package it.unimi.thetasmartphone.model.cycling_speed

import it.unimi.thetasmartphone.utils.Logger
import it.unimi.thetasmartphone.utils.TimestampQueue
import it.unimi.thetasmartphone.utils.removeOutliers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Timer
import kotlin.concurrent.timer

class CyclingSpeedFeedbackManager(
    private val policy: FeedbackPolicy,
    private val provider: FeedbackProvider
) {
    companion object {
        private val TAG = CyclingSpeedFeedbackManager::class.simpleName
    }

    private var currentSpeed: Double = 0.0
    private var isMoving: Boolean = false
    private val speedQueue = TimestampQueue<Double>(policy.speedQueueMaxLife)

    private var feedbackTimer: Timer? = null
    private var coroutine: Job? = null
    val isRunning: Boolean
        @Synchronized get() = (coroutine != null && coroutine?.isActive == true) || feedbackTimer != null

    fun interface FeedbackProvider {
        enum class FeedbackType {
            None,
            Stop,
            Start,
            SpeedUp,
            SpeedDown
        }

        fun provideFeedback(feedback: FeedbackType)
    }

    @Synchronized
    fun onCyclingSpeedUpdate(speed: Double) {
        speedQueue.push(currentSpeed)
        currentSpeed = speed
    }

    @Synchronized
    fun startFeedback() {
        if (isRunning) return

        currentSpeed = 0.0
        speedQueue.clear()

        Logger.log(TAG, "Starting cycling speed feedback")

        coroutine = CoroutineScope(Dispatchers.Main).launch {
            delay((policy.startDelay * 1000L).toLong())

            feedbackTimer = timer(period = (policy.feedbackInterval * 1000).toLong()) { updateFeedback() }
        }
    }

    @Synchronized
    private fun updateFeedback() {
        val averageSpeed = getAverageSpeed()

        val feedback = policy.provideFeedback(currentSpeed, averageSpeed, isMoving)

        if (feedback != FeedbackProvider.FeedbackType.None)
            isMoving = feedback != FeedbackProvider.FeedbackType.Stop

        Logger.log(TAG, "Cycling speed feedback: $feedback")

        provider.provideFeedback(feedback)
    }

    @Synchronized
    fun stopFeedback() {
        if (!isRunning) return

        Logger.log(TAG, "Stopping cycling speed feedback")

        feedbackTimer?.cancel()
        feedbackTimer = null

        coroutine?.cancel()
        coroutine = null
    }

    private fun getAverageSpeed(): Double {
        var speedList = speedQueue.toList()

        if (policy.excludeSpeedOutliers)
            speedList = removeOutliers(speedList)

        return speedList.average()
    }
}
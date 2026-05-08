package it.unimi.thetasmartphone.model.cycling_speed

import it.unimi.thetasmartphone.model.cycling_speed.CyclingSpeedFeedbackManager.FeedbackProvider
import it.unimi.thetasmartphone.utils.Logger

abstract class FeedbackPolicy (builder: Builder) {

    val speedQueueMaxLife: Double = builder.speedQueueMaxLife
    val excludeSpeedOutliers: Boolean = builder.excludeSpeedOutliers

    val startDelay: Double = builder.startDelay
    val feedbackInterval: Double = builder.feedbackInterval // in seconds

    abstract fun provideFeedback(currentSpeed: Double, targetSpeed: Double, isMoving: Boolean): FeedbackProvider.FeedbackType

    abstract class Builder {
        internal var speedQueueMaxLife: Double = DEFAULT_SPEED_QUEUE_LENGTH
        internal var excludeSpeedOutliers: Boolean = DEFAULT_EXCLUDE_SPEED_OUTLIERS

        internal var startDelay: Double = DEFAULT_START_DELAY
        internal var feedbackInterval: Double = DEFAULT_FEEDBACK_INTERVAL

        companion object {
            internal val TAG = FeedbackPolicy::class.simpleName

            private const val DEFAULT_SPEED_QUEUE_LENGTH: Double = 20.0
            private const val DEFAULT_START_DELAY: Double = 30.0
            private const val DEFAULT_FEEDBACK_INTERVAL: Double = 10.0
            private const val DEFAULT_EXCLUDE_SPEED_OUTLIERS: Boolean = false
        }

        fun setSpeedQueueLength(value: Double) = apply {
            if (value > 0)
                speedQueueMaxLife = value
            else Logger.logError(TAG, "Speed queue length max life must be greater than 0")
        }

        fun setExcludeSpeedOutliers(value: Boolean) = apply {
            excludeSpeedOutliers = value
        }

        fun setStartDelay(value: Double) = apply {
            if (value > 0)
                startDelay = value
            else Logger.logError(TAG, "Start delay must be greater than 0")
        }

        fun setFeedbackInterval(value: Double) = apply {
            if (value > 0)
                feedbackInterval = value
            else Logger.logError(TAG, "Feedback interval must be greater than 0")
        }

        abstract fun build(): FeedbackPolicy
    }
}
package it.unimi.thetasmartphone.model.cycling_speed

import it.unimi.thetasmartphone.model.cycling_speed.CyclingSpeedFeedbackManager.FeedbackProvider
import it.unimi.thetasmartphone.utils.Logger

class DiscreteFeedbackPolicy(builder : Builder) : FeedbackPolicy(builder) {

    val stopBelow: Double = builder.stopBelow
    val changeFactor: Double = builder.changeFactor

    override fun provideFeedback(
        currentSpeed: Double,
        averageSpeed: Double,
        isMoving: Boolean
    ): FeedbackProvider.FeedbackType {
        if (currentSpeed.isNaN() || averageSpeed.isNaN()) return FeedbackProvider.FeedbackType.None

        return when {
            !isMoving && currentSpeed >= stopBelow -> FeedbackProvider.FeedbackType.Start
            isMoving && currentSpeed < stopBelow -> FeedbackProvider.FeedbackType.Stop
            isMoving && currentSpeed > averageSpeed * (1 + changeFactor) -> FeedbackProvider.FeedbackType.SpeedUp
            isMoving && currentSpeed < averageSpeed * (1 - changeFactor) -> FeedbackProvider.FeedbackType.SpeedDown
            else -> FeedbackProvider.FeedbackType.None
        }
    }

    class Builder : FeedbackPolicy.Builder() {
        internal var stopBelow: Double = DEFAULT_STOP_BELOW
        internal var changeFactor: Double = DEFAULT_CHANGE_PERCENTAGE

        companion object {
            private const val DEFAULT_STOP_BELOW: Double = 20.0
            private const val DEFAULT_CHANGE_PERCENTAGE: Double = 20.0
        }

        fun setStopBelow(value: Double) = apply {
            if (value > 0)
                stopBelow = value
            else Logger.logError(TAG, "stop below must be greater than 0")
        }

        fun setChangeFactor(value: Double) = apply {
            if (value > 0)
                changeFactor = value
            else Logger.logError(TAG, "change factor must be greater than 0")
        }

        override fun build(): FeedbackPolicy {
            return DiscreteFeedbackPolicy(this)
        }
    }
}
package it.unimi.thetacamera.network.bitrate_policy

import it.unimi.thetacamera.utils.Logger

abstract class BitratePolicy (builder: Builder) {
    val targetFps: Double = builder.targetFps

    val fpsQueueMaxLife: Double = builder.fpsQueueMaxLife
    val startDelay: Double = builder.startDelay
    val excludeFpsOutliers: Boolean = builder.excludeFpsOutliers
    val adjustInterval: Double = builder.adjustInterval // in seconds

    val defaultTargetBirate: Double = builder.defaultTargetBirate
    val targetBitrateMin: Double = builder.targetBitrateMin
    val targetBitrateMax: Double = builder.targetBitrateMax

    abstract fun adjustBitrate(currentBitrate: Double, fps: Double): Double

    abstract class Builder {
        internal var targetFps: Double = DEFAULT_TARGET_FPS

        internal var fpsQueueMaxLife: Double = DEFAULT_FPS_QUEUE_LENGTH
        internal var startDelay: Double = DEFAULT_START_DELAY
        internal var excludeFpsOutliers: Boolean = DEFAULT_EXCLUDE_FPS_OUTLIERS
        internal var adjustInterval: Double = DEFAULT_ADJUST_INTERVAL

        internal var defaultTargetBirate: Double = DEFAULT_DEFAULT_TARGET_BITRATE
        internal var targetBitrateMin: Double = DEFAULT_TARGET_BITRATE_MIN
        internal var targetBitrateMax: Double = DEFAULT_TARGET_BITRATE_MAX

        companion object {
            internal val TAG = BitratePolicy::class.simpleName

            private const val DEFAULT_TARGET_FPS: Double = 24.0
            private const val DEFAULT_FPS_QUEUE_LENGTH: Double = 10.0
            private const val DEFAULT_START_DELAY: Double = 30.0
            private const val DEFAULT_ADJUST_INTERVAL: Double = 5.0
            private const val DEFAULT_DEFAULT_TARGET_BITRATE: Double = 15.0
            private const val DEFAULT_TARGET_BITRATE_MIN: Double = 5.0
            private const val DEFAULT_TARGET_BITRATE_MAX: Double = 40.0
            private const val DEFAULT_EXCLUDE_FPS_OUTLIERS: Boolean = true
        }

        fun setTargetFps(value: Double) = apply {
            if (value > 0)
                targetFps = value
            else Logger.logError(TAG, "Target FPS must be greater than 0")
        }

        fun setFpsQueueLength(value: Double) = apply {
            if (value > 0)
                fpsQueueMaxLife = value
            else Logger.logError(TAG, "FPS queue length must be greater than 0")
        }

        fun setExcludeFpsOutliers(value: Boolean) = apply {
            excludeFpsOutliers = value
        }

        fun setStartDelay(value: Double) = apply {
            if (value > 0)
                startDelay = value
            else Logger.logError(TAG, "Start delay must be greater than 0")
        }

        fun setAdjustInterval(value: Double) = apply {
            if (value > 0)
                adjustInterval = value
            else Logger.logError(TAG, "Adjust interval must be greater than 0")
        }

        fun setDefaultTargetBitrate(value: Double) = apply {
            if (value > 0.0)
                defaultTargetBirate = value
            else Logger.logError(TAG, "Default target bitrate must be greater than 0")
        }

        fun setTargetBitrateMin(value: Double) = apply {
            if (value > 0.0)
                targetBitrateMin = value
            else Logger.logError(TAG, "Target bitrate min must be greater than 0")
        }

        fun setTargetBitrateMax(value: Double) = apply {
            targetBitrateMax = value
        }

        abstract fun build(): BitratePolicy
    }
}
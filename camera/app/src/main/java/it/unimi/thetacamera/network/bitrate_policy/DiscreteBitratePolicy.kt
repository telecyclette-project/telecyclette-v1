package it.unimi.thetacamera.network.bitrate_policy

import it.unimi.thetacamera.utils.Logger

class DiscreteBitratePolicy(builder : Builder) : BitratePolicy(builder) {
    val fpsSuperLow: Double = builder.fpsSuperLow
    val fpsLow: Double = builder.fpsLow
    val fpsHigh: Double = builder.fpsHigh

    val reduceDrasticFactor: Double = builder.reduceDrasticFactor
    val reduceModerateFactor: Double = builder.reduceModerateFactor
    val increaseModerateFactor: Double = builder.increaseModerateFactor

    override fun adjustBitrate(currentBitrate: Double, fps: Double): Double {
        if (fps.isNaN())
            return currentBitrate
        if (fps < fpsSuperLow)
            return currentBitrate * reduceDrasticFactor
        else if (fps < fpsLow)
            return currentBitrate * reduceModerateFactor
        else if (fps > fpsHigh)
            return currentBitrate * increaseModerateFactor
        return currentBitrate
    }

    class Builder : BitratePolicy.Builder() {
        internal var fpsSuperLow: Double = DEFAULT_FPS_SUPER_LOW
        internal var fpsLow: Double = DEFAULT_FPS_LOW
        internal var fpsHigh: Double = DEFAULT_FPS_HIGH

        internal var reduceDrasticFactor: Double = DEFAULT_REDUCE_DRASTIC_FACTOR
        internal var reduceModerateFactor: Double = DEFAULT_REDUCE_MODERATE_FACTOR
        internal var increaseModerateFactor: Double = DEFAULT_INCREASE_MODERATE_FACTOR

        companion object {
            private const val DEFAULT_FPS_SUPER_LOW: Double = 10.0
            private const val DEFAULT_FPS_LOW: Double = 15.0
            private const val DEFAULT_FPS_HIGH: Double = 20.0
            private const val DEFAULT_REDUCE_DRASTIC_FACTOR: Double = 0.5
            private const val DEFAULT_REDUCE_MODERATE_FACTOR: Double = 0.8
            private const val DEFAULT_INCREASE_MODERATE_FACTOR: Double = 1.2
        }

        fun setFpsSuperLow(value: Double) = apply {
            if (value > 0)
                fpsSuperLow = value
            else Logger.logError(TAG, "FPS super low must be greater than 0")
        }

        fun setFpsLow(value: Double) = apply {
            fpsLow = value
        }

        fun setFpsHigh(value: Double) = apply {
            fpsHigh = value
        }

        fun setReduceDrasticFactor(value: Double) = apply {
            if (value > 0)
                reduceDrasticFactor = value
            else Logger.logError(TAG, "Reduce drastic factor must be greater than 0")
        }

        fun setReduceModerateFactor(value: Double) = apply {
            if (value <= 1.0)
                reduceModerateFactor = value
            else Logger.logError(TAG, "Reduce moderate factor must be less than or equal to 1.0")
        }

        fun setIncreaseModerateFactor(value: Double) = apply {
            if (value >= 1.0)
                increaseModerateFactor = value
            else Logger.logError(TAG, "Increase moderate factor must be greater or equal to 1.0")
        }

        override fun build(): BitratePolicy {
            return DiscreteBitratePolicy(this)
        }
    }
}
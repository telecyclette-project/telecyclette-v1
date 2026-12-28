package it.unimi.thetasmartphone.view

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.model.cycling_speed.CyclingSpeedFeedbackManager.FeedbackProvider

class AudioFeedbackController(context: Context): FeedbackProvider {
    private var mediaPlayerConnected = MediaPlayer.create(context, R.raw.connect).apply {
        setAudioAttributes(audioAttributes)
    }

    private var mediaPlayerDisconnected =
        MediaPlayer.create(context, R.raw.disconnect).apply {
            setAudioAttributes(audioAttributes)
        }

    private var mediaPlayerStartCycling =
        MediaPlayer.create(context, R.raw.start_cycling).apply {
            setAudioAttributes(audioAttributes)
        }

    private var mediaPlayerStopCycling =
        MediaPlayer.create(context, R.raw.stop_cycling).apply {
            setAudioAttributes(audioAttributes)
        }

    private var mediaPlayerIncreaseCycling =
        MediaPlayer.create(context, R.raw.speed_up_cycling).apply {
            setAudioAttributes(audioAttributes)
        }

    private var mediaPlayerDecreaseCycling =
        MediaPlayer.create(context, R.raw.speed_down_cycling).apply {
            setAudioAttributes(audioAttributes)
        }

    companion object {
        private val audioAttributes = AudioAttributes.Builder().run {
            setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            build()
        }
    }

    fun unload() {
        mediaPlayerConnected.release()
        mediaPlayerDisconnected.release()
    }

    fun playConnected() {
        play(mediaPlayerConnected)
    }

    fun playDisconnected() {
        play(mediaPlayerDisconnected)
    }


    fun playStartCycling() {
        play(mediaPlayerStartCycling)
    }

    fun playStopCycling() {
        play(mediaPlayerStopCycling)
    }

    fun playIncreaseCycling() {
        play(mediaPlayerIncreaseCycling)
    }

    fun playDecreaseCycling() {
        play(mediaPlayerDecreaseCycling)
    }

    private fun play(mediaPlayer: MediaPlayer) {
        if (!mediaPlayer.isPlaying)
            mediaPlayer.start()
    }

    override fun provideFeedback(feedback: FeedbackProvider.FeedbackType) {
        when (feedback) {
            FeedbackProvider.FeedbackType.Start -> playStartCycling()
            FeedbackProvider.FeedbackType.Stop -> playStopCycling()
            FeedbackProvider.FeedbackType.SpeedUp -> playIncreaseCycling()
            FeedbackProvider.FeedbackType.SpeedDown -> playDecreaseCycling()
            else -> {}
        }
    }
}
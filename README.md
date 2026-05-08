# Telecyclette Camera Application

Android camera plug-in for the [Telecyclette Project](https://www.telecyclette.eu/the-project/). The app runs on a Ricoh Theta camera and:

- connects to the signaling server over Socket.IO
- establishes a WebRTC session for live streaming
- streams camera video and audio to the remote peers
- reports connection and call status back to the UI
- records sensor and connection statistics during a call

## Project structure

- `app/` - Android application module containing the camera plug-in
- `app/src/main/java/it/unimi/thetacamera/` - application code
- `app/src/main/res/` - layouts, drawables, strings, and other Android resources
- `pluginlibrary/` - vendored Theta plug-in library sources and tests, kept for reference in the repository tree

## Requirements

- Android Studio with the Android SDK installed
- A Ricoh Theta device that supports the Theta plug-in framework
- Network access to the signaling server used by the Telecyclette system
- The Theta plug-in library dependency available through the configured Maven repository

The project uses the Gradle Android application plugin and targets Android 15 / API 35.

## Configuration

The app expects a signaling token resource, inside `app/src/main/java/it/unimi/thetacamera/newtork/SignalingServer.kt`.

## Permissions

The app requests the following Android permissions:

- `CAMERA`
- `RECORD_AUDIO`
- `INTERNET`
- `ACCESS_NETWORK_STATE`
- `CHANGE_NETWORK_STATE`
- `ACCESS_WIFI_STATE`
- `READ_EXTERNAL_STORAGE`
- `WRITE_EXTERNAL_STORAGE`

# The Telecyclette Project

More info about the Telecyclette Project can be found at https://www.telecyclette.eu/the-project/.
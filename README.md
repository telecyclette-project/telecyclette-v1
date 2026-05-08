# Telecyclette Smartphone Application

Android smartphone companion app for the [Telecyclette Project](https://www.telecyclette.eu/the-project/).
The app coordinates a Telecyclette session by:

- connecting to the Telecyclette signaling backend with Socket.IO
- exchanging WebRTC messages with camera and headset peers
- managing session state (start/stop call, peer connectivity, reconnection)
- collecting GPS and connection statistics and uploading session files to the backend
- providing audio and vibration feedback in online/offline states

## Project structure

- `app/` - Android application module containing the smartphone app
- `app/src/main/java/it/unimi/thetasmartphone/` - application code
- `app/src/main/res/` - layouts, drawables, strings, and other Android resources
- `app/src/test/` and `app/src/androidTest/` - unit and instrumentation tests

## Requirements

- Android Studio with the Android SDK installed
- Network access to the signaling server used by the Telecyclette system

The project uses the Gradle Android application plugin and targets Android 15 / API 35.

## Configuration

Before running, configure backend values in code:

- signaling base URL and socket path in `app/src/main/java/it/unimi/thetasmartphone/model/call/SignalingServer.kt`
- signaling auth token placeholder in `app/src/main/java/it/unimi/thetasmartphone/model/call/SignalingServer.kt`
	- current placeholder value: `<YOUR_TOKEN_HERE>`
- REST API base URL in `app/src/main/java/it/unimi/thetasmartphone/model/api/CommunicationController.kt`

## Permissions

The app requests the following Android permissions:

- `BLUETOOTH_CONNECT`
- `BLUETOOTH`
- `CAMERA`
- `RECORD_AUDIO`
- `MODIFY_AUDIO_SETTINGS`
- `INTERNET`
- `ACCESS_NETWORK_STATE`
- `CHANGE_NETWORK_STATE`
- `ACCESS_FINE_LOCATION`
- `ACCESS_COARSE_LOCATION`
- `CHANGE_WIFI_STATE`
- `ACCESS_WIFI_STATE`
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_MEDIA_PROJECTION`
- `FOREGROUND_SERVICE_MICROPHONE`
- `FOREGROUND_SERVICE_CAMERA`
- `FOREGROUND_SERVICE_LOCATION`
- `POST_NOTIFICATIONS`
- `VIBRATE`
- `READ_EXTERNAL_STORAGE`

# The Telecyclette Project

More information about the Telecyclette Project can be found at https://www.telecyclette.eu/the-project/.
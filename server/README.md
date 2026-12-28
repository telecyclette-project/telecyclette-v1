# Telecyclette Server

WebRTC signaling server for the [Telecyclette Project](https://www.telecyclette.eu/the-project/). This Node.js server enables real-time communication between multiple clients:

- Handles WebRTC peer discovery and session establishment via Socket.IO
- Manages connections for VR headsets, cameras, and smartphones
- Configures dynamic bitrate, resolution, codec, and FPS settings for optimized streaming
- Tracks and logs cycling speed and session data during active connections
- Provides an admin dashboard for monitoring and managing connections and parameters
- Serves WebRTC client interfaces for different device types

## Project structure

- `app.js` - Main server entry point
- `signaling-server/` - WebRTC signaling logic
  - `socket.js` - Socket.IO connection handling and authentication
  - `socket_handler.js` - WebRTC signaling message handlers
- `routes/` - Express routes
  - `api.js` - API endpoints for configuration and data retrieval
  - `clients.js` - WebRTC client routes for different device types
  - `admin.js` - Admin dashboard routes
- `controller/` - Business logic
  - `connection.js` - WebRTC connection configuration management
  - `cycling_speed.js` - Cycling speed parameter management
  - `logs.js` - Session data logging and retrieval
- `middleware/` - Express middleware
  - `file_upload.js` - File upload handling
- `public/` - Static client-side assets and UI
- `views/` - Pug templates for admin dashboard
- `test/` - Unit and integration tests

## Requirements

- Node.js (v14 or higher)
- npm or yarn
- Network access for Socket.IO communication
- Environment variables configured (see Configuration section)

## Configuration

Create a `.env` file in the project root with the variables as shown in `.env.example`.

# The Telecyclette Project

More info about the Telecyclette Project can be found at https://www.telecyclette.eu/the-project/.
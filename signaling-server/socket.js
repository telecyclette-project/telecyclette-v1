const sh = require("./socket_handler");
const authToken = process.env.AUTH_TOKEN || "<YOUR_TOKEN_HERE>";

/**
 * Map that keeps track of the active rooms and the role of each connected peer
 * @type {Map<string, string[]>}
 */
const peersToRoomsMap = new Map();

/**
 * Map that keeps track of the call status of each room: true if a call is ongoing, false otherwise
 * @type {Map<string, boolean>}
 */
const roomsStatus = new Map();

/**
 * Handles socket connections and events
 * @param {import('socket.io').Server} io - Server socket
 */
module.exports = (io) => {
    // Middleware to authenticate the user
    io.use((socket, next) => {
        const token = socket.handshake.auth.token;
        if (token === authToken) {
            console.log("Client authenticated!");
            return next();
        }
        console.log("Client unauthorized!");
        console.log("Socket not authorized:", socket);
        return next(new Error("Client not authorized!"));
    });

    /**
     * Event listeners for socket connections
     *
     * socket.broadcast.to(room).emit() sends the message to everybody in the room except the sender
     * io.to(room).emit() sends the message to everyone in the room including the sender
     * socket.emit() sends a message back to the client that sent the original message
     */
    io.on("connection", (socket) => {
        const peerID = socket.handshake.query.peerID;
        console.log(`User ${peerID} (${socket.id}) connected!`);

        // Register event handlers
        socket.on(
            "create or join",
            sh.onCreateOrJoinHandler(io, socket, peersToRoomsMap, roomsStatus)
        );
        socket.on("message", sh.onMessageHandler(socket));
        socket.on(
            "members",
            sh.onMembersHandler(io.sockets.adapter.rooms, peersToRoomsMap)
        );
        socket.on("start call", sh.onStartCall(io, roomsStatus));
        socket.on("stop call", sh.onStopCall(io, roomsStatus));
        socket.on("session data available", (room) => {
            const role = socket.handshake.query.role;
            console.log(`Session data available from ${role} in room ${room}`);
            socket.broadcast.to(room).emit("session data available", role);
        });
        socket.on("username", (room, username) => {
            console.log(`Received username "${username}" for room ${room}`);
            socket.broadcast.to(room).emit("username", username);
        });
        socket.on("file name", sh.onFilenameHandler(socket));
        socket.on(
            "disconnect",
            sh.onDisconnectHandler(io, socket, peersToRoomsMap, roomsStatus)
        );
        socket.on("connect_error", (error) => {
            console.log(`Connection error: ${error.message}`);
        });
        socket.on("connect_timeout", (timeout) => {
            console.log(`Connection timeout: ${timeout}ms`);
        });
    });
};

const { Socket, Server } = require("socket.io");

/**
 * Handler for incoming messages
 * @param {Socket} socket - Socket representing the incoming connection
 * @returns {Function} Function to handle messages
 */
function onMessageHandler(socket) {
    return function handleMessage(data) {
        const { peerID } = socket.handshake.query;
        const id = socket.id;
        const room = data.room;
        data.server_timestamp = Date.now();

        console.log(`User ${peerID} (${id}) said ${JSON.stringify(data)} to room ${room}`);
        socket.broadcast.to(room).emit("message", data);
    };
}

/**
 * Handler to return the peers already inside a room
 * @param {Map<string, Set<string>>} rooms - Server socket's rooms
 * @param {Map<string, string[]>} roomsMap - Server socket's ID-to-room/role map
 * @returns {Function} Function to handle member requests
 */
function onMembersHandler(rooms, roomsMap) {
    return function handleMembersRequest(room, callback) {
        console.log("Peer asking for clients inside the room");

        if (typeof callback !== "function") {
            return console.log("No callback function to call");
        }

        const clients = rooms.get(room);
        if (!clients) {
            console.log("No clients found inside the room");
            return callback([]);
        }

        const returnArray = Array.from(clients).map(socketID => {
            const [, role] = roomsMap.get(socketID) || [];
            return role;
        });

        console.log("Returning clients");
        callback(returnArray);
    };
}

/**
 * Handler for peer disconnection
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the disconnected connection
 * @param {Map<string, string[]>} roomsMap - Server socket's ID-to-room/role map
 * @param {Map<string, boolean>} roomsStatus - Map of room status
 * @returns {Function} Function to handle disconnection
 */
function onDisconnectHandler(io, socket, roomsMap, roomsStatus) {
    return function handleDisconnect() {
        const { peerID, role } = socket.handshake.query;
        const id = socket.id;

        console.log(`User ${peerID} (${role} - ${id}) has disconnected!`);
        console.log("Available rooms with related users", io.sockets.adapter.rooms);

        const socketData = roomsMap.get(id);
        if (!socketData) return;

        const [room] = socketData;
        roomsMap.delete(id);
        const clients = io.sockets.adapter.rooms.get(room) || new Set();
        const numClients = clients.size;
        if (numClients === 0) roomsStatus.delete(room);

        io.to(room).emit("peer disconnection", role);
    };
}

/**
 * Handler for creating or joining a room
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the incoming connection
 * @param {Map<string, string[]>} roomsMap - Server socket's ID-to-room/role map
 * @param {Map<string, boolean>} roomsStatus - Map of room status
 * @returns {Function} Function to handle room requests
 */
function onCreateOrJoinHandler(io, socket, roomsMap, roomsStatus) {
    return function handleCreateOrJoin(room, callback) {
        const { peerID, role } = socket.handshake.query;
        const id = socket.id;

        console.log(`Received request from user ${peerID} (${id}) to create or join room ${room}`);

        const clientsInRoom = io.sockets.adapter.rooms.get(room) || new Set();
        const numClients = clientsInRoom.size;

        console.log(`Room ${room} initially has ${numClients} member(s)`);

        if (numClients === 0) console.log(`User ${peerID} (${id}) created room ${room}`);

        if (numClients < 3) {
            socket.join(room);
            roomsMap.set(id, [room, role]);

            const clients = io.sockets.adapter.rooms.get(room) || new Set();
            const updatedClients = clients.size;
            console.log(`User ${peerID} (${id}) joined room ${room}`);
            console.log(`Room ${room} now has ${updatedClients} members`);
            console.log("Available rooms with related users", io.sockets.adapter.rooms);

            io.to(room).emit("join", role);
            if (callback) callback(roomsStatus.get(room) || false);

            if (updatedClients === 3) {
                console.log(`Room ${room} is complete. Sending ready message`);
                io.to(room).emit("ready");
            }
        } else {
            console.log(`Room ${room} already has ${numClients} members`);
            if (callback) callback(false);
            socket.emit("full", room);
        }
    };
}

/**
 * Handler to forward sensor data from Camera and Smartphone to the VR headset
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the incoming connection
 * @param {Map<string, string[]>} roomsMap - Map of socket IDs to (room, role)
 * @returns {Function} Function to handle sensor data forwarding
 */
function onSensorsHandler(io, socket, roomsMap) {
    return function handleSensorsData(room, data) {
        console.log("Forwarding sensor data to headset");

        const [, senderRole] = roomsMap.get(socket.id) || [];
        if (senderRole === "headset") {
            console.log("Wrong sender!");
            return;
        }

        const peersInRoom = io.sockets.adapter.rooms.get(room);
        if (!peersInRoom) {
            console.log("No peers found in the room");
            socket.emit("data not sent", "no peers in room");
            return;
        }

        for (const peerID of peersInRoom) {
            const [, peerRole] = roomsMap.get(peerID) || [];
            if (peerRole === "headset") {
                console.log("Sending data to VR Headset");
                io.to(peerID).emit("inertial data", data);
                return;
            }
        }

        console.log("No headset found in the room");
        socket.emit("data not sent", "no headset inside room");
    };
}

/**
 * Handler to broadcast the filename sent by the VR client to the Camera and Smartphone
 * @param {Socket} socket - Socket representing the incoming connection
 * @returns {Function} Function to handle filename broadcasting
 */
function onFilenameHandler(socket) {
    return function handleFilenameBroadcast(roomAndFileName) {
        const { room, filenameID: fileName } = roomAndFileName;
        console.log(`Received filename: ${fileName}`);
        socket.broadcast.to(room).emit("file name", fileName);
    };
}

/**
 * Handler to start a call and notify peers in the room
 * @param {Server} io - Server socket
 * @param {Map<string, boolean>} roomsStatus - Map of room status
 * @returns {Function} Function to handle call start
 */
function onStartCall(io, roomsStatus) {
    return function handleStartCall(room) {
        console.log("Starting call");
        roomsStatus.set(room, true);
        io.to(room).emit("start call");
    };
}

/**
 * Handler to stop a call and notify peers in the room
 * @param {Server} io - Server socket
 * @param {Map<string, boolean>} roomsStatus - Map of room
 * @returns {Function} Function to handle call stop
 */
function onStopCall(io, roomsStatus) {
    return function handleStopCall(room) {
        console.log("Stopping call");
        roomsStatus.set(room, false);
        io.to(room).emit("stop call");
    };
}

module.exports = {
    onMessageHandler,
    onMembersHandler,
    onDisconnectHandler,
    onCreateOrJoinHandler,
    onSensorsHandler,
    onFilenameHandler,
    onStartCall,
    onStopCall
};

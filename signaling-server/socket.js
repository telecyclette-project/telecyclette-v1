const sh = require("./socketHandler");
const db = require("../database/database");
const authToken = "TODO";
/**Map that keeps track of the room and the rool of each peer connected
 * @type {Map<string, string[]}
 */
const roomsMap = new Map();

/**
 * Represent the socket connection
 * @param {import('socket.io').Server} io - Server socket
 */
module.exports = (io) => {
    //middleware to authenticate user
    io.use((socket, next) => {
        if (socket.handshake.auth.token == authToken) {
            console.log("Client authenticated!");
            return next();
        } else {
            console.log("Client unauthorized!");
            console.log("Socket not authorized:", socket);
            return next(new Error("Client not authorized!"));
        }
    });

    /*
      socket.broadcast.to(room).emit() sends the message to everybody in the room except the sender
      io.to(room).emit() sends the message to everyone in the room including the sender
      socket.emit() sends a message back to the client that sent the original message
      */

    io.on("connection", (socket) => {
        console.log(
            `User ${socket.handshake.query.peerID} (${socket.id}) connected!`,
        );
        socket.on("create or join", sh.onCreateOrJoinHandler(io, socket, roomsMap));
        socket.on("message", sh.onMessageHandler(socket));
        socket.on(
            "members",
            sh.onMembersHandler(io.sockets.adapter.rooms, roomsMap),
        );
        socket.on("start call", (room) => {
            io.to(room).emit("start call");
        });
        socket.on("stop call", (room) => {
            io.to(room).emit("stop call");
        });
        socket.on("session data available", (room) => {
            socket.broadcast
                .to(room)
                .emit("session data available", socket.handshake.query.role);
        });
        socket.on("username", (room, username) => {
            socket.broadcast.to(room).emit("username", username);
        });
        socket.on("file name", (room, fileName) => {
            socket.broadcast.to(room).emit("file name", fileName);
        });
        socket.on("disconnect", sh.onDisconnectHandler(io, socket, roomsMap));
        socket.on("connect_error", (error) => {
            console.log(`Connection error: ${error.message}`);
        });
        socket.on("connect_timeout", (timeout) => {
            console.log(`Connection timeout: ${timeout}ms`);
        });
    });
};

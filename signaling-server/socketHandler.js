const { Socket, Server } = require("socket.io")

/**
 * Handler function for the incoming message
 * @param {Socket} socket - Socket representing the incoming connection
 */
function onMessageHandler(socket){
    function f(data){
        console.log(`User ${socket.handshake.query.peerID} (${socket.id}) said ${JSON.stringify(data)} to room ${data.room}`)
        socket.broadcast.to(data.room).emit('message', data)
    }
    return f
}
/**
 * Handler function that returns the peers already inside a room
 * @param {Map<string, Set<string>>} rooms - Server socket's rooms
 * @param {Map<string, string[]>} roomsMap - Server socket's map IDs - (room, role)
 * @returns 
 */
function onMembersHandler(rooms, roomsMap){
    function f(room, callback){
        console.log('Peer asking for clients inside the room')
        if (typeof callback !== 'function')
            return console.log('No callback function to call')
        const result = rooms.get(room)
        if(result === undefined){
            console.log('No clients found inside the room')
            return callback([])
        }
        const returnArray = []
        result.forEach(socketID => {
            const [room, role] = roomsMap.get(socketID)
            returnArray.push(role)
        })
        console.log('Returning clients')
        callback(returnArray)
    }
    return f
}
/**
 * Handler function for the disconnection of a peer
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the incoming connection
 * @param {Map<string, string[]>} roomsMap - Server socket's map IDs - (room, role)
 */
function onDisconnectHandler(io, socket, roomsMap){
    function f(){
        //when the client disconnects it's automatically thorwn out of the rooms it was in
        console.log(`User ${socket.handshake.query.peerID} (${socket.handshake.query.role} - ${socket.id}) has disconnected!`)
        console.log('Available rooms with related users', io.sockets.adapter.rooms)
        //notify the peer inside the room that the other peer has exited
        const socketData = roomsMap.get(socket.id)
        if(socketData){
            const [room,] = socketData
            io.to(room).emit('peer disconnection', socket.handshake.query.role)
        }
    }
    return f
}
/**
 * Handler function for the connection of a peer
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the incoming connection
 * @param {Map<string, string[]>} roomsMap - Server socket's map IDs - (room, role)
 */
function onCreateOrJoinHandler(io, socket, roomsMap){
    function f(room){
        console.log(`Received request from user ${socket.handshake.query.peerID} (${socket.id}) to create or join room ${room}`)
        //Room exists => get number of members or set that to 0
        const clientsInRoom = io.sockets.adapter.rooms.get(room)
        let numClients = clientsInRoom ? clientsInRoom.size : 0
        console.log(`Room ${room} has initially ${numClients} member(s)`)
        if (numClients === 0) {
            console.log(`User ${socket.handshake.query.peerID} (${socket.id}) created room ${room}`)
        } 
        if (numClients < 3) {
            const role = socket.handshake.query.role
            socket.join(room)
            roomsMap.set(socket.id, [room, role])
            numClients = io.sockets.adapter.rooms.get(room).size
            console.log('User', socket.handshake.query.peerID, '(',  socket.id, ')', 'joined room', room)
            console.log('Room',  room, 'has', numClients, 'members')
            console.log('Available rooms with related users', io.sockets.adapter.rooms)
            io.to(room).emit('join', role)
        } else { // max two clients
            console.log('Room', room, 'has already', numClients, 'members')
            socket.emit('full', room)
        }
        if (numClients === 3) {
            console.log('Room', room, 'is complete. Sending ready message')
            io.to(room).emit('ready')
        }
    }
    return f
}
/**
 * Handler function to forward the incoming sensor data from the Camera and Smartphone to the VR peer 
 * @param {Server} io - Server socket
 * @param {Socket} socket - Socket representing the incoming connection
 * @param {Map<string, string[]>} roomsMap - Server socket's map IDs - (room, role)
 */
function onSensorsHandler(io, socket, roomsMap){
    function f(room, data){
        console.log('Forwarding the sensors data to headset')
        const [, role] = roomsMap.get(socket.id)
        if(role === 'headset'){
            console.log('Wrong sender!')
            return
        }
        const peersID = io.sockets.adapter.rooms.get(room)
        for (const peer of peersID) {
            const [, role] = roomsMap.get(peer)
            if(role === 'headset'){
                console.log('Sending sata to VR Headset')
                io.to(peer).emit('inertial data', data)
                return
            }
        }
        socket.emit('data not sent', 'no headset inside room')
    }
    return f
}


module.exports = {
    onMessageHandler,
    onMembersHandler,
    onDisconnectHandler,
    onCreateOrJoinHandler,
    onSensorsHandler
}
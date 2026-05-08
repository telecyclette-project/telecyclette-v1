const { createServer } = require("node:http");
const { Server, Socket } = require("socket.io");
const { io } = require("socket.io-client");
const assert = require("assert");
const expect = require("chai").expect;
const sinon = require("sinon");
const { afterEach } = require("mocha");

/**
 * Socket used to communicate with the Signaling Server
 * @param {string} peerID - peer id
 * @param {string} role - peer's role
 * @returns {Socket<DefaultEventsMap, DefaultEventsMap>}
 */
function createSocketConnection(peerID, role) {
    const socket = io("http://localhost:3017", {
        path: "/socket.io/",
        autoConnect: false,
        //reconnect: true,
        auth: {
            token: "<YOUR_TOKEN_HERE>",
        },
        query: {
            peerID: peerID,
            role: role,
        },
        transports: ["polling"],
    });
    return socket;
}

describe("Testing the communication client-server via socket.io", function () {
    /**
     * Socket server
     * @type {Server<DefaultEventsMap, DefaultEventsMap, DefaultEventsMap, any>}
     */
    let ioServer;
    /**
     * HTTP Server
     * @type {Server<typeof IncomingMessage, typeof ServerResponse>}
     */
    let httpServer;
    /**
     * Server socket
     * @type {Socket<DefaultEventsMap, DefaultEventsMap, DefaultEventsMap, any>}
     */
    let serverSocket;
    /**
     * Camera client socket
     * @type {Socket<DefaultEventsMap, DefaultEventsMap>}
     */
    let cameraClient;
    /**
     * Smartphone client socket
     * @type {Socket<DefaultEventsMap, DefaultEventsMap>}
     */
    let smartphoneClient;
    /**
     * VR client socket
     * @type {Socket<DefaultEventsMap, DefaultEventsMap>}
     */
    let VRClient;
    before(function (done) {
        httpServer = createServer((request, response) => {
            console.log("client connected");
        });
        ioServer = new Server(httpServer, {
            path: "/socket.io/",
            cors: {
                origin: "*",
                methods: ["GET", "POST"],
            },
        });
        //nel caso volessi creare un nuovo server da zero, questo import lo tolgo e riattivo il codice nel
        //listen del server
        const socketListeners = require("../signaling-server/socket")(ioServer);
        httpServer.listen(3017, () => {
            console.log("Server partito");
            //console.log('Server IO', ioServer)
            /* ioServer.on("connection", (socket) => {
                console.log('Client connected!')
                serverSocket = socket
                //console.log('Server socket', serverSocket)
            }) */
            done();
        });
    });
    afterEach(function () {
        if (cameraClient && cameraClient.connected) cameraClient.disconnect();
        if (smartphoneClient && smartphoneClient.connected)
            smartphoneClient.disconnect();
        if (VRClient && VRClient.connected) VRClient.disconnect();
    });
    after(function () {
        ioServer.close();
        httpServer.close();
    });
    it("should connect", function (done) {
        cameraClient = createSocketConnection("cameraClient", "camera");
        cameraClient.on("connect", function () {
            //console.log('Camera socket', cameraClient)
            assert.equal(cameraClient.connected, true);
            cameraClient.disconnect();
            cameraClient.removeAllListeners();
            done();
        });
        cameraClient.connect();
    });
    it("should return which clients are inside a room without entering the room", function (done) {
        cameraClient = createSocketConnection(
            "cameraClient",
            "camera"
        ).connect();
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        ).connect();
        VRClient = createSocketConnection("VRClient", "headset").connect();

        cameraClient.emit("create or join", "testRoom");
        smartphoneClient.emit("create or join", "testRoom");

        VRClient.emit("members", "testRoom", function (response) {
            response.sort();
            assert.deepStrictEqual(response, ["camera", "smartphone"]);
            done();
        });
    });
    it("should not make the server crash", function (done) {
        cameraClient = createSocketConnection(
            "cameraClient",
            "camera"
        ).connect();
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        ).connect();
        VRClient = createSocketConnection("VRClient", "headset").connect();

        cameraClient.emit("create or join", "testRoom");
        smartphoneClient.emit("create or join", "testRoom");

        VRClient.emit("members", "testRoom", "not a function");
        setTimeout(done, 500);
    });
});

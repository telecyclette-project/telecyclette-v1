const { createServer } = require("node:http");
const { Server, Socket } = require("socket.io");
const { io } = require("socket.io-client");
const assert = require("assert");
const expect = require("chai").expect;
const sinon = require("sinon");
const fs = require("fs");
const path = require("path");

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
/**
 * Array of clients
 * @type {Array}
 */
const connections = [];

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
            token: process.env.AUTH_TOKEN || "<YOUR_TOKEN_HERE>",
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
        httpServer.listen(3017, () => {
            console.log("Server partito");
            ioServer.on("connection", (socket) => {
                console.log("Client connected!");
                serverSocket = socket;
                console.log(
                    "Server socket:",
                    serverSocket.id,
                    serverSocket._events
                );
            });
            done();
        });
    });
    beforeEach(function () {
        cameraClient = createSocketConnection("cameraClient", "camera");
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        );
        VRClient = createSocketConnection("VRClient", "headset");
        connections.push(cameraClient, smartphoneClient, VRClient);
    });
    afterEach(function () {
        //serverSocket.removeAllListeners()
        connections.forEach((client) => {
            if (client && client.connected) {
                console.log("Client disconnected");
                client.disconnect();
                //client.off() non ha senso perché creando nuovi socket nel beforeeach, non hanno nessun listener attaccato
            }
        });
    });
    after(function () {
        ioServer.close();
        httpServer.close();
    });

    //Unit tests

    it("should connect", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            assert.equal(cameraClient.connected, true);
            console.log("test 1:", cameraClient.id);
            console.log(
                "Server socket in test 1:",
                serverSocket.id,
                serverSocket._events
            );
            done();
        });
        cameraClient.connect();
    });
    /*
    cameraClient.on('connect', function () {
        console.log('Camera connected correctly!')
        //console.log('test 2:', cameraClient.id)
        SERVER SOCKET LISTENER
        //console.log('Server socket in test 2:', serverSocket.id, serverSocket._events)
    })
    */
    it("should be a response to the event", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            //console.log('test 2:', cameraClient.id)
            serverSocket.on("message", function (message) {
                console.log("Server says:", message);
                assert.equal(message, "messaggio da inviare");
                done();
            });
            //console.log('Server socket in test 2:', serverSocket.id, serverSocket._events)
        });
        cameraClient.connect();
        cameraClient.emit("message", "messaggio da inviare");
    });
});

describe.skip("Testing check before message event", function () {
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
        httpServer.listen(3017, () => {
            console.log("Server partito");
            ioServer.on("connection", (socket) => {
                console.log("Client connected!");
                serverSocket = socket;
                console.log(
                    "Server socket:",
                    serverSocket.id,
                    serverSocket._events
                );
            });
            done();
        });
    });
    beforeEach(function () {
        cameraClient = createSocketConnection("cameraClient", "camera");
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        );
        VRClient = createSocketConnection("VRClient", "headset");
        connections.push(cameraClient, smartphoneClient, VRClient);
    });
    afterEach(function () {
        //serverSocket.removeAllListeners()
        connections.forEach((client) => {
            if (client && client.connected) {
                console.log("Client disconnected");
                client.disconnect();
                //client.off() non ha senso perché creando nuovi socket nel beforeeach, non hanno nessun listener attaccato
            }
        });
    });
    after(function () {
        ioServer.close();
        httpServer.close();
    });

    function checkIncomingMessage(message) {
        ioServer.to(message.room).emit("hello");
    }

    it("should allow message", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("create or join", function (room) {
                serverSocket.join(room);
            });
            serverSocket.on("message", checkIncomingMessage);
        });
        cameraClient.on("hello", function () {
            done();
        });
        cameraClient.connect();
        cameraClient.emit("create or join", "abc");
        cameraClient.emit("message", { even: "abc" });
    });
});

describe.skip("Testing inertial data exchange", function () {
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
            maxHttpBufferSize: 1e8,
        });
        httpServer.listen(3017, () => {
            console.log("Server partito");
            ioServer.on("connection", (socket) => {
                console.log("Client connected!");
                serverSocket = socket;
                console.log(
                    "Server socket:",
                    serverSocket.id,
                    serverSocket._events
                );
            });
            done();
        });
    });
    beforeEach(function () {
        cameraClient = createSocketConnection("cameraClient", "camera");
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        );
        VRClient = createSocketConnection("VRClient", "headset");
        connections.push(cameraClient, smartphoneClient, VRClient);
    });
    afterEach(function () {
        //serverSocket.removeAllListeners()
        connections.forEach((client) => {
            if (client && client.connected) {
                console.log("Client disconnected");
                client.disconnect();
                //client.off() non ha senso perché creando nuovi socket nel beforeeach, non hanno nessun listener attaccato
            }
        });
    });
    after(function () {
        ioServer.close();
        httpServer.close();
    });

    const finalObj = {};

    //Events handler

    function checkCommonData(data, number) {
        const ObjKeys = Object.keys(data);
        if (!ObjKeys.includes("sender") || !ObjKeys.includes("timestamp")) {
            return "Missing property!";
        }
        if (typeof data.sender !== "string" || !Array.isArray(data.timestamp)) {
            return "Properties' format incorrect!";
        }
        if (data.timestamp.length !== elementNumber) {
            return "Missing value/s inside array!";
        }
        return "";
    }

    function checkCameraData(data, number) {
        const ObjKeys = Object.keys(data);
        if (
            !ObjKeys.includes("accelerometer") ||
            !ObjKeys.includes("gyroscope")
        ) {
            return "Missing property!";
        }
        if (
            !Array.isArray(data.accelerometer) ||
            !Array.isArray(data.gyroscope)
        ) {
            return "Properties' format incorrect!";
        }
        if (
            data.accelerometer.length !== number ||
            data.gyroscope.length !== number
        ) {
            return "Missing value/s inside array!";
        }
        for (let index = 0; index < number; index++) {
            const acc = data.accelerometer[index];
            const gyro = data.gyroscope[index];
            if (!Array.isArray(acc) || !Array.isArray(gyro)) {
                return "Properties' format incorrect!";
            }
            if (acc.length !== 3 || gyro.length !== 3) {
                return "Missing value/s inside array!";
            }
        }
        return "";
    }

    function checkSmartphoneData(data, number) {
        const ObjKeys = Object.keys(data);
        if (!ObjKeys.includes("position")) {
            return "Missing property!";
        }
        if (!Array.isArray(data.position)) {
            return "Properties' format incorrect!";
        }
        if (data.position.length !== number) {
            return "Missing value/s inside array!";
        }
        for (const pos of data.position) {
            if (!Array.isArray(pos)) {
                return "Properties' format incorrect!";
            }
            if (pos.length !== 2) {
                return "Missing value/s inside array!";
            }
        }
        return "";
    }

    function saveInertialData(data) {
        return;
    }

    /**
     * A typical object from the camera should be this
     * {
     *     sender: "camera",
     *     timestamp: [0,1,2,3,4,5,6,7,8,9],
     *     accelerometer: [[x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z],
     *                     [x,y,z], [x,y,z], [x,y,z]],
     *     gyroscope: [[x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z], [x,y,z],
     *                 [x,y,z], [x,y,z], [x,y,z]]
     * }
     * A typical object from the smartphone should be this
     * {
     *     sender: "smartphone",
     *     timestamp: [0,1,2,3,4,5,6,7,8,9],
     *     position: [[lt, lg], [lt, lg], [lt, lg], [lt, lg], [lt, lg], [lt, lg], [lt, lg],
     *                [lt, lg], [lt, lg], [lt, lg]]
     * }
     * All the array must have length of 10
     * @param {string} room - Room's name
     * @param {Object} data - Data sent by the peers
     */
    function sensorsHandler(room, data) {
        //TODO controlla che l'utente che invia i dati sia effettivamente in una chiamata
        console.log("Sensor event fired");
        const elementNumber = 100;
        let errorMessage = checkCommonData(data, elementNumber);
        if (errorMessage !== "")
            return serverSocket.emit("sensors data error", errorMessage);
        if (data.sender === "camera") {
            errorMessage = checkCameraData(data, elementNumber);
        } else if (data.sender === "smartphone") {
            errorMessage = checkSmartphoneData(data, elementNumber);
        } else {
            errorMessage = "Wrong sender!";
        }
        if (errorMessage !== "")
            return serverSocket.emit("sensors data error", errorMessage);
        if (!finalObj[room]) {
            finalObj[room] = data;
        } else {
            finalObj[room] = {
                ...finalObj[room],
                ...data,
            };
        }
        saveInertialData(finalObj);
    }

    it("should throw a sensors data error: wrong sender", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Wrong sender!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: "headset",
            timestamp: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
            position: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: missing credential", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Missing property!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            timestamp: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
            position: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: missing credential", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Missing property!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: "camera",
            position: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: missing credential", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Missing property!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: "camera",
            timestamp: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: missing credential", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Missing property!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {});
    });
    it("should throw a sensors data error: wrong sender", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Properties' format incorrect!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: 231,
            timestamp: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
            position: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: wrong sender", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Properties' format incorrect!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: "231",
            timestamp: { arr: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9] },
            position: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
        });
    });
    it("should throw a sensors data error: wrong sender", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Properties' format incorrect!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: "231",
            timestamp: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9],
            position: new Set([0, 1, 2, 3, 4, 5, 6, 7, 8, 9]),
        });
    });
    it("should throw a sensors data error: wrong sender", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("sensors", sensorsHandler);
        });
        cameraClient.on("sensors data error", function (data) {
            console.log("Client event");
            assert.equal(data, "Properties' format incorrect!");
            done();
        });
        cameraClient.connect();
        cameraClient.emit("sensors", "STANZA", {
            sender: 231,
            timestamp: true,
            position: new Set([0, 1, 2, 3, 4, 5, 6, 7, 8, 9]),
        });
    });
});

describe.skip("Testing the upload of a file", function () {
    function fileHandler(room, data, fileName) {
        const filePathToSave = path.join(__dirname, "..", "uploads", fileName);
        try {
            fs.writeFileSync(filePathToSave, Buffer.from(data));
        } catch (error) {
            serverSocket.emit("uploadOutcome", "failure");
        }
        serverSocket.emit("uploadOutcome", "success");
    }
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
            maxHttpBufferSize: 1e8,
        });
        httpServer.listen(3017, () => {
            console.log("Server partito");
            ioServer.on("connection", (socket) => {
                console.log("Client connected!");
                serverSocket = socket;
                console.log(
                    "Server socket:",
                    serverSocket.id,
                    serverSocket._events
                );
            });
            done();
        });
    });
    beforeEach(function () {
        cameraClient = createSocketConnection("cameraClient", "camera");
        smartphoneClient = createSocketConnection(
            "smartphoneClient",
            "smartphone"
        );
        VRClient = createSocketConnection("VRClient", "headset");
        connections.push(cameraClient, smartphoneClient, VRClient);
    });
    afterEach(function () {
        //serverSocket.removeAllListeners()
        connections.forEach((client) => {
            if (client && client.connected) {
                console.log("Client disconnected");
                client.disconnect();
                //client.off() non ha senso perché creando nuovi socket nel beforeeach, non hanno nessun listener attaccato
            }
        });
    });
    after(function () {
        ioServer.close();
        httpServer.close();
    });
    it("should update the file", function (done) {
        cameraClient.on("connect", function () {
            console.log("Camera connected correctly!");
            serverSocket.on("fileInertialData", fileHandler);
        });
        cameraClient.on("uploadOutcome", function (data) {
            console.log("Client event");
            assert.equal(data, "success");
            done();
        });
        cameraClient.connect();
        const filePathToSend = path.join(__dirname, "..", "views", "auth.pug");
        let fileData;
        try {
            fileData = fs.readFileSync(filePathToSend);
        } catch (error) {
            console.error("Error when reading file");
        }
        cameraClient.emit(
            "fileInertialData",
            "STANZA",
            fileData,
            path.basename(filePathToSend)
        );
    });
});

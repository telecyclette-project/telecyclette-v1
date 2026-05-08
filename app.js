require("dotenv").config();

// Server creation, needed to open up the socket.io connection
const express = require("express");
const parser = require("body-parser");
const cors = require("cors");
const app = express();

app.use(cors());
app.use(parser.json());

const server = require("http").createServer(app);
const io = require("socket.io")(server, {
    path: process.env.SOCKET_ROUTE,
    cors: {
        origin: "*",
        methods: ["GET", "POST"],
    },
    pingInterval: 10000, // Interval between pings to client
    pingTimeout: 5000, // Max pong wait time
});

// Socket creation
const socketListeners = require("./signaling-server/socket")(io);

const pt = require("path");

const flash = require("connect-flash");
const session = require("express-session");

const api_router = require("./routes/api");
const client_router = require("./routes/clients");
const admin_router = require("./routes/admin");

// Static files in the public folder
app.use(express.static(pt.join(__dirname, "public")));

// This will set the view engine to pug for dynamic html rendering
app.set("view controller", "pug");

// API routes
app.use(process.env.API_ROUTE, api_router);

//middleware used for parsing data from the request body
app.use(parser.urlencoded({ extended: false }));

// Flash middleware for error messages
app.use(flash());

// WebRTC client routes
app.use(process.env.CLIENT_ROUTE, client_router);

// Admin routes
app.use(process.env.ADMIN_ROUTE, admin_router);


server.listen(process.env.SERVER_PORT || 3024, () => {
    const host = server.address().address;
    const port = server.address().port;
    console.log(`Server listening at http://${host}:${port}`);

    const mode = process.env.NODE_ENV;
    console.log("Environment mode: " + mode);

    // Print all environment variables in development mode
    if (mode === "development") {
        for (let key in process.env)
            if (process.env.hasOwnProperty(key))
                console.log(key, process.env[key]);
    }
});

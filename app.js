//loads env variable from .env file into process.env
require("dotenv").config(); //{ path: `.env.${process.env.NODE_ENV}` }

//server creation, I need the server instance to open up the socket.io connection
const express = require("express");
const parser = require("body-parser");
const cors = require("cors");
const app = express();

//enable cors requests
app.use(cors());
//this will make me use the information sent through the api inside the JSON obj
app.use(parser.json());

const server = require("http").createServer(app);
const io = require("socket.io")(server, {
  path: "/socket.io/",
  cors: {
    origin: "*",
    methods: ["GET", "POST"],
  },
});
//socket creation
const socketListeners = require("./signaling-server/socket")(io);

const pt = require("path");

const flash = require("connect-flash");
const session = require("express-session");
const pgSession = require("connect-pg-simple")(session);

const api_router = require("./routes/api");
const admin_router = require("./routes/admin");
const client_router = require("./routes/clientWebRTC");
const path = require("./util/path");
const db = require("./database/db");

//middleware for sharing public resources (js file) /home/saveriop/telecyclette/public
if (process.env.NODE_ENV === "development") {
  app.use(express.static(pt.join(__dirname, "public", "dev")));
} else if (process.env.NODE_ENV === "production") {
  app.use(express.static(pt.join(__dirname, "public", "prod")));
}

//this will make me use pug for dynamic html pages
app.set("view controller", "pug");

//all api calls are managed by the router
app.use(process.env.API_ROUTE, api_router);

//middleware used for parsing data from the request body
app.use(parser.urlencoded({ extended: false }));

//session initialization
app.use(
  session({
    secret: process.env.SESSION_PASSWORD,
    //session doesn't change automatically
    resave: false,
    //session not saved if just created and not modified
    saveUninitialized: false,
    //where the session are being stored
    store: new pgSession({
      pool: db,
      tableName: "session",
    }),
    cookie: {
      //15 minute just for testing
      maxAge:
        process.env.SESSION_MAXAGE_MILL *
        process.env.SESSION_MAXAGE_SEC *
        process.env.SESSION_MAXAGE_MIN,
      //secure: true // ENABLE ONLY ON HTTPS
      //WITH THIS THE SESSION WILL CHANGE CONSTANTLY AND NOTHING WORKS
    },
  }),
);

//falsh used for error messages
app.use(flash());

//page for user's managment
app.use(process.env.ADMIN_ROUTE, admin_router);

//page for the WebRTC Client
app.use(process.env.CLIENT_ROUTE, client_router);

//server is listening
server.listen(process.env.SERVER_PORT || 3024, () => {
  const host = server.address().address;
  const port = server.address().port;
  console.log(`Server listening at http://${host}:${port}`);
  const mode = process.env.NODE_ENV;
  console.log("Value of the NODE_ENV environment variables:", mode);
  if (mode === "development") {
    // Iterate through the process.env object
    for (let key in process.env) {
      // Check if the property belongs to the object itself
      if (process.env.hasOwnProperty(key)) {
        // Print the key and the value
        console.log(key, process.env[key]);
      }
    }
  }
});

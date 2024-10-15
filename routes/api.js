//this file is used to manage all the possible api. The code that runs on each endpoint is managed
//by the controller file
const express = require("express");

const controller = require("../controller/apiContr");
const { authorization } = require("../middleware/isAuth");
const { saveFile } = require("../middleware/fileUpload");

const router = express.Router();

//ENDPOINTS

//POST /connection
router.post("/connection", authorization, controller.createConnection);

//DELETE /connection
router.delete("/connection", authorization, controller.stopConnection);

//GET /connections
router.get("/connections", authorization, controller.getConnections);

//GET /session-data
router.get("/session-data/:fileName", controller.serveFile);

//POST /session-data
router.post("/session-data", saveFile, controller.handleFile);

module.exports = router;

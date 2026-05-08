const express = require("express");

const connection_controller = require("../controller/connection");
const cycling_speed_controller = require("../controller/cycling_speed");
const logs_controller = require("../controller/logs");
const { save_file } = require("../middleware/file_upload");

const router = express.Router();

// Endpoints:
// Base URL: https://develop.ewlab.di.unimi.it/telecyclette/api/

// GET /connection/config
router.get("/connection/config", connection_controller.get_config);

// POST /connection/config
router.post("/connection/config", connection_controller.save_config);

// GET /cycling-speed/config
router.get("/cycling-speed/config", cycling_speed_controller.get_config);

// POST /cycling-speed/config
router.post("/cycling-speed/config", cycling_speed_controller.save_config);

// GET /session-data/search/:sessionID
router.get("/session-data/search/:sessionID", logs_controller.search_files);

// GET /session-data/:filename
router.get("/session-data/:filename", logs_controller.serve_file);

// POST /session-data
router.post("/session-data", save_file, logs_controller.handle_file);

module.exports = router;

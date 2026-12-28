const express = require("express");

const router = express.Router();

router.get("/logs/", (req, res, next) => {
    res.render("logs.pug");
});

router.get("/connection/", (req, res, next) => {
    res.render("connection.pug");
});

router.get("/cycling-speed/", (req, res, next) => {
    res.render("cycling_speed.pug");
});

module.exports = router;

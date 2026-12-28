const express = require("express");

const router = express.Router();

router.get("/VRClient/", (req, res, next) => {
    res.render("client.pug", {
        client_name: "VRHeadset",
    });
});

router.get("/CameraClient/", (req, res, next) => {
    res.render("client.pug", {
        client_name: "Camera",
    });
});

router.get("/SmartphoneClient/", (req, res, next) => {
    res.render("client.pug", {
        client_name: "Smartphone",
    });
});

module.exports = router;

const express = require('express')

const router = express.Router()

router.get('/TripleClient/', (req, res, next) => {
    res.render('TripleClient.pug', {
        CLIENT_URL: process.env.CLIENT_URL,
        CLIENT_PATH: process.env.CLIENT_PATH,
    })
})

router.get('/VRClient/', (req, res, next) => {
    res.render('VRHeadset.pug', {
        CLIENT_URL: process.env.CLIENT_URL,
        CLIENT_PATH: process.env.CLIENT_PATH,
        client_name: "VRHeadset",
    })
})

router.get('/CameraClient/', (req, res, next) => {
    res.render('VRHeadset.pug', {
        CLIENT_URL: process.env.CLIENT_URL,
        CLIENT_PATH: process.env.CLIENT_PATH,
        client_name: "Camera",
    })
})

router.get('/SmartphoneClient/', (req, res, next) => {
    res.render('VRHeadset.pug', {
        CLIENT_URL: process.env.CLIENT_URL,
        CLIENT_PATH: process.env.CLIENT_PATH,
        client_name: "Smartphone",
    })
})

router.get('/', (req, res, next) => {
    res.render('ClientWebRTC.pug', {
        CLIENT_URL: process.env.CLIENT_URL,
        CLIENT_PATH: process.env.CLIENT_PATH
    })
})

module.exports = router
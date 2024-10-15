const multer = require('multer')

const fileStorage = multer.diskStorage({
    destination: function (req, file, cb) {
        cb(null, 'uploads')
    },
    filename: function (req, file, cb) {
        cb(null, file.originalname)
    }
})

const fileFilter = function (req, file, cb) {
    console.log('File mimetype:', file.mimetype)
    if (file.mimetype !== 'text/plain'){
        req.errorMessageFileHandling = 'File format not supported'
        return cb(null, false)
    }
    cb(null, true)
}

const upload = multer({
    storage: fileStorage,
    fileFilter: fileFilter
})

exports.saveFile = upload.single('file')
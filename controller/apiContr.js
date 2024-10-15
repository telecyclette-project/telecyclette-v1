const db = require('../database/database')
const fs = require('fs')
const path = require('path')

//TODO encrypt password

/**
 * Middleware used for POST request. Create a new connection.
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next
 */
exports.createConnection = async (req, res, next) => {
    console.log('sono nell\'endpoint POST')
    const ipaddress = req.body.ipaddress
    const port = req.body.port
    //first check if ip address and port are not empty
    if (ipaddress === '' || port === '' || !ipaddress || !port) {
        console.error('Porta o indirizzo ip non forniti')
        return res.status(422).json({
            error: 'Port or IP address not provided'
        })
    }
    console.log('indirizzo ip e porta', ipaddress, port)
    //if no error occurs, the connection can be created
    let result
    try{
        result = await db.createConnection(req.userid, ipaddress, port)
    } catch(err){
        /*
        23505 - unique_violation
        22003 - numeric_value_out_of_range
        22P02 - invalid_text_representation
        */
       console.error('Errore:', err)
        if (err.code === '23505') {
            console.error('Sending status code 409 with error: Connection already created')
            return res.status(409).json({
                error: 'Connection already created'
            })
        }
        if (err.code === '22003') {
            console.error('Sending status code 422 with error: Port number out of range')
            return res.status(422).json({
                error: 'Port number out of range'
            })
        }
        if (err.code === '22P02') {
            console.error('Sending status code 422 with error: Invalid IP address or port')
            return res.status(422).json({
                error: 'Invalid IP address or port'
            })
        }
        if (err) {
            console.error('codice errore', err.code)
            return res.status(422).json({
                error: 'Error occurred when creating connection'
            })
        }
    }
    console.log('risultato inserimento', result)
    //resource created successfullt
    res.sendStatus(201)
}

/**
 * Middleware used for DELETE request. Delete the connection related with the user who send it.
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
 */
exports.stopConnection = async (req, res, next) => {
    console.log('sono nell\'endpoint DELETE')
    //if no error occurs, the connection can be deleted
    let result
    try{
        result = await db.stopConnection(req.userid)
    } catch(err){
        console.error('errore cancellazione', err)
        console.error('codice errore', err.code)
        return res.status(422).json({
            error: 'Error occurred when deleting connection'
        })
    }
    console.log('risutato cancellazione', result)
    if (result.rowCount === 0) {
        return res.status(404).json({
            error: 'No connection found'
        })
    }
    //resource deleted correctly
    res.sendStatus(204)
}

/**
 * Middleware used for GET request. Returns an array containing the connection associate to the requesting user.
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next
 */
exports.getConnections = async (req, res, next) => {
    console.log('sono nell\'endpoint GET')
    console.log('authorization header', req.headers.authorization)
    //if no error occurs, the connections get fetched
    let result
    try{
        result = await db.getConnection(req.userid)
    } catch(err){
        console.error('errore selezione connessioni', err)
        return res.status(502).json({
            error: "Server error"
        })
    }
    console.log('risultato query selezione connessioni', result)
    if (result.rowCount === 0) {
        return res.sendStatus(204)
    }
    res.status(200).json({
        retirementHomeID: result.rows[0].streamto,
        ipAddress: result.rows[0].ipaddress,
        port: result.rows[0].port
    })
}

/**
 * Middleware used for handle the file after it has been saved/declined by multer
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next
 */
exports.handleFile = async (req, res, next) => {
    if(req.file){
        console.log('File uploaded correctly', req.file.filename)
        return res.status(201).json({
            message: 'File correctly uploaded'
        })
    } else if(req.errorMessageFileHandling) {
        return res.status(400).json({
            error: req.errorMessageFileHandling
        })
    }
    return res.status(500).json({
        error: 'Server error'
    })
}

/**
 * Middleware used for serve the file to the VR Client
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next
 */
exports.serveFile = async (req, res, next) => {
    const fileName = req.params.fileName
    if(!fileName)
        return res.status(400).json({ error: 'File name missing' })
    const filePath = path.join(__dirname, '..', 'uploads', fileName)
    if(!fs.existsSync(filePath))
        return res.status(404).json({ error: 'File not found'})
    res.download(filePath, function(err){
        if(err)
            console.error('Something went wrong with the dowload')
        console.log('File served correctly', fileName)
        const newPath = filePath.replace(`/${fileName}`, `/old-session-files/${fileName}`)
        fs.rename(filePath, newPath, (err) => {
            if(err)
                console.log('Error while moving the fetched files inside the new folder', err)
        })
    })
}
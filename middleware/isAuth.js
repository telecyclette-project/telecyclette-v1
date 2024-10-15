const db = require('../database/database')

/**
 * Checks whether the client is logged in or not. In that case the client get redirected 
 * to the login page.
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next  
 */
exports.auth = (req, res, next) => {
    console.log('middleware auth')
    if (!req.session.isLoggedIn) {
        return res.redirect('/telecyclette/admin/')
    }
    next()
}

/**
 * Checks whether the client is logged in or not. In that case the client get redirected 
 * to the login page.
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next  
 */
exports.authorization = async (req, res, next) => {
    console.log('middleware authorization API')
    //I take username and password from the authorization header, which format is "Basic <encodedString>"
    //First I'll split to take the encodedString, which format is "<username:password>", then I'll
    //split again to get each param. Of course it has to be decoded.
    if (!req.headers.authorization) {
        console.error('Missing authentication header')
        return res.status(422).json({
            error: "Missing authentication header"
        })
    }
    const encodedString = req.headers.authorization.split(' ')[1]
    const decodedString = atob(encodedString)
    const [username, password] = decodedString.split(':')
    console.log('credenziali decodificate', decodedString)
    if (username == '' || password == '') {
        console.error("Missing user's credential")
        return res.status(422).json({
            error: "Missing user's credential"
        })
    }
    console.log('username', username, 'password', password)
    let result
    try {
        result = await db.getUsers(username)
    } catch (err) {
        console.error('errore usercheck', err)
        return res.status(502).json({
            error: "Server error"
        })
    }
    console.log('risultato usercheck', result.rows)
    if (result.rows[0] === undefined) {
        console.log('err 403')
        return res.status(403).json({
            error: "Unknown user, sign up first"
        })
    }
    if (result.rows[0].password !== password) {
        console.log('err 401')
        return res.status(401).json({
            error: "Wrong password"
        })
    }
    console.log('code 200')
    //return result.rows[0].userid
    req.userid = result.rows[0].userid
    next()
}
const db = require('../database/database')

let admin

//GENERAL FUNCTIONS

/**
 * Function used to check user's credential and returns a possible error
 * @param {Object} credential - Object containing user's credential
 * @param {String} credential.action - Origin of the function call
 * @param {String} credential.userid - User's ID
 * @param {String} credential.username - User's username
 * @param {String} credential.password - User's password
 * @returns {String | Boolean} - Error description or 'true' if no error occurs
*/
function checkCredential({ action, userid, username, password }) {
    console.log(`Funzione controllo dati inseriti: a ${action}, id ${userid}, user ${username}, pass ${password}`)
    if (!userid || !username || !password)
        return 'Missing data'
    if (userid.length > 50)
        return 'UserID too long, insert max 50 chars'
    if (username.length > 50)
        return 'Username too long, insert max 50 chars'
    if (password.length > 128)
        return 'Password too long, insert max 128 chars'
    return true
}

//LOGIN FUNCTIONS

/**
 * Function used to return the login page
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
 * @returns 
*/
exports.getLoginPage = (req, res, next) => {
    console.log('Sono nel get della pagina principale')
    console.log('sessione', req.sessionID)
    const error = req.flash('error')[0]
    console.log('errore lettura flash', error)
    return res.render('auth.pug', {
        errorMessage: error
    })
}

/**
 * Endpoint used to let the admin login through the online web page
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
 * @returns 
*/
exports.postLogin = async (req, res, next) => {
    console.log('sono nella seconda chiamata api')
    console.log('sessione', req.sessionID)
    console.log('credenziali', req.body.username, req.body.password)
    const username = req.body.username
    const password = req.body.password
    try {
        result = await db.getAdmins()
    } catch (error) {
        console.log('Error during login phase')
        req.flash('error', 'Error during login phase')
        return res.redirect('/telecyclette/admin/')
    }
    console.log('risultato login admin', result.rows)
    admin = result.rows
    let check
    admin.forEach(item => {
        if (item.username === username && item.password === password)
            check = true
    })
    if (check) {
        console.log('db u:', username, 'p:', password)
        req.session.user = { username: username, password: password }
        req.session.isLoggedIn = true
        return req.session.save(() => {
            res.redirect('/telecyclette/admin/users')
        })
    }
    req.flash('error', 'Wrong credential')
    return res.redirect('/telecyclette/admin/')
}

//MAIN PAGE FUNCTIONS

/**
 * Function called to open the main page, which shows the table with all the users
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
*/
exports.getUsersPage = async (req, res, next) => {
    console.log('Pagina principale')
    console.log('fetch degli utenti per la pagina web')
    try {
        result = await db.getAllUsers()
    } catch (error) {
        //TODO manage a possible error of the DB
    }
    console.log('risultato fetch utenti', result.rows)
    const errorMessage = req.flash('errorMessage')[0]
    console.log('messaggio di errore:', errorMessage)
    res.render('main.pug', {
        users: result.rows,
        errorMessage: errorMessage
    })
}

//ADD USER FUNCTIONS

/**
 * Function called when opening the page to add a new user
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
*/
exports.getAddPage = async (req, res, next) => {
    console.log('aperta pagina di aggiunta dell\'utente')
    console.log('URL pagina aggiunta modifica utente', req.url)
    console.log('QUERY', req.query)
    console.log('PARAMS', req.params)
    let userid
    let user
    let role
    let title = 'New User'
    let method = 'POST'
    let sendBtnName = 'Add'
    let originalID
    if (req.params.action === 'edit') {
        console.log('raccolta dati edit user')
        userid = req.query.userid
        originalID = userid
        user = req.query.username
        role = req.query.roleChoice
        title = 'Edit User'
        method = 'PATCH'
        sendBtnName = 'Edit'
    }
    const errorMessage = req.flash('errorMessage')[0]
    if (errorMessage != undefined) {
        console.log('errore nella modifica di un utente', errorMessage, typeof errorMessage)
        originalID = req.flash('originalID')[0]
        userid = req.flash('userid')[0]
        user = req.flash('user')[0]
        role = req.flash('role')[0]
        title = req.flash('title')[0]
        method = req.flash('method')[0]
        sendBtnName = req.flash('sendBtnName')[0]
        console.log('valori letti', userid, user, role, title, method, sendBtnName)
    }
    try {
        result = await db.getRetirementHomes()
    } catch (error) {
        
    }
    console.log('valori letti', userid, user, role, title, method, sendBtnName)
    res.render('user.pug', {
        title: title,
        method: method,
        originalID: originalID,
        userid: userid,
        username: user,
        role: role,
        streamto: result.rows,
        sendBtnName: sendBtnName,
        errorMessage: errorMessage
    })
}

const roles = ['admin', 'buddy', 'ret home']

/**
 * Function called when pressing the add button. Add the new user to DB
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
*/
exports.addUser = async (req, res, next) => {
    console.log('aggiunta nuovo utente per la pagina web')
    const userid = req.body.userid.trim()
    const user = req.body.username.trim()
    const password = req.body.password.trim()
    //I use this check in order to insert in the DB the value NULL, otherwise the column 'role'
    //has a value which is empty and not NULL
    const role = roles.indexOf(req.body.roleChoice) === -1 ? 'buddy' : req.body.roleChoice
    const streamto = req.body.streamToChoice === 'NULL' ? undefined : req.body.streamToChoice
    //check dei dati dell'utente: lunghezza userid username e password, nessun campo vuoto
    const check = checkCredential({
        action: 'ADD',
        userid: userid,
        username: user,
        password: password
    })
    if (typeof check === 'string') {
        req.flash('userid', userid)
        req.flash('user', user)
        req.flash('role', role)
        req.flash('title', 'New User')
        req.flash('method', 'POST')
        req.flash('sendBtnName', 'Add')
        req.flash('errorMessage', check)
        return res.redirect('/telecyclette/admin/user/add')
    }
    console.log('id:', userid, 'username:', user, 'password:', password, 'role:', role, 'Connect to:', streamto)
    try {
        result = await db.createUser(userid, user, password, role, streamto)
    } catch (err) {
        console.error('Errore aggiunta nuovo utente', err)
        req.flash('userid', userid)
        req.flash('user', user)
        req.flash('role', role)
        req.flash('title', 'New User')
        req.flash('method', 'POST')
        req.flash('sendBtnName', 'Add')
        if (err.code === '23505') {
            req.flash('errorMessage', 'User already exists')
            return res.redirect('/telecyclette/admin/user/add')
        }
        if (err.code === '22001') {
            req.flash('errorMessage', 'Data too long')
            return res.redirect('/telecyclette/admin/user/add')
        }
        if (err) {
            console.error('errore inserimento', err)
            console.error('codice errore', err.code)
            req.flash('errorMessage', err.code)
            return res.redirect('/telecyclette/admin/user/add')
        }
    }
    console.log('Risultato inserimento utente', result)
    //resource created successfull
    return res.redirect('/telecyclette/admin/users')
}

//EDIT USER FUNCTIONS

/**
 * Funciton called when pressing the edit button. Used for user editing
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
*/
exports.editUser = async (req, res, next) => {
    console.log('sono nella modifica utente')
    const originalUserid = req.body.originalID.trim()
    const userid = req.body.userid.trim()
    const user = req.body.username.trim()
    const password = req.body.password.trim()
    const role = roles.indexOf(req.body.roleChoice) === -1 ? undefined : req.body.roleChoice
    const streamto = req.body.streamToChoice === 'NULL' ? undefined : req.body.streamToChoice
    //check dei dati dell'utente: lunghezza userid username e password, nessun campo vuoto
    const check = checkCredential({
        action: 'EDIT',
        userid: userid,
        username: user,
        password: password
    })
    if (typeof check === 'string') {
        req.flash('originalID', originalUserid)
        req.flash('userid', userid)
        req.flash('user', user)
        req.flash('role', role)
        req.flash('title', 'Edit User')
        req.flash('method', 'PATCH')
        req.flash('sendBtnName', 'Edit')
        req.flash('errorMessage', check)
        return res.redirect('/telecyclette/admin/user/edit')
    }
    console.log('Original id:', originalUserid, 'id:', userid, 'username:', user, 'password:', password, 'role:', role, 'Connect to:', streamto)
    try {
        result = await db.updateUser(userid, user, password, role, streamto, originalUserid)
    } catch (err) {
        console.error('Errore modifica vecchio utente', err)
        req.flash('originalID', originalUserid)
        req.flash('userid', userid)
        req.flash('user', user)
        req.flash('role', role)
        req.flash('title', 'Edit User')
        req.flash('method', 'PATCH')
        req.flash('sendBtnName', 'Edit')
        if (err.code === '23505') {
            req.flash('errorMessage', 'User already exists')
            return res.redirect('/telecyclette/admin/user/edit')
        }
        if (err.code === '22001') {
            req.flash('errorMessage', 'Data too long')
            return res.redirect('/telecyclette/admin/user/edit')
        }
        if (err) {
            console.error('errore modifica', err)
            console.error('codice errore', err.code)
            req.flash('errorMessage', err.code)
            return res.redirect('/telecyclette/admin/user/edit')
        }
    }
    console.log('Risultato modifica utente', result)
    return res.redirect('/telecyclette/admin/users')
}


//DELETE USER FUNCTIONS
/**
 * Function called when pressing the delete button. Used for user deletion
 * @param {import('express').Request} req 
 * @param {import('express').Response} res 
 * @param {import('express').NextFunction} next 
*/
exports.deleteUser = async (req, res, next) => {
    console.log('sono nell\'eliminazione utente')
    const userid = req.body.userid.trim()
    console.log('inizio cancellazione')
    try {
        result = await db.deleteUser(userid)    
    } catch (err) {
        console.error('Errore cancellazione utente', err)
        console.error('codice errore', err.code)
        req.flash('errorMessage', 'Error when deleting user')
        return res.redirect('/telecyclette/admin/users')
    }
    console.log('risutato cancellazione', result)
    return res.redirect('/telecyclette/admin/users')
}

//module.exports = { checkCredential }
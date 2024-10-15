const pool = require('./db')
const q = require('./queries')

//API QUERIES

/**
 * Query used to return (userID, username and password) when checking user's credential
 * @param {string} username - User's username
 * @returns {Promise<QueryResult<any>>}
 */
function getUsers(username) {
    return pool.query(q.fetchUser, [username])
}
/**
 * Query used to create a new connection
 * @param {string} userid - User's userID
 * @param {string} ipaddress - User's IP address
 * @param {string|number} port - User's port number (can be either a string or a number)
 * @returns {Promise<QueryResult<any>>}
 */
function createConnection(userid, ipaddress, port) {
    return pool.query(q.createConnection, [userid, ipaddress, port])
}
/**
 * Query used to delete an existing connection
 * @param {string} userid - User's userID
 * @returns {Promise<QueryResult<any>>}
 */
function stopConnection(userid) {
    return pool.query(q.deleteConnection, [userid])
}
/**
 * Query used to retreive the connection associated with the requesting user
 * @param {*} userid - User's userID
 * @returns 
 */
function getConnection(userid) {
    return pool.query(q.getConnection, [userid])
}

//WEBPAGE QUERIES

/**
 * Query used to retreive the admins credential in order to let a user login
 * @returns 
 */
function getAdmins() {
    return pool.query(q.logAdmin, ['admin'])
}

/**
 * Query that returns all the users to be desplayed on the main page
 * @returns 
 */
function getAllUsers() {
    return pool.query(q.getUsers)
}

/**
 * Query that returns all the retirement homes for the 'streamto' html element
 * @returns 
 */
function getRetirementHomes() {
    return pool.query(q.getUsernames, ['ret home'])
}

/**
 * Query used to create a new user inside the DB
 * @param {*} userid - User's userid
 * @param {*} user - User's username
 * @param {*} password - User's password
 * @param {*} role - User's role 
 * @param {*} streamto - User's associated retirement home
 * @returns 
 */
function createUser(userid, user, password, role, streamto) {
    return pool.query(q.addUser, [userid, user, password, role, streamto])
}

/**
 * Query used to update user's information
 * @param {*} userid - User's userid
 * @param {*} user - User's username
 * @param {*} password - User's password
 * @param {*} role - User's role 
 * @param {*} streamto - User's associated retirement home
 * @param {*} originalUserid - User's original userid needed to know which original user to modify
 * @returns 
 */
function updateUser(userid, user, password, role, streamto, originalUserid) {
    return pool.query(q.editUser, [userid, user, password, role, streamto, originalUserid])
}

/**
 * Query used to delete the user pointed
 * @param {*} userid - User's userid to delete from the DB
 * @returns 
 */
function deleteUser(userid) {
    return pool.query(q.deleteUser, [userid])
}

module.exports = {
    getUsers,
    createConnection,
    stopConnection,
    getConnection,
    getAdmins,
    getAllUsers,
    getRetirementHomes,
    createUser,
    updateUser,
    deleteUser
}   
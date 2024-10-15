const express = require('express')

const controller = require('../controller/adminContr')
const { auth } = require('../middleware/isAuth')

const router = express.Router()

//return the login page
router.get('/', controller.getLoginPage)

//route where the credential are checked
router.post('/login', controller.postLogin)

//return the main page with the list of users
router.get('/users', auth, controller.getUsersPage)

//return the page to add a user
router.get('/user/:action', auth, controller.getAddPage)

router.use('/user', (req, res, next) => {
    console.log('middleware intermedio per la gestione delle richieste')
    const originalMethod = req.method
    console.log('Original method', originalMethod)
    const newMethod = req.query._method
    if (newMethod === 'PATCH' || newMethod === 'DELETE') {
        req.method = newMethod
        console.log('New method', newMethod)
        next()
    }
    else {
        next()
    }
})

//route to add new user to the DB
router.post('/user', auth, controller.addUser)

//route to edit user
router.patch('/user', auth, controller.editUser)

//route to delete user
router.delete('/user', auth, controller.deleteUser)

module.exports = router
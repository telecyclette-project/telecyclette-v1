const {checkCredential} = require('../controller/adminContr.js')
const assert = require('assert')
const expect = require('chai').expect
const sinon = require('sinon')

describe('checks for credential validation', () => {
    it('complete data', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            username: 'asdf',
            password:'asdf'
        }
        const r = checkCredential(user)
        assert.equal(r, true)
    })
    it('complete data; userid too long', function() {
        const user = {
            action: 'ADD',
            userid: '123456789012345678901234567890123456789012345678901234567890',
            username: 'asdf',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('UserID too long, insert max 50 chars')
    })
    it('complete data; username too long', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            username: '123456789012345678901234567890123456789012345678901234567890',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Username too long, insert max 50 chars')
    })
    it('complete data; password too long', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            username: 'asdf',
            password:'123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Password too long, insert max 128 chars')
    })
    it('incomplete data: no userid', function() {
        const user = {
            action: 'ADD',
            username: 'asdf',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
    it('incomplete data: empty userid', function() {
        const user = {
            action: 'ADD',
            userid: '',
            username: 'asdf',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
    it('incomplete data: no username', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
    it('incomplete data: empty username', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            username: '',
            password:'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
    it('incomplete data: no password', function() {
        const user = {
            action: 'ADD',
            userid: 'asdf',
            username: 'asdf'
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
    it('incomplete data: empty password', function() {
        const user = {
            action: 'ADD',
            userid: '',
            username: 'asdf',
            password:''
        }
        const r = checkCredential(user)
        expect(r).to.be.a('string')
        expect(r).to.equal('Missing data')
    })
})

/* describe('sql injection', function() {
    it()
}) */
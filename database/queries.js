//endpoint /api

//apiContr, userCheck
exports.fetchUser = 'SELECT * FROM "User" WHERE username = $1'

//POST /connection
exports.createConnection = 'INSERT INTO "Connection" VALUES ($1, $2, $3)'

//DELETE /connection
exports.deleteConnection = 'DELETE FROM "Connection" WHERE userid = $1'

//GET /connections
exports.getConnection = 'SELECT "User".streamto, ipaddress, port FROM "User" LEFT JOIN "Connection" ON "User".streamto = "Connection".userid WHERE "User".streamto IS NOT NULL AND "User".userid = $1'


//endpoint /admin

//creation of session table
exports.createTable = `CREATE TABLE "session" (
    "sid" varchar NOT NULL COLLATE "default",
    "sess" json NOT NULL,
    "expire" timestamp(6) NOT NULL
  )
  WITH (OIDS=FALSE);`

exports.alterTable = 'ALTER TABLE "session" ADD CONSTRAINT "session_pkey" PRIMARY KEY ("sid") NOT DEFERRABLE INITIALLY IMMEDIATE;'

exports.createIndex = 'CREATE INDEX "IDX_session_expire" ON "session" ("expire");'

//POST /login
exports.logAdmin = 'SELECT username, password FROM "User" WHERE role = $1'

//GET /users
exports.getUsers = 'SELECT userid, username, role, streamto FROM "User"'

//POST /user
exports.addUser = 'INSERT INTO "User" VALUES ($1, $2, $3, $4, $5)'

//PATCH /user
exports.editUser = 'UPDATE "User" SET userid = $1, username = $2, password = $3, role = $4, streamto = $5 WHERE userid = $6'

//return all usernames to insert into the streamto column
exports.getUsernames = 'SELECT userid, username FROM "User" WHERE role = $1'

//DELETE /user
exports.deleteUser = 'DELETE FROM "User" WHERE userid = $1'
// The official entrypoint runs this only during fresh-volume initialization.
const password = process.env.CLEARSHELF_DB_APP_PASSWORD
const rootPassword = process.env.MONGO_INITDB_ROOT_PASSWORD

// Restrict credentials to URI-safe random hex; never include them in errors.
if (!/^[a-f0-9]{64}$/.test(password ?? '') ||
    !/^[a-f0-9]{64}$/.test(rootPassword ?? '') ||
    password === rootPassword) {
  throw new Error('Mongo bootstrap requires two distinct 64-character lowercase hex passwords')
}

db.getSiblingDB('clearshelf').createUser({
  user: 'clearshelf_app',
  pwd: password,
  roles: [{ role: 'readWrite', db: 'clearshelf' }],
})

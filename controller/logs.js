const fs = require("fs");
const path = require("path");

const uploads_path = path.join(__dirname, "..", process.env.UPLOADS_PATH);
const old_session_files_path = path.join(
    __dirname,
    "..",
    process.env.UPLOADS_PATH,
    "old-session-files"
);

if (!fs.existsSync(uploads_path)) fs.mkdirSync(uploads_path);
if (!fs.existsSync(old_session_files_path))
    fs.mkdirSync(old_session_files_path);

/**
 * Middleware used for handle the file after it has been saved/declined by multer
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {import('express').NextFunction} next
 */
exports.handle_file = async (req, res, next) => {
    if (req.file) {
        console.log("File uploaded correctly", req.file.filename);
        return res.status(201).json({
            message: "File correctly uploaded",
        });
    } else if (req.errorMessageFileHandling) {
        return res.status(400).json({
            error: req.errorMessageFileHandling,
        });
    }
    return res.status(500).json({
        error: "Server error",
    });
};

/**
 * Middleware used for serve the file to the VR Client
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {import('express').NextFunction} next
 */
exports.serve_file = async (req, res, next) => {
    const filename = req.params.filename;
    if (!filename) return res.status(400).json({ error: "filename missing" });

    const includeDownloaded = req.query.includeDownloaded === "true";

    let filePath = path.join(uploads_path, filename);
    if (!fs.existsSync(filePath)) {
        if (!includeDownloaded)
            return res.status(404).json({ error: "File not found" });
        filePath = path.join(old_session_files_path, filename);
        if (!fs.existsSync(filePath))
            return res.status(404).json({ error: "File not found" });
    }

    res.download(filePath, function (err) {
        if (err) {
            console.error("Something went wrong with the dowload");
            return;
        }

        console.log("File served correctly", filename);
        const newPath = filePath.replace(
            `/${filename}`,
            `/old-session-files/${filename}`
        );

        fs.rename(filePath, newPath, (err) => {
            if (err)
                console.log(
                    "Error while moving the fetched files inside the new folder",
                    err
                );
        });
    });
};

/**
 * Middleware used to get a list of all the files for a given session ID
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {import('express').NextFunction} next
 */
exports.search_files = async (req, res, next) => {
    const sessionID = req.params.sessionID;
    if (!sessionID) return res.status(400).json({ error: "session missing" });

    console.log("Searching files for session", sessionID);

    const includeDownloaded = req.query.includeDownloaded === "true";

    let filenames = fs
        .readdirSync(uploads_path)
        .filter((filename) => filename.startsWith(sessionID))
        .map((filename) => filename);

    if (includeDownloaded) {
        filenames = filenames.concat(
            fs
                .readdirSync(old_session_files_path)
                .filter((filename) => filename.startsWith(sessionID))
                .map((filename) => filename)
        );
    }

    return res.status(200).json(filenames);
};

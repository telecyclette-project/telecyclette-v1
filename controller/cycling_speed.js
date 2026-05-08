const fs = require("fs");

const configFile = process.env.CYCLING_SPEED_CONFIG_PATH;

default_config = {
    speed_queue_length: 20.0,
    feedback_interval: 10.0,
    feedback_delay: 30.0,
    stop_below: 20.0,
    change_factor: 0.2,
    exlude_speed_outliers: false,
};

/**
 * Returns the configuration file for the params that should be used to establish the WebRTC connection
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {import('express').NextFunction} next
 */
exports.get_config = async (req, res, next) => {
    if (fs.existsSync(configFile)) {
        try {
            var config = JSON.parse(fs.readFileSync(configFile));
        } catch (error) {
            config = default_config;
        }
    } else config = default_config;

    return res.status(200).json(config);
};

/**
 * Save the configuration file for the params that should be used to establish the WebRTC connection
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {import('express').NextFunction} next
 */
exports.save_config = async (req, res, next) => {
    let {
        speed_queue_length,
        feedback_delay,
        feedback_interval,
        stop_below,
        change_factor,
        exlude_speed_outliers,
    } = req.body;

    const parsedConfig = {
        speed_queue_length: parseFloat(speed_queue_length),
        feedback_delay: parseFloat(feedback_delay),
        feedback_interval: parseFloat(feedback_interval),
        stop_below: parseFloat(stop_below),
        change_factor: parseFloat(change_factor),
        exlude_speed_outliers: exlude_speed_outliers === "true",
    };

    let config = fs.existsSync(configFile)
        ? JSON.parse(fs.readFileSync(configFile))
        : { ...default_config };

    Object.keys(parsedConfig).forEach((key) => {
        if (parsedConfig[key] !== undefined && parsedConfig[key] !== null) {
            config[key] = parsedConfig[key];
        }
    });

    if (!isConfigurationValid(config)) {
        console.error("Invalid cycling speed configuration:", config);
        return res
            .status(400)
            .json({ error: "Invalid cycling speed configuration" });
    }

    console.log("Saving cycling speed configuration:", config);

    fs.writeFileSync(configFile, JSON.stringify(config, null, 2));

    return res.status(200).send();
};

function isConfigurationValid(config) {
    return (
        config.speed_queue_length >= 0 &&
        config.feedback_delay >= 0 &&
        config.feedback_interval > 0 &&
        config.stop_below > 0 &&
        config.change_factor >= 0 &&
        config.change_factor <= 1 &&
        config.exlude_speed_outliers !== undefined
    );
}

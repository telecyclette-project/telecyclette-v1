const fs = require("fs");

const configFile = process.env.CONNECTION_CONFIG_PATH;

supported_resolutions = ["2K", "4K"];
supported_codecs = ["H264", "VP8", "VP9", "AV1"];
default_config = {
    default_target_bitrate_mbps: 15,
    target_bitrate_min_mbps: 5,
    target_bitrate_max_mbps: 40,
    target_resolution: "2K",
    preferred_codec: "H264",
    target_fps: 24,
    fps_queue_length: 10,
    adjust_interval: 5,
    adjuments_delay: 30,
    fps_super_low: 10,
    fps_low: 15,
    fps_high: 20,
    reduce_drastic_factor: 0.5,
    reduce_moderate_factor: 0.8,
    increase_moderate_factor: 1.2,
    exclude_fps_outliers: false,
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
        default_target_bitrate_mbps,
        target_bitrate_min_mbps,
        target_bitrate_max_mbps,
        target_resolution,
        target_fps,
        preferred_codec,
        fps_queue_length,
        adjust_interval,
        adjustments_delay,
        fps_super_low,
        fps_low,
        fps_high,
        reduce_drastic_factor,
        reduce_moderate_factor,
        increase_moderate_factor,
        exclude_fps_outliers,
    } = req.body;

    const parsedConfig = {
        default_target_bitrate_mbps: parseFloat(default_target_bitrate_mbps),
        target_bitrate_min_mbps: parseFloat(target_bitrate_min_mbps),
        target_bitrate_max_mbps: parseFloat(target_bitrate_max_mbps),
        target_resolution,
        preferred_codec,
        target_fps: parseFloat(target_fps),
        fps_queue_length: parseFloat(fps_queue_length),
        adjust_interval: parseFloat(adjust_interval),
        adjustments_delay: parseFloat(adjustments_delay),
        fps_super_low: parseFloat(fps_super_low),
        fps_low: parseFloat(fps_low),
        fps_high: parseFloat(fps_high),
        reduce_drastic_factor: parseFloat(reduce_drastic_factor),
        reduce_moderate_factor: parseFloat(reduce_moderate_factor),
        increase_moderate_factor: parseFloat(increase_moderate_factor),
        exclude_fps_outliers: exclude_fps_outliers === "true",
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
        console.error("Invalid connection configuration:", config);
        return res
            .status(400)
            .json({ error: "Invalid connection configuration" });
    }

    console.log("Saving connection configuration:", config);

    fs.writeFileSync(configFile, JSON.stringify(config, null, 2));

    return res.status(200).send();
};

function isConfigurationValid(config) {
    return (
        config.default_target_bitrate_mbps >= 0 &&
        supported_resolutions.includes(config.target_resolution) &&
        supported_codecs.includes(config.preferred_codec) &&
        config.target_fps > 0 &&
        config.fps_queue_length > 0 &&
        config.adjust_interval > 0 &&
        config.adjustments_delay >= 0 &&
        config.fps_super_low > 0 &&
        config.fps_super_low <= config.fps_low &&
        config.fps_low <= config.fps_high &&
        config.fps_high <= config.target_fps &&
        config.target_bitrate_min_mbps >= 0 &&
        config.target_bitrate_max_mbps >= config.target_bitrate_min_mbps &&
        config.reduce_drastic_factor >= 0 &&
        config.reduce_drastic_factor <= config.reduce_moderate_factor &&
        config.reduce_moderate_factor <= 1 &&
        config.increase_moderate_factor >= 1 &&
        config.exclude_fps_outliers !== undefined
    );
}

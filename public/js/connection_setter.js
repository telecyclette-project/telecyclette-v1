let BASE_URL = "";
let API_ENDPOINT = "";
const config_url = () => BASE_URL + API_ENDPOINT + "/connection/config";

window.onload = function () {
    defaultTargetBitrateField = document.getElementById(
        "defaultTargetBitrateMbps"
    );
    targetResolutionField = document.getElementById("targetResolution");
    targetFpsField = document.getElementById("targetFps");
    preferredCodecField = document.getElementById("preferredCodec");
    fpsQueueLengthField = document.getElementById("fpsQueueLength");
    adjustIntervalField = document.getElementById("adjustInterval");
    adjustmentsDelayField = document.getElementById("adjustmentsDelay");
    fpsSuperLowField = document.getElementById("fpsSuperLow");
    fpsLowField = document.getElementById("fpsLow");
    fpsHighField = document.getElementById("fpsHigh");
    targetBitrateMinField = document.getElementById("targetBitrateMinMbps");
    targetBitrateMaxField = document.getElementById("targetBitrateMaxMbps");
    reduceDrasticField = document.getElementById("reduceDrasticFactor");
    reduceModerateField = document.getElementById("reduceModerateFactor");
    increaseModerateField = document.getElementById("increaseModerateFactor");
    excludeFpsOutliersField = document.getElementById("excludeFpsOutliers");

    errorField = document.getElementById("message");

    const client_url = document.getElementById("CLIENT_URL");
    BASE_URL = client_url.textContent;

    const api_endpoint = document.getElementById("API_ENDPOINT");
    API_ENDPOINT = api_endpoint.textContent;

    download_connection_configuration();
};

async function download_connection_configuration() {
    const response = await fetch(config_url(), {
        method: "GET",
    });

    if (!response.ok) {
        showMessage("Errore nel download della configurazione");
        return;
    }

    const config = await response.json();

    console.log("Downloaded configuration: ", config);

    defaultTargetBitrateField.value = config.default_target_bitrate_mbps;
    targetResolutionField.value = config.target_resolution;
    targetFpsField.value = config.target_fps;
    preferredCodecField.value = config.preferred_codec;
    fpsQueueLengthField.value = config.fps_queue_length;
    adjustIntervalField.value = config.adjust_interval;
    adjustmentsDelayField.value = config.adjustments_delay;
    fpsSuperLowField.value = config.fps_super_low;
    fpsLowField.value = config.fps_low;
    fpsHighField.value = config.fps_high;
    targetBitrateMinField.value = config.target_bitrate_min_mbps;
    targetBitrateMaxField.value = config.target_bitrate_max_mbps;
    reduceDrasticField.value = config.reduce_drastic_factor;
    reduceModerateField.value = config.reduce_moderate_factor;
    increaseModerateField.value = config.increase_moderate_factor;
    excludeFpsOutliersField.value = config.exclude_fps_outliers;
}

async function update_connection_configuration() {
    let config = {
        default_target_bitrate_mbps: defaultTargetBitrateField.value,
        target_resolution: targetResolutionField.value,
        target_fps: targetFpsField.value,
        preferred_codec: preferredCodecField.value,
        fps_queue_length: fpsQueueLengthField.value,
        adjust_interval: adjustIntervalField.value,
        adjustments_delay: adjustmentsDelayField.value,
        fps_super_low: fpsSuperLowField.value,
        fps_low: fpsLowField.value,
        fps_high: fpsHighField.value,
        target_bitrate_min_mbps: targetBitrateMinField.value,
        target_bitrate_max_mbps: targetBitrateMaxField.value,
        reduce_drastic_factor: reduceDrasticField.value,
        reduce_moderate_factor: reduceModerateField.value,
        increase_moderate_factor: increaseModerateField.value,
        exclude_fps_outliers: excludeFpsOutliersField.value,
    };

    console.log("Configuration: ", config);

    config = validate_configuration(config);
    if (config === null) return;

    const response = await fetch(config_url(), {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
        },
        body: JSON.stringify(config),
    });

    if (!response.ok) {
        showMessage("Errore nell'aggiornamento della configurazione");
        return;
    }

    showMessage("Configurazione aggiornata");
}

function validate_configuration(config) {
    if (
        !config.default_target_bitrate_mbps ||
        isNaN(config.default_target_bitrate_mbps)
    ) {
        showMessage("Inserire un bitrate target di default");
        return null;
    } else
        config.default_target_bitrate_mbps = parseFloat(
            config.default_target_bitrate_mbps
        );

    if (!config.target_resolution) {
        showMessage("Inserire una risoluzione target");
        return null;
    }

    if (!config.target_fps || isNaN(config.target_fps)) {
        showMessage("Inserire un frame rate target");
        return null;
    } else config.target_fps = parseFloat(config.target_fps);

    if (!config.preferred_codec) {
        showMessage("Inserire un coded preferito");
        return null;
    }

    if (!config.fps_queue_length || isNaN(config.fps_queue_length)) {
        showMessage("Inserire la lunghezza della coda degli FPS");
        return null;
    } else config.fps_queue_length = parseFloat(config.fps_queue_length);

    if (!config.adjust_interval || isNaN(config.adjust_interval)) {
        showMessage("Inserire l'intervallo di aggiustamento");
        return null;
    } else config.adjust_interval = parseFloat(config.adjust_interval);

    if (!config.adjustments_delay || isNaN(config.adjustments_delay)) {
        showMessage("Inserire un ritardo di aggiustamento");
        return null;
    } else config.adjustments_delay = parseFloat(config.adjustments_delay);

    if (!config.fps_super_low || isNaN(config.fps_super_low)) {
        showMessage("Inserire gli FPS SUPER LOW");
        return null;
    } else config.fps_super_low = parseFloat(config.fps_super_low);

    if (!config.fps_low || isNaN(config.fps_low)) {
        showMessage("Inserire gli FPS LOW");
        return null;
    } else config.fps_low = parseFloat(config.fps_low);

    if (!config.fps_high || isNaN(config.fps_high)) {
        showMessage("Inserire gli FPS HIGH");
        return null;
    } else config.fps_high = parseFloat(config.fps_high);

    if (
        !config.target_bitrate_min_mbps ||
        isNaN(config.target_bitrate_min_mbps)
    ) {
        showMessage("Inserire il bitrate minimo");
        return null;
    } else
        config.target_bitrate_min_mbps = parseFloat(
            config.target_bitrate_min_mbps
        );

    if (
        !config.target_bitrate_max_mbps ||
        isNaN(config.target_bitrate_max_mbps)
    ) {
        showMessage("Inserire il target_bitrate_max");
        return null;
    } else
        config.target_bitrate_max_mbps = parseFloat(
            config.target_bitrate_max_mbps
        );

    if (!config.reduce_drastic_factor || isNaN(config.reduce_drastic_factor)) {
        showMessage("Inserire il fattore di riduzione drastica");
        return null;
    } else
        config.reduce_drastic_factor = parseFloat(config.reduce_drastic_factor);

    if (
        !config.reduce_moderate_factor ||
        isNaN(config.reduce_moderate_factor)
    ) {
        showMessage("Inserire il fattore di riduzione moderata");
        return null;
    } else
        config.reduce_moderate_factor = parseFloat(
            config.reduce_moderate_factor
        );

    if (
        !config.increase_moderate_factor ||
        isNaN(config.increase_moderate_factor)
    ) {
        showMessage("Inserire il fattore di aumento moderato");
        return null;
    } else
        config.increase_moderate_factor = parseFloat(
            config.increase_moderate_factor
        );

    if (config.default_target_bitrate_mbps <= 0) {
        showMessage("Il bitrate target deve essere maggiore di 0");
        return null;
    }

    if (config.target_fps <= 0) {
        showMessage("Gli FPS target devono essere maggiori di 0");
        return null;
    }

    if (config.fps_queue_length <= 0) {
        showMessage(
            "La lunghezza della coda degli FPS deve essere maggiore di 0"
        );
        return null;
    }

    if (config.adjust_interval < 0) {
        showMessage("L'intervallo di aggiustamento deve essere maggiore o uguale a 0");
        return null;
    }

    if (config.adjustments_delay <= 0) {
        showMessage("Il ritardo di aggiustamento deve essere maggiore di 0");
        return null;
    }

    if (config.fps_super_low <= 0) {
        showMessage("FPS SUPER LOW deve essere maggiore di 0");
        return null;
    }

    if (config.fps_super_low > config.fps_low) {
        showMessage("FPS SUPER LOW deve essere minore di FPS LOW");
        return null;
    }

    if (config.fps_low > config.fps_high) {
        showMessage("FPS LOW deve essere minore di FPS HIGH");
        return null;
    }

    if (config.fps_high > config.target_fps) {
        showMessage("FPS HIGH deve essere minore di FPS TARGET");
        return null;
    }

    if (config.target_bitrate_min_mbps <= 0) {
        showMessage("Il bitrate minimo deve essere maggiore di 0");
        return null;
    }

    if (config.target_bitrate_max_mbps <= 0) {
        showMessage("Il bitrate massimo deve essere maggiore di 0");
        return null;
    }

    if (config.target_bitrate_min_mbps > config.target_bitrate_max_mbps) {
        showMessage("Il bitrate minimo deve essere minore del bitrate massimo");
        return null;
    }

    if (
        config.reduce_drastic_factor <= 0 ||
        config.reduce_drastic_factor > config.reduce_moderate_factor
    ) {
        showMessage(
            "Il fattore di riduzione drastica deve essere compreso tra 0 e il fattore di riduzione moderata"
        );
        return null;
    }

    if (config.reduce_moderate_factor > 1) {
        showMessage(
            "Il fattore di riduzione moderata deve essere compreso tra 0 e 1"
        );
        return null;
    }

    if (config.increase_moderate_factor < 1) {
        showMessage("Il fattore di aumento moderato deve essere maggiore di 1");
        return null;
    }

    return config;
}

function showMessage(msg) {
    errorField.textContent = msg;
}

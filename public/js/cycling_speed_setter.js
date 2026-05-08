let BASE_URL = "";
let API_ENDPOINT = "";
const config_url = () => BASE_URL + API_ENDPOINT + "/cycling-speed/config";

window.onload = function () {
    speedQueueLengthField = document.getElementById("speedQueueLength");
    feedbackField = document.getElementById("feedback");
    feedbackDelayField = document.getElementById("feedbackDelay");
    stopBelowField = document.getElementById("stopBelow");
    changeFactorField = document.getElementById("changeFactor");
    excludeSpeedOutliersField = document.getElementById("excludeSpeedOutliers");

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

    speedQueueLengthField.value = config.speed_queue_length;
    feedbackField.value = config.feedback_interval;
    feedbackDelayField.value = config.feedback_delay;
    stopBelowField.value = config.stop_below;
    changeFactorField.value = config.change_factor;
    excludeSpeedOutliersField.value = config.exlude_speed_outliers;
}

async function update_connection_configuration() {
    let config = {
        speed_queue_length: speedQueueLengthField.value,
        feedback_interval: feedbackField.value,
        feedback_delay: feedbackDelayField.value,
        stop_below: stopBelowField.value,
        change_factor: changeFactorField.value,
        exlude_speed_outliers: excludeSpeedOutliersField.value,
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
    if (!config.speed_queue_length || isNaN(config.speed_queue_length)) {
        showMessage("Inserire la lunghezza della coda delle velocità");
        return null;
    } else config.speed_queue_length = parseFloat(config.speed_queue_length);

    if (!config.feedback_interval || isNaN(config.feedback_interval)) {
        showMessage("Inserire l'intervallo tra feedback successive");
        return null;
    } else config.feedback_interval = parseFloat(config.feedback_interval);

    if (!config.feedback_delay || isNaN(config.feedback_delay)) {
        showMessage("Inserire il ritardo nel prime feedback");
        return null;
    } else config.feedback_delay = parseFloat(config.feedback_delay);

    if (!config.stop_below || isNaN(config.stop_below)) {
        showMessage("Inserire STOP BELOW");
        return null;
    } else config.stop_below = parseFloat(config.stop_below);

    if (!config.change_factor || isNaN(config.change_factor)) {
        showMessage("Inserire CHANGE FACTOR");
        return null;
    } else config.change_factor = parseFloat(config.change_factor);

    if (config.speed_queue_length <= 0) {
        showMessage(
            "La lunghezza della coda delle velocità deve essere maggiore di 0"
        );
        return null;
    }

    if (config.feedback_interval <= 0) {
        showMessage(
            "L'intervallo tra feedback successive deve essere maggiore di 0"
        );
        return null;
    }

    if (config.feedback_delay < 0) {
        showMessage("Il ritardo del primo feedback deve essere maggiore o uguale a 0");
        return null;
    }

    if (config.stop_below <= 0) {
        showMessage("STOP BELOW deve essere maggiore di 0");
        return null;
    }

    if (config.change_factor <= 0) {
        showMessage("CHANGE FACTOR deve essere maggiore di 0");
        return null;
    }

    return config;
}

function showMessage(msg) {
    errorField.textContent = msg;
}

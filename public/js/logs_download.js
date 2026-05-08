let BASE_URL = "";
let API_ENDPOINT = "";
const search_url = () => BASE_URL + API_ENDPOINT + "/session-data/search/";
const download_url = () => BASE_URL + API_ENDPOINT + "/session-data/";

window.onload = function () {
    inputField = document.getElementById("sessionID");
    errorField = document.getElementById("message");

    const client_url = document.getElementById("CLIENT_URL");
    BASE_URL = client_url.textContent;

    const api_endpoint = document.getElementById("API_ENDPOINT");
    API_ENDPOINT = api_endpoint.textContent;
};

async function download_logs() {
    const sessionID = inputField.value;
    if (!sessionID) {
        showMessage("Inserire un ID di sessione");
        return;
    }

    const url = search_url() + sessionID;

    const response = await fetch(url + "?includeDownloaded=true");

    if (!response.ok) {
        showMessage("Errore nel download dei file");
        return;
    }

    const filenames = await response.json();

    if (filenames.length === 0) {
        showMessage("Nessun file trovato");
        return;
    }

    await Promise.all(filenames.map((filename) => download_file(filename)));
    showMessage("Download completato");
}

async function download_file(filename) {
    const url = download_url() + filename + "?includeDownloaded=true";

    const response = await fetch(url);

    if (!response.ok) {
        showMessage("Errore nel download dei file");
        return;
    }

    const blob = await response.blob();

    const a = document.createElement("a");
    a.href = window.URL.createObjectURL(blob);
    a.download = filename;
    a.click();
}

function showMessage(msg) {
    errorField.textContent = msg;
}

using UnityEngine;
using UnityEngine.UI;
using Uduino;

/**
 * @file FanManager.cs
 * @brief Gestisce la velocità di una ventola basandosi su input esterni da un script Matlab.
 *
 * Questo script si interfaccia con una scheda Arduino tramite Uduino per controllare la velocità
 * di una ventola. La velocità viene regolata in base a un input esterno e ha una serie di controlli
 * per garantire che i valori rimangano nei limiti accettabili.
 */
public class FanManager : MonoBehaviour
{
    [SerializeField]
    private int moltiplicatore = 1; ///< Moltiplicatore per amplificare l'effetto della pedalata sulla velocità della ventola.

    /**
     * @brief Si registra agli eventi di dati ricevuti da Arduino all'inizio dell'esecuzione.
     *
     * Inizializza l'ascolto degli eventi di ricezione dei dati da una scheda Arduino configurata
     * per inviare aggiornamenti sulla velocità di pedalata.
     */
    void Start()
    {
        // Registrazione all'evento OnDataReceived di UduinoManager.
        UduinoManager.Instance.OnDataReceived += DataReceived;
    }

    /**
     * @brief Funzione chiamata alla ricezione dei dati da Arduino.
     *
     * Implementa la logica necessaria per gestire i dati ricevuti. Attualmente è un placeholder,
     * pronto per essere esteso con logica specifica.
     *
     * @param data I dati ricevuti come stringa.
     * @param board Il dispositivo Uduino da cui provengono i dati.
     */
    void DataReceived(string data, UduinoDevice board)
    {
        // Logica per elaborare i dati ricevuti da Arduino.
    }

    /**
     * @brief Regola la velocità della ventola in base al valore di cadenza fornito.
     *
     * Questo metodo calcola un valore proporzionale di velocità della ventola basato sulla cadenza,
     * applicando un moltiplicatore e limitando il valore finale entro un range accettabile.
     * Comunica il valore calcolato ad Arduino.
     *
     * @param fanSpeed La velocità di pedalata ricevuta da uno script Matlab esterno.
     */
    public void fanSpeedCadence(float fanSpeed)
    {
        // Correzione del moltiplicatore se minore di 1.
        if (moltiplicatore < 1)
            moltiplicatore = 1;

        float speedProp = (fanSpeed * 255 * moltiplicatore) / 240; // Calcolo della proporzione della velocità

        // Limitazione della velocità proporzionale entro i limiti accettabili.
        if (speedProp > 255)
            speedProp = 255;
        else if (speedProp < 0)
            speedProp = 0;

        UduinoManager.Instance.sendCommand("a 15 " + speedProp.ToString()); // Invio del comando a Arduino
    }


    /**
     * @brief Funzione chiamata alla chiusura dell'applicazione.
     *
     * Questa funzione viene invocata quando l'applicazione sta per chiudersi. Resetta la velocità
     * della ventola a 0 inviando un comando ad Arduino.
     */
    public void OnApplicationQuit()
    {
        float speedProp = 0;

        UduinoManager.Instance.sendCommand("a 15 " + speedProp.ToString());
        //UduinoManager.Instance.sendCommand("a 15 " + fanSpeedCadence(0));
    }
}

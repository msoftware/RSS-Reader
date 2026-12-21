package de.example.reader.ai;

/** Basis-URL, Schlüssel (kann leer sein) und Header für einen OpenAI-kompatiblen Endpunkt. */
public record AiEndpoint(String baseUrl, String apiKey, String referer, String appTitle, int timeoutSeconds) {

    @Override
    public String toString() {
        // Der Schlüssel erscheint nie in Logs
        return "AiEndpoint[" + baseUrl + "]";
    }
}

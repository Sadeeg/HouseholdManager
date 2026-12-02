package de.householdmanager.domain.model;

/**
 * Fachfehler: Die Rezeptquelle ist nicht lesbar.
 *
 * <p>Ein technischer Ausfall der Quelle — nicht erreichbar oder nicht als
 * Text lesbar. Die Meldung bleibt allgemein: Quelltext und Adresse des
 * Zutats erscheinen nie in der Antwort (AC7). Es wird kein Rezept
 * gespeichert.
 */
public class RecipeImportFailedException extends RuntimeException {

    public RecipeImportFailedException(String message) {
        super(message);
    }

    public RecipeImportFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}

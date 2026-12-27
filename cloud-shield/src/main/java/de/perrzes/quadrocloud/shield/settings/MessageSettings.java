package de.perrzes.quadrocloud.shield.settings;

public record MessageSettings(
        String invalidName,
        String blockedName,
        String tooManyLogins,
        String tooManyNames,
        String wrongAddress,
        String verify,
        String verifyTooFast,
        String busy,
        String starting) {

    public static MessageSettings defaults() {
        return new MessageSettings(
                "Ungültiger Benutzername.",
                "Dieser Benutzername ist hier gesperrt.",
                "Zu viele Anmeldungen. Bitte warte eine Minute.",
                "Zu viele verschiedene Konten von deiner Adresse. Bitte warte ein paar Minuten.",
                "Bitte verbinde dich über die offizielle Serveradresse.",
                "Schutzmodus aktiv: Bitte verbinde dich erneut.",
                "Zu schnell. Bitte warte kurz und verbinde dich erneut.",
                "Gerade ist viel los. Bitte versuche es gleich erneut.",
                "Der Server startet gerade. Bitte versuche es gleich erneut.");
    }
}

package app.nova.automation

/**
 * Lädt die mitgelieferten Beispielautomationen (Lastenheft Abschnitt 07) aus den Ressourcen.
 * Dienen im Editor als Vorlagen und in Tests als Prüffälle.
 */
object AutomationTemplates {

    private const val RESOURCE = "/automations/templates.json"

    fun load(): List<Automation> {
        val stream = AutomationTemplates::class.java.getResourceAsStream(RESOURCE)
            ?: error("Vorlagen nicht gefunden: $RESOURCE")
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return AutomationCodec.parseList(text)
    }
}

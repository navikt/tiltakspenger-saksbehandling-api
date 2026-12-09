package no.nav.tiltakspenger.saksbehandling.klage.domene.brev

import no.nav.tiltakspenger.libs.common.Loggmaskert
import no.nav.tiltakspenger.libs.common.NonBlankString

/** Maskerer [tittel] og [tekst] i [toString] fordi fritekst i klagebrev kan inneholde personopplysninger. */
data class TittelOgTekst(
    val tittel: NonBlankString,
    val tekst: NonBlankString,
) : Loggmaskert {
    companion object {
        operator fun invoke(tittel: String, tekst: String) = TittelOgTekst(
            tittel = NonBlankString.create(tittel),
            tekst = NonBlankString.create(tekst),
        )
    }

    /**
     * Skjuler sensitive data i loggmeldinger.
     */
    override fun toString(): String {
        return "TittelOgTekst(tittel='*****', tekst='*****')"
    }
}

package no.nav.tiltakspenger.saksbehandling.klage.domene.brev

import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning

/** Maskerer [tittel] og [tekst] i [toString] fordi fritekst i klagebrev kan inneholde personopplysninger. */
data class TittelOgTekst(
    val tittel: NonBlankString,
    val tekst: NonBlankString,
) : Personopplysning {
    companion object {
        operator fun invoke(tittel: String, tekst: String) = TittelOgTekst(
            tittel = NonBlankString.create(tittel),
            tekst = NonBlankString.create(tekst),
        )
    }

    override fun begrunnelse(): String =
        "Fritekst i tittel og brødtekst til klagebrev kan inneholde personopplysninger om bruker."

    /**
     * Skjuler sensitive data i loggmeldinger.
     */
    override fun toString(): String {
        return "TittelOgTekst(tittel='*****', tekst='*****')"
    }
}

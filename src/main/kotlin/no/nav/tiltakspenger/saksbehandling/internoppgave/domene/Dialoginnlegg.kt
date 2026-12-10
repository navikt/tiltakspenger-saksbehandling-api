package no.nav.tiltakspenger.saksbehandling.internoppgave.domene

import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning
import java.time.LocalDateTime

/**
 * Ett innlegg i den løpende dialogen om en oppgave.
 * Alle saksbehandlere kan skrive innlegg, også de som ikke er tildelt oppgaven.
 * Maskerer [tekst] i [toString] fordi fritekst fra saksbehandler kan inneholde personopplysninger.
 */
data class Dialoginnlegg(
    val saksbehandler: String,
    val tidspunkt: LocalDateTime,
    val tekst: NonBlankString,
) : Personopplysning {
    init {
        require(saksbehandler.isNotBlank()) { "Saksbehandler kan ikke være blank" }
    }

    override fun begrunnelse(): String =
        "Dialoginnlegg i fritekst fra saksbehandler kan inneholde personopplysninger om bruker."

    override fun toString(): String = "Dialoginnlegg(saksbehandler=$saksbehandler, tidspunkt=$tidspunkt, tekst=*****)"
}

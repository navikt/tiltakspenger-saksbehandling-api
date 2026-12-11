package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.request

import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning
import java.time.LocalDate

class UngSakHentVedtakJsonRequest(
    val ident: String,
    val fom: LocalDate,
    val tom: LocalDate,
) : Personopplysning {
    override fun begrunnelse(): String =
        "Inneholder fødselsnummer og oppslagsperiode som sendes til ung-sak for å hente vedtak om aktivitetspenger og ungdomsprogramytelsen."

    override fun toString(): String = "UngSakHentVedtakJsonRequest(ident=*****, fom=$fom, tom=$tom)"
}

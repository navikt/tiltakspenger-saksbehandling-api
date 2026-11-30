package no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.saksoppslag

import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.dev.person.SyntetiskIdentSperre
import no.nav.tiltakspenger.saksbehandling.dev.person.infra.route.kontrollerSyntetiskFnr
import no.nav.tiltakspenger.saksbehandling.dev.person.infra.route.kontrollerSyntetiskeIdenter
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.erVerifisertMaskin
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.loggMaskinoppslag
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.testaktør
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.saksoppslag.Saksoppslagstilgang
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.saksoppslag.saksbehandlertilgangForSaksoppslag
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.tilUsladdetSakDTO
import java.time.Clock

/**
 * Utviklingsimagets tilgang til saksoppslagene, som legger [SyntetiskIdentSperre] oppå produksjonens saksbehandlertilgang.
 * Saksbehandlere går gjennom produksjonens persontilgang og audit før sperren, og svaret bygges først når oppslaget er godkjent.
 * Maskiner auditeres før sperren, og ved `POST /sak` på fødselsnummer avvises ikke-syntetisk ident før saken slås opp.
 */
fun utviklingstilgangForSaksoppslag(
    tilgangskontrollService: TilgangskontrollService,
    auditService: AuditService,
    clock: Clock,
    personService: PersonService,
): Saksoppslagstilgang {
    val sperre = SyntetiskIdentSperre(personService)
    val saksbehandlertilgang = saksbehandlertilgangForSaksoppslag(
        tilgangskontrollService = tilgangskontrollService,
        auditService = auditService,
        clock = clock,
        kontrollerSak = { sak -> kontrollerSyntetiskeIdenter(sperre, sak.fnr, "saksoppslag") },
    )
    return Saksoppslagstilgang(
        hent = tilgang@{
            if (!erVerifisertMaskin()) {
                return@tilgang saksbehandlertilgang.hent(this)
            }
            val testaktør = testaktør() ?: return@tilgang null

            { sak ->
                auditService.logMedBrukerId(
                    brukerId = sak.fnr,
                    navIdent = testaktør.klientId,
                    action = AuditLogEvent.Action.ACCESS,
                    correlationId = correlationId(),
                    contextMessage = "Maskin henter hele saken til brukeren",
                )
                if (kontrollerSyntetiskeIdenter(sperre, sak.fnr, "saksoppslag")) {
                    val svar = sak.tilUsladdetSakDTO(testaktør, clock)
                    testaktør.loggMaskinoppslag("saksoppslag")
                    svar
                } else {
                    null
                }
            }
        },
        kontrollerFørSøk = { fnr -> kontrollerSyntetiskFnr(fnr, "saksoppslag") },
        kontrollerSøk = saksbehandlertilgang.kontrollerSøk,
    )
}

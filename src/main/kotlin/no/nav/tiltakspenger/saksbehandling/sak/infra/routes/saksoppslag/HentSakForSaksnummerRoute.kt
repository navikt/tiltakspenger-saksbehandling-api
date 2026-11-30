package no.nav.tiltakspenger.saksbehandling.sak.infra.routes.saksoppslag

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.route.verifisertAzurePrincipal
import no.nav.tiltakspenger.saksbehandling.infra.route.withSaksnummer
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SAK_PATH
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SakDTO
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import java.time.Clock

/**
 * Tilgangen til saksoppslagene på `GET /sak/{saksnummer}` og `POST /sak`.
 * Et annet inngangspunkt kan gi sin egen tilgang for å legge til krav før svaret.
 *
 * @param hent Kontrollerer kalleren før saksnummeret valideres, og gir funksjonen som lager svaret eller null når kallet allerede er besvart.
 * Svarfunksjonen gir også null når den selv har besvart kallet.
 * @param kontrollerFørSøk Kjøres i `POST /sak` ved søk på fødselsnummer etter personinnsyn og før saken slås opp.
 * Den gir false når kallet allerede er besvart.
 * @param kontrollerSøk Kjøres i `POST /sak` etter persontilgang og audit, før svaret bygges.
 * Den gir false når kallet allerede er besvart.
 */
class Saksoppslagstilgang(
    val hent: suspend ApplicationCall.() -> (suspend (Sak) -> SakDTO?)?,
    val kontrollerFørSøk: suspend ApplicationCall.(fnr: Fnr) -> Boolean = { true },
    val kontrollerSøk: suspend ApplicationCall.(sak: Sak) -> Boolean,
)

typealias OpprettSaksoppslagstilgang = (
    tilgangskontrollService: TilgangskontrollService,
    auditService: AuditService,
    clock: Clock,
    personService: PersonService,
) -> Saksoppslagstilgang

/** Tilgangen produksjonen og lokal kjøring bruker, som ikke trenger [PersonService]. */
val standardtilgangForSaksoppslag: OpprettSaksoppslagstilgang = { tilgangskontrollService, auditService, clock, _ ->
    saksbehandlertilgangForSaksoppslag(tilgangskontrollService, auditService, clock)
}

fun saksbehandlertilgangForSaksoppslag(
    tilgangskontrollService: TilgangskontrollService,
    auditService: AuditService,
    clock: Clock,
    kontrollerSak: suspend ApplicationCall.(Sak) -> Boolean = { true },
): Saksoppslagstilgang = Saksoppslagstilgang(
    hent = tilgang@{
        val saksbehandler = saksbehandler(autoriserteBrukerroller()) ?: return@tilgang null
        val token = verifisertAzurePrincipal().token

        { sak ->
            tilgangskontrollService.harTilgangTilPerson(sak.fnr, token, saksbehandler)
            auditService.logMedSaksnummer(
                saksnummer = sak.saksnummer,
                navIdent = saksbehandler.navIdent,
                action = AuditLogEvent.Action.ACCESS,
                contextMessage = "Henter hele saken til brukeren",
                correlationId = correlationId(),
            )
            if (kontrollerSak(sak)) sak.toSakDTO(saksbehandler, clock) else null
        }
    },
    kontrollerSøk = kontrollerSak,
)

fun Route.hentSakForSaksnummerRoute(
    sakService: SakService,
    saksoppslagstilgang: Saksoppslagstilgang,
) {
    val sti = "$SAK_PATH/{saksnummer}"
    val logger = KotlinLogging.logger {}
    get(sti) {
        logger.debug { "Mottatt get-request på $sti" }
        val lagSvar = saksoppslagstilgang.hent(call) ?: return@get
        call.withSaksnummer { saksnummer ->
            val sak = try {
                sakService.hentForSaksnummer(saksnummer)
            } catch (_: IkkeFunnetException) {
                logger.warn { "Fant ikke sak med saksnummer $saksnummer" }
                call.respond(HttpStatusCode.NotFound, "Fant ikke sak med saksnummer $saksnummer")
                return@withSaksnummer
            }

            val svar = lagSvar(sak) ?: return@withSaksnummer
            call.respondJson(value = svar)
        }
    }
}

package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.ktor.common.withMeldekortId
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.KanIkkeOppdatereMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.KanIkkeOppdatereMeldekortbehandling.MeldekortperiodenKanIkkeVæreFremITid
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import java.time.Clock

private const val PATH = "/sak/{sakId}/meldekort/{meldekortId}/oppdater"

fun Route.oppdaterMeldekortbehandlingRoute(
    oppdaterMeldekortbehandlingService: OppdaterMeldekortbehandlingService,
    auditService: AuditService,
    clock: Clock,
    tilgangskontrollService: TilgangskontrollService,
) {
    val logger = KotlinLogging.logger { }
    post(PATH) {
        logger.debug { "Mottatt post-request på $PATH - saksbehandler har oppdatert et meldekort under behandling" }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post
        call.withSakId { sakId ->
            call.withMeldekortId { meldekortId ->
                call.withBody<OppdaterMeldekortbehandlingDTO> { body ->
                    krevSaksbehandlerRolle(saksbehandler)
                    tilgangskontrollService.harTilgangTilPersonForSakId(sakId, saksbehandler, token)
                    val correlationId = call.correlationId()

                    oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        kommando = body.toDomain(
                            saksbehandler = saksbehandler,
                            meldekortId = meldekortId,
                            sakId = sakId,
                            correlationId = correlationId,
                        ),
                        clock = clock,
                    ).fold(
                        ifLeft = {
                            respondWithError(it)
                        },
                        ifRight = { (sak) ->
                            auditService.logMedMeldekortId(
                                meldekortId = meldekortId,
                                navIdent = saksbehandler.navIdent,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Saksbehandler har oppdatert et meldekort under behandling",
                                correlationId = correlationId,
                            )
                            call.respondJson(
                                value = sak.toSakDTO(saksbehandler, clock),
                            )
                        },
                    )
                }
            }
        }
    }
}

suspend fun RoutingContext.respondWithError(meldekort: KanIkkeOppdatereMeldekortbehandling) {
    when (meldekort) {
        is MeldekortperiodenKanIkkeVæreFremITid -> {
            call.respond400BadRequest(
                melding = "Kan ikke sende inn et meldekort før meldekortperioden har begynt.",
                kode = "meldekortperioden_kan_ikke_være_frem_i_tid",
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.KanIkkeDistribuereVedtaksbrevUtenJournalføring -> {
            call.respond400BadRequest(
                melding = "Vedtaksbrevet kan ikke sendes til bruker uten at det journalføres.",
                kode = "kan_ikke_distribuere_vedtaksbrev_uten_journalføring",
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.IngenDagerGirRett -> {
            call.respond400BadRequest(
                melding = "Meldeperiodene må ha minst en dag med rett for å kunne behandles.",
                kode = "ingen_dager_gir_rett",
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.ForMangeDagerUtfylt -> {
            call.respond400BadRequest(
                melding = "For mange dager utfylt: ${meldekort.antallUtfylt} dager er utfylt, men maks antall for perioden er ${meldekort.maksAntall}.",
                kode = "for_mange_dager_utfylt",
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.KjedeErUnderBehandling -> {
            call.respond400BadRequest(
                melding = "Meldeperiodekjedene ${meldekort.kjedeIder} er allerede omfattet av en annen åpen meldekortbehandling.",
                kode = "kjede_er_under_behandling",
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.KjedeBleTattSamtidig -> {
            call.respondJson(
                statusAndValue = HttpStatusCode.Conflict to ErrorJson(
                    melding = "Meldeperiodekjedene ${meldekort.kjedeIder} ble behandlet av en annen behandling samtidig. Last saken på nytt og prøv igjen.",
                    kode = "kjede_ble_tatt_samtidig",
                ),
            )
        }

        is KanIkkeOppdatereMeldekortbehandling.BehandlingenErEndretSamtidig -> {
            call.respondJson(
                statusAndValue = HttpStatusCode.Conflict to ErrorJson(
                    melding = "Meldekortbehandlingen er endret siden du hentet den. Last saken på nytt og prøv igjen.",
                    kode = "behandlingen_er_endret_samtidig",
                ),
            )
        }
    }
}

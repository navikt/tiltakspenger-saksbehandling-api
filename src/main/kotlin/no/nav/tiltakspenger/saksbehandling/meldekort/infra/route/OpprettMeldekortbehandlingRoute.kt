package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import arrow.core.toNonEmptyListOrNull
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.tilMeldekortbehandlingDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.service.KanIkkeOppretteMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingService

private const val PATH = "sak/{sakId}/meldekort/opprettBehandling"

private data class OpprettMeldekortbehandlingBody(
    val kjedeIder: List<String>,
)

fun Route.opprettMeldekortbehandlingRoute(
    opprettMeldekortbehandlingService: OpprettMeldekortbehandlingService,
    auditService: AuditService,
    tilgangskontrollService: TilgangskontrollService,
) {
    val logger = KotlinLogging.logger { }

    post(PATH) {
        logger.debug { "Mottatt post-request på $PATH - oppretter meldekort-behandling" }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post
        call.withSakId { sakId ->
            call.withBody<OpprettMeldekortbehandlingBody> { body ->
                val kjedeIder = body.kjedeIder.map { MeldeperiodeKjedeId(it) }.toNonEmptyListOrNull()
                    ?: return@withBody call.respond400BadRequest(
                        melding = "kjedeIder må inneholde minst én meldeperiodekjede",
                        kode = "kjedeider_mangler",
                    )

                val correlationId = call.correlationId()
                krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
                tilgangskontrollService.harTilgangTilPersonForSakId(sakId, saksbehandler, token)
                opprettMeldekortbehandlingService.opprettBehandling(
                    OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                        sakId = sakId,
                        kjedeIder = kjedeIder,
                        saksbehandler = saksbehandler,
                        klagebehandlingId = null,
                        correlationId = correlationId,
                    ),
                ).fold(
                    { call.respondJson(statusAndValue = it.tilStatusOgErrorJson()) },
                    { (sak, behandling) ->
                        auditService.logMedSakId(
                            sakId = sakId,
                            navIdent = saksbehandler.navIdent,
                            action = AuditLogEvent.Action.CREATE,
                            contextMessage = "Oppretter meldekort-behandling",
                            correlationId = correlationId,
                            behandlingId = behandling.id,
                        )

                        call.respondJson(
                            value = behandling.tilMeldekortbehandlingDTO(
                                beregninger = sak.meldeperiodeBeregninger,
                                hentVedtak = { null },
                                hentTilbakekreving = { null },
                                kallendeSaksbehandler = saksbehandler,
                            ),
                        )
                    },
                )
            }
        }
    }
}

fun KanIkkeOppretteMeldekortbehandling.tilStatusOgErrorJson(): Pair<HttpStatusCode, ErrorJson> = when (this) {
    is KanIkkeOppretteMeldekortbehandling.HenteNavKontorFeilet -> Pair(
        HttpStatusCode.InternalServerError,
        ErrorJson(
            melding = "Kunne ikke hente Nav-kontor for brukeren",
            kode = "kunne_ikke_hente_navkontor",
        ),
    )

    is KanIkkeOppretteMeldekortbehandling.SaksbehandlerMismatch -> Pair(
        HttpStatusCode.InternalServerError,
        ErrorJson(
            melding = "Saksbehandler mismatch: forventet ${this.forventetSaksbehandler}",
            kode = "saksbehandler_mismatch",
        ),
    )

    is KanIkkeOppretteMeldekortbehandling.FinnesÅpenBehandling -> Pair(
        HttpStatusCode.BadRequest,
        ErrorJson(
            melding = "Det finnes allerede en åpen behandling for klagen: ${this.behandlingId}",
            kode = "finnes_apen_behandling",
        ),
    )

    is KanIkkeOppretteMeldekortbehandling.DuplikateKjeder -> Pair(
        HttpStatusCode.BadRequest,
        ErrorJson(
            melding = "Samme meldeperiodekjede kan bare sendes inn én gang: ${this.kjedeIder}",
            kode = "duplikate_kjeder",
        ),
    )

    is KanIkkeOppretteMeldekortbehandling.KjedeErUnderBehandling -> Pair(
        HttpStatusCode.BadRequest,
        ErrorJson(
            melding = "Meldeperiodekjedene ${this.kjedeIder} er allerede omfattet av en åpen meldekortbehandling",
            kode = "kjede_er_under_behandling",
        ),
    )

    is KanIkkeOppretteMeldekortbehandling.KjedeBleTattSamtidig -> Pair(
        HttpStatusCode.Conflict,
        ErrorJson(
            melding = "Meldeperiodekjedene ${this.kjedeIder} ble behandlet av en annen behandling samtidig. Last saken på nytt og prøv igjen.",
            kode = "kjede_ble_tatt_samtidig",
        ),
    )
}

package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import arrow.core.getOrElse
import arrow.core.toNonEmptyListOrNull
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.ktor.common.parseBody
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingerKommando

private const val PATH = "/meldekort/opprettBehandlinger"

private data class RequestBody(
    val kjeder: List<KjedeMedSakIdBody>,
) {
    fun tilKommando(saksbehandler: Saksbehandler): OpprettMeldekortbehandlingerKommando? {
        return OpprettMeldekortbehandlingerKommando(
            saksbehandler = saksbehandler,
            kjeder = kjeder.map {
                OpprettMeldekortbehandlingerKommando.MeldeperiodeKjedeMedSakId(
                    sakId = SakId.fromString(it.sakId),
                    kjedeId = MeldeperiodeKjedeId(it.kjedeId),
                )
            }.toNonEmptyListOrNull() ?: return null,
        )
    }

    data class KjedeMedSakIdBody(
        val sakId: String,
        val kjedeId: String,
    )
}

private data class ResponseBody(
    val behandlinger: List<BehandlingRespons>,
) {
    data class BehandlingRespons(
        val behandlingId: String,
        val saksnummer: String,
    )
}

/**
 * Oppretter meldekortbehandlinger for meldeperiodekjeder fra en eller flere saker på én gang, fra benken.
 * Kjedene på samme sak samles i én behandling.
 * Alle behandlingene opprettes, eller ingen av dem.
 */
fun Route.opprettMeldekortbehandlingerRoute(
    opprettMeldekortbehandlingService: OpprettMeldekortbehandlingService,
    auditService: AuditService,
    tilgangskontrollService: TilgangskontrollService,
) {
    val logger = KotlinLogging.logger { }

    post(PATH) {
        logger.debug { "Mottatt post-request på '$PATH' - oppretter meldekortbehandlinger" }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post

        val body = call.parseBody<RequestBody>().getOrElse {
            call.respond400BadRequest(it)
            return@post
        }

        val kommando = body.tilKommando(saksbehandler) ?: run {
            call.respond400BadRequest(
                melding = "kjeder må inneholde minst én meldeperiodekjede",
                kode = "kjeder_mangler",
            )
            return@post
        }

        val correlationId = call.correlationId()
        krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
        tilgangskontrollService.harTilgangTilPersonerForSakIder(
            sakIder = kommando.hentSakIder(),
            saksbehandler = saksbehandler,
            saksbehandlerToken = token,
        )

        opprettMeldekortbehandlingService.opprettBehandlinger(kommando).fold(
            ifLeft = { call.respondJson(statusAndValue = it.tilStatusOgErrorJson()) },
            ifRight = { opprettede ->
                opprettede.forEach { (sak, behandling) ->
                    auditService.logMedSakId(
                        sakId = sak.id,
                        navIdent = saksbehandler.navIdent,
                        action = AuditLogEvent.Action.CREATE,
                        contextMessage = "Oppretter meldekort-behandling",
                        correlationId = correlationId,
                        behandlingId = behandling.id,
                    )
                }

                call.respondJson(
                    value = ResponseBody(
                        opprettede.map { (sak, behandling) ->
                            ResponseBody.BehandlingRespons(
                                behandlingId = behandling.id.toString(),
                                saksnummer = sak.saksnummer.toString(),
                            )
                        },
                    ),
                )
            },
        )
    }
}

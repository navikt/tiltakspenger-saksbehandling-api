package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import arrow.core.getOrElse
import arrow.core.toNonEmptyListOrNull
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.ktor.common.parseBody
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.service.TaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.TaMeldekortbehandlingerKommando

private const val TA_MELDEKORTBEHANDLINGER_PATH = "/meldekort/ta"

private data class TaMeldekortbehandlingerBody(
    val behandlinger: List<BehandlingMedSakIdBody>,
) {
    data class BehandlingMedSakIdBody(
        val behandlingId: String,
        val sakId: String,
    )
}

private data class TaMeldekortbehandlingerResponse(
    val behandlinger: List<TattBehandling>,
) {
    data class TattBehandling(
        val behandlingId: String,
        val saksnummer: String,
    )
}

/** Tar flere meldekortbehandlinger fra benken, på tvers av saker. */
fun Route.taMeldekortbehandlingerRoute(
    auditService: AuditService,
    taMeldekortbehandlingService: TaMeldekortbehandlingService,
    tilgangskontrollService: TilgangskontrollService,
) {
    val logger = KotlinLogging.logger {}
    post(TA_MELDEKORTBEHANDLINGER_PATH) {
        logger.debug { "Mottatt post-request på '$TA_MELDEKORTBEHANDLINGER_PATH' - Knytter saksbehandler/beslutter til flere meldekortbehandlinger." }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post

        val body = call.parseBody<TaMeldekortbehandlingerBody>().getOrElse {
            call.respond400BadRequest(it)
            return@post
        }
        val behandlinger = body.behandlinger.toNonEmptyListOrNull() ?: run {
            call.respond400BadRequest(
                melding = "Du må sende inn minst en behandling.",
                kode = "må_ha_minst_en_behandling",
            )
            return@post
        }
        val kommando = TaMeldekortbehandlingerKommando(
            saksbehandler = saksbehandler,
            behandlinger = behandlinger.map {
                TaMeldekortbehandlingerKommando.MeldekortbehandlingMedSakId(
                    meldekortId = MeldekortId.fromString(it.behandlingId),
                    sakId = SakId.fromString(it.sakId),
                )
            },
        )
        val duplikater = kommando.behandlinger.groupBy { it.meldekortId }.filterValues { it.size > 1 }.keys
        if (duplikater.isNotEmpty()) {
            call.respond400BadRequest(
                melding = "Behandlingene $duplikater er sendt inn mer enn én gang.",
                kode = "duplikate_behandlinger",
            )
            return@post
        }

        val correlationId = call.correlationId()
        krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
        tilgangskontrollService.harTilgangTilPersonerForSakIder(
            kommando.hentSakIder(),
            saksbehandler = saksbehandler,
            saksbehandlerToken = token,
        )

        taMeldekortbehandlingService.taMeldekortbehandlinger(kommando).fold(
            { call.respondJson(statusAndValue = it.tilStatusOgErrorJson()) },
            { tatte ->
                tatte.forEach { (_, behandling) ->
                    auditService.logMedMeldekortId(
                        meldekortId = behandling.id,
                        navIdent = saksbehandler.navIdent,
                        action = AuditLogEvent.Action.UPDATE,
                        contextMessage = "Saksbehandler/beslutter tar meldekortbehandlingen",
                        correlationId = correlationId,
                    )
                }
                call.respondJson(
                    TaMeldekortbehandlingerResponse(
                        tatte.map { (sak, behandling) ->
                            TaMeldekortbehandlingerResponse.TattBehandling(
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

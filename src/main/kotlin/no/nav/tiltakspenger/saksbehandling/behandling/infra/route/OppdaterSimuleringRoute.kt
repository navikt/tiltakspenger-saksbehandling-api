package no.nav.tiltakspenger.saksbehandling.behandling.infra.route

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.UlidBase
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.behandling.service.OppdaterBeregningOgSimuleringRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.RutetilgangService
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterBeregningOgSimuleringMeldekortService
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.routes.tilSimuleringErrorJson
import java.time.Clock

private const val OPPDATER_SIMULERING_PATH = "/sak/{sakId}/behandling/{behandlingId}/oppdaterSimulering"

/** Den som oppdaterer simuleringen, med [auditident] som skrives i auditloggen. */
data class Simuleringsaktør(
    val saksbehandler: Saksbehandler,
    val auditident: String,
)

fun Route.oppdaterSimuleringRoute(
    oppdaterBeregningOgSimuleringRammebehandlingService: OppdaterBeregningOgSimuleringRammebehandlingService,
    oppdaterBeregningOgSimuleringMeldekortService: OppdaterBeregningOgSimuleringMeldekortService,
    auditService: AuditService,
    rutetilgangService: RutetilgangService,
    clock: Clock,
) {
    val logger = KotlinLogging.logger { }

    post(OPPDATER_SIMULERING_PATH) {
        logger.debug { "Mottatt post-request på $OPPDATER_SIMULERING_PATH - saksbehandler prøver og oppdatere simuleringen på en behandling under behandling" }
        val aktør = rutetilgangService.simuleringsaktør(call).getOrElse {
            call.respondJson(statusAndValue = it)
            return@post
        }
        val saksbehandler = aktør.saksbehandler
        call.withSakId { sakId ->
            // Kommentar jah: Dette kan både være en MeldekortId eller BehandlingId, burde kanskje hatt en fellestype for disse?
            val behandlingId = UlidBase(call.parameters["behandlingId"]!!)
            val correlationId = call.correlationId()

            krevSaksbehandlerRolle(saksbehandler)
            rutetilgangService.krevPersontilgangForSimulering(call, aktør, sakId)
            val resultat = if (behandlingId.erRammebehandlingId()) {
                oppdaterBeregningOgSimuleringRammebehandlingService.oppdaterSimulering(
                    sakId = sakId,
                    behandlingId = RammebehandlingId.fromString(behandlingId.toString()),
                    saksbehandler = saksbehandler,
                ).map { (sak, behandling) -> sak to behandling.left() }
            } else {
                oppdaterBeregningOgSimuleringMeldekortService.oppdaterSimulering(
                    sakId = sakId,
                    meldekortId = MeldekortId.fromString(behandlingId.toString()),
                    saksbehandler = saksbehandler,
                ).map { (sak, behandling) -> sak to behandling.right() }
            }

            resultat.fold(
                ifLeft = {
                    call.respondJson(it.tilSimuleringErrorJson())
                },
                ifRight = { (sak, behandling) ->
                    behandling.fold(
                        ifLeft = {
                            auditService.logMedRammebehandlingId(
                                behandlingId = it.id,
                                navIdent = aktør.auditident,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Saksbehandler har oppdatert simuleringen på en rammebehandling under behandling",
                                correlationId = correlationId,
                            )
                        },
                        ifRight = {
                            auditService.logMedMeldekortId(
                                meldekortId = it.id,
                                navIdent = aktør.auditident,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Saksbehandler har oppdatert simuleringen på en meldekortbehandling under behandling",
                                correlationId = correlationId,
                            )
                        },
                    ).also {
                        call.respondJson(value = sak.toSakDTO(saksbehandler, clock))
                    }
                },
            )
        }
    }
}

private fun UlidBase.erRammebehandlingId(): Boolean = Either.catch { RammebehandlingId.fromString(this.toString()) }.fold(
    ifLeft = { false },
    ifRight = { true },
)

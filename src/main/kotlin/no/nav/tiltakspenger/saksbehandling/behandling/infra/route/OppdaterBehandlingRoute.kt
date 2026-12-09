package no.nav.tiltakspenger.saksbehandling.behandling.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.ktor.common.withRammebehandlingId
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.OppdaterBehandlingDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilRammebehandlingDTO
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.OppdaterRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration

private const val PATH = "/sak/{sakId}/behandling/{behandlingId}/oppdater"

fun Route.oppdaterRammebehandlingRoute(
    oppdaterBehandlingService: OppdaterRammebehandlingService,
    auditService: AuditService,
    tilgangskontrollService: TilgangskontrollService,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    val logger = KotlinLogging.logger { }

    post(PATH) {
        logger.debug { "Mottatt post-request på $PATH - saksbehandler har oppdatert en behandling" }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post
        call.withSakId { sakId ->
            call.withRammebehandlingId { behandlingId ->
                call.withBody<OppdaterBehandlingDTO> { body ->
                    val correlationId = call.correlationId()
                    val kommando = body.tilDomene(
                        saksbehandler = saksbehandler,
                        behandlingId = behandlingId,
                        sakId = sakId,
                        correlationId = correlationId,
                        tillaterIdent = tillaterIdent,
                    )
                    krevSaksbehandlerRolle(saksbehandler)
                    tilgangskontrollService.harTilgangTilPersonForSakId(sakId, saksbehandler, token)
                    oppdaterBehandlingService.oppdater(kommando).fold(
                        ifLeft = {
                            val (status, message) = it.tilStatusOgErrorJson()
                            // Meldingen til saksbehandler kan inneholde personopplysninger, som barnets fødselsdato, så bare koden logges.
                            logger.warn { "Kunne ikke oppdatere behandling $behandlingId på sak $sakId: ${message.kode}, statuskode ${status.value}" }
                            call.respondJson(status = status, value = message)
                        },
                        ifRight = { (sak) ->
                            auditService.logMedRammebehandlingId(
                                behandlingId = behandlingId,
                                navIdent = saksbehandler.navIdent,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Saksbehandler har oppdatert en behandling under behandling",
                                correlationId = correlationId,
                            )
                            call.respondJson(value = sak.tilRammebehandlingDTO(behandlingId, saksbehandler))
                        },
                    )
                }
            }
        }
    }
}

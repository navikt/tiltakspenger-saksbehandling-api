package no.nav.tiltakspenger.saksbehandling.infra.route

import arrow.core.Either
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import no.nav.tiltakspenger.libs.common.BehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.texas.saksbehandlerEllerAvvisning
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.Simuleringsaktør
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SakDTO
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import java.time.Clock

/** Tilgangen i prod: kalleren må være en saksbehandler med tilgang til personen. */
class SaksbehandlertilgangService(
    private val tilgangskontrollService: TilgangskontrollService,
    private val auditService: AuditService,
    private val clock: Clock,
) : RutetilgangService {

    override suspend fun saksoppslagsaktør(call: ApplicationCall): Either<Pair<HttpStatusCode, ErrorJson>, Saksbehandler> =
        call.saksbehandlerEllerAvvisning(autoriserteBrukerroller())

    override suspend fun saksoppslag(call: ApplicationCall, aktør: Saksbehandler, sak: Sak): SakDTO {
        tilgangskontrollService.harTilgangTilPerson(sak.fnr, call.verifisertAzurePrincipal().token, aktør)
        auditService.logMedSaksnummer(
            saksnummer = sak.saksnummer,
            navIdent = aktør.navIdent,
            action = AuditLogEvent.Action.ACCESS,
            contextMessage = "Henter hele saken til brukeren",
            correlationId = call.correlationId(),
        )
        return sak.toSakDTO(aktør, clock)
    }

    override suspend fun simuleringsaktør(call: ApplicationCall, sakId: SakId, behandlingId: BehandlingId): Either<Pair<HttpStatusCode, ErrorJson>, Simuleringsaktør> =
        call.saksbehandlerEllerAvvisning(autoriserteBrukerroller()).map { Simuleringsaktør(saksbehandler = it, auditident = it.navIdent) }

    override suspend fun krevPersontilgangForSimulering(call: ApplicationCall, aktør: Simuleringsaktør, sakId: SakId) {
        tilgangskontrollService.harTilgangTilPersonForSakId(sakId, aktør.saksbehandler, call.verifisertAzurePrincipal().token)
    }
}

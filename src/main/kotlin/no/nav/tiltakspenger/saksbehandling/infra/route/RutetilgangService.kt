package no.nav.tiltakspenger.saksbehandling.infra.route

import arrow.core.Either
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import no.nav.tiltakspenger.libs.common.BehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.Simuleringsaktør
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SakDTO

/**
 * Avgjør hvem som får gjøre saksoppslag og simulering, og hvilke kontroller som gjelder.
 * Prod bruker [SaksbehandlertilgangService]; utviklingsimaget legger maskinkall oppå den.
 * Aktørmetodene svarer aldri selv: en avvisning kommer tilbake som status og feilmelding, og ruten svarer med den.
 */
interface RutetilgangService {
    suspend fun saksoppslagsaktør(call: ApplicationCall): Either<Pair<HttpStatusCode, ErrorJson>, Saksbehandler>

    suspend fun saksoppslag(call: ApplicationCall, aktør: Saksbehandler, sak: Sak): SakDTO

    suspend fun simuleringsaktør(call: ApplicationCall, sakId: SakId, behandlingId: BehandlingId): Either<Pair<HttpStatusCode, ErrorJson>, Simuleringsaktør>

    suspend fun krevPersontilgangForSimulering(call: ApplicationCall, aktør: Simuleringsaktør, sakId: SakId)
}

package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import java.time.Clock

data class SettErAkkumulatorKommando(
    val sakId: SakId,
    val meldekortId: MeldekortId,
    val saksbehandler: Saksbehandler,
    val erAkkumulator: Boolean,
    val correlationId: CorrelationId,
)

sealed interface KanIkkeSetteErAkkumulator {
    data object FantIkkeBehandlingen : KanIkkeSetteErAkkumulator

    data class UgyldigStatus(val status: MeldekortbehandlingStatus) : KanIkkeSetteErAkkumulator

    data object MåVæreSaksbehandlerForBehandlingen : KanIkkeSetteErAkkumulator

    data class SakenHarAnnenAkkumulator(val akkumulatorId: MeldekortId) : KanIkkeSetteErAkkumulator

    /** Behandlingen er ikke lenger under behandling hos saksbehandleren, eller en annen akkumulator ble opprettet samtidig. */
    data object BehandlingenErEndretSamtidig : KanIkkeSetteErAkkumulator
}

/**
 * Slår akkumulatorstatusen til behandlingen av eller på, se [Meldekortbehandling.erAkkumulator].
 * Bare saksbehandleren som er tildelt behandlingen kan endre den, og bare mens den er under behandling.
 * Saken kan ha høyst én åpen akkumulator, så den kan ikke slås på dersom saken har en annen.
 * Står statusen allerede som ønsket, returneres behandlingen uendret.
 */
fun Sak.settErAkkumulator(
    kommando: SettErAkkumulatorKommando,
    clock: Clock,
): Either<KanIkkeSetteErAkkumulator, Pair<Sak, MeldekortUnderBehandling>> {
    val behandling = meldekortbehandlinger.hentMeldekortbehandling(kommando.meldekortId)
        ?: return KanIkkeSetteErAkkumulator.FantIkkeBehandlingen.left()

    if (behandling !is MeldekortUnderBehandling || behandling.status != MeldekortbehandlingStatus.UNDER_BEHANDLING) {
        return KanIkkeSetteErAkkumulator.UgyldigStatus(behandling.status).left()
    }
    if (behandling.saksbehandler != kommando.saksbehandler.navIdent) {
        return KanIkkeSetteErAkkumulator.MåVæreSaksbehandlerForBehandlingen.left()
    }
    if (behandling.erAkkumulator == kommando.erAkkumulator) {
        return (this to behandling).right()
    }
    if (kommando.erAkkumulator) {
        meldekortbehandlinger.åpenAkkumulator?.let {
            return KanIkkeSetteErAkkumulator.SakenHarAnnenAkkumulator(it.id).left()
        }
    }

    val oppdatert = behandling.copy(erAkkumulator = kommando.erAkkumulator, sistEndret = nå(clock))
    return (oppdaterMeldekortbehandling(oppdatert) to oppdatert).right()
}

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

data class SettMeldekortAkkumulatorKommando(
    val sakId: SakId,
    val meldekortId: MeldekortId,
    val saksbehandler: Saksbehandler,
    val erAkkumulator: Boolean,
    val correlationId: CorrelationId,
)

sealed interface KanIkkeSetteMeldekortAkkumulator {
    data object FantIkkeBehandlingen : KanIkkeSetteMeldekortAkkumulator

    data class UgyldigStatus(val status: MeldekortbehandlingStatus) : KanIkkeSetteMeldekortAkkumulator

    data object MåVæreSaksbehandlerForBehandlingen : KanIkkeSetteMeldekortAkkumulator

    data class SakenHarAnnenAkkumulator(val akkumulatorId: MeldekortId) : KanIkkeSetteMeldekortAkkumulator

    /** Behandlingen er ikke lenger under behandling hos saksbehandleren, eller en annen akkumulator ble opprettet samtidig. */
    data object BehandlingenErEndretSamtidig : KanIkkeSetteMeldekortAkkumulator
}

/** Utfallet av å sette akkumulatorstatusen, som skiller mellom en endring som må lagres og en status som allerede var som ønsket. */
sealed interface SattMeldekortAkkumulator {
    val sak: Sak
    val behandling: MeldekortUnderBehandling

    data class Endret(
        override val sak: Sak,
        override val behandling: MeldekortUnderBehandling,
    ) : SattMeldekortAkkumulator

    data class Uendret(
        override val sak: Sak,
        override val behandling: MeldekortUnderBehandling,
    ) : SattMeldekortAkkumulator
}

/**
 * Slår akkumulatorstatusen til behandlingen av eller på, se [Meldekortbehandling.erAkkumulator].
 * Bare saksbehandleren som er tildelt behandlingen kan endre den, og bare mens den er under behandling.
 * Saken kan ha høyst én åpen akkumulator, så den kan ikke slås på dersom saken har en annen.
 * Står statusen allerede som ønsket, returneres [SattMeldekortAkkumulator.Uendret].
 */
fun Sak.settMeldekortAkkumulator(
    kommando: SettMeldekortAkkumulatorKommando,
    clock: Clock,
): Either<KanIkkeSetteMeldekortAkkumulator, SattMeldekortAkkumulator> {
    val behandling = meldekortbehandlinger.hentMeldekortbehandling(kommando.meldekortId)
        ?: return KanIkkeSetteMeldekortAkkumulator.FantIkkeBehandlingen.left()

    if (behandling !is MeldekortUnderBehandling || behandling.status != MeldekortbehandlingStatus.UNDER_BEHANDLING) {
        return KanIkkeSetteMeldekortAkkumulator.UgyldigStatus(behandling.status).left()
    }
    if (behandling.saksbehandler != kommando.saksbehandler.navIdent) {
        return KanIkkeSetteMeldekortAkkumulator.MåVæreSaksbehandlerForBehandlingen.left()
    }
    if (behandling.erAkkumulator == kommando.erAkkumulator) {
        return SattMeldekortAkkumulator.Uendret(this, behandling).right()
    }
    if (kommando.erAkkumulator) {
        meldekortbehandlinger.åpenAkkumulator?.let {
            return KanIkkeSetteMeldekortAkkumulator.SakenHarAnnenAkkumulator(it.id).left()
        }
    }

    val oppdatert = behandling.copy(erAkkumulator = kommando.erAkkumulator, sistEndret = nå(clock))
    return SattMeldekortAkkumulator.Endret(oppdaterMeldekortbehandling(oppdatert), oppdatert).right()
}

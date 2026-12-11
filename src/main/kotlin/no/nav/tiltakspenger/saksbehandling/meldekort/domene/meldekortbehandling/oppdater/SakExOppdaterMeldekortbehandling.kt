package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater

import arrow.core.Either
import arrow.core.left
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldeperiodebehandlingType
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.ubehandledeBrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import java.time.Clock

suspend fun Sak.oppdaterMeldekort(
    kommando: OppdaterMeldekortbehandlingKommando,
    simuler: (suspend (Meldekortbehandling) -> Either<KunneIkkeSimulere, SimuleringMedMetadata>),
    clock: Clock,
): Either<KanIkkeOppdatereMeldekortbehandling, Triple<Sak, MeldekortUnderBehandling, SimuleringMedMetadata?>> {
    val behandling = this.meldekortbehandlinger.hentMeldekortbehandling(kommando.meldekortId)

    // Sjekkes før typen, siden behandlingen kan være sendt til beslutning eller avbrutt fra en annen fane.
    if (kommando.sistEndret != null && kommando.sistEndret != behandling?.sistEndret) {
        return KanIkkeOppdatereMeldekortbehandling.BehandlingenErEndretSamtidig.left()
    }
    val meldekortbehandling = behandling as MeldekortUnderBehandling

    this.meldekortbehandlinger.kjederMedAnnenÅpenBehandling(
        kjedeIder = kommando.meldeperioder.map { it.kjedeId },
        ekskluderBehandlingId = meldekortbehandling.id,
    ).let {
        if (it.isNotEmpty()) {
            return KanIkkeOppdatereMeldekortbehandling.KjedeErUnderBehandling(it).left()
        }
    }

    val meldeperioder = kommando.meldeperioder.map {
        val meldeperiode = this.meldeperiodeKjeder.hentSisteMeldeperiodeForKjede(it.kjedeId)
        if (it.antallDagerMedDeltattEllerFravær > meldeperiode.maksAntallDagerForMeldeperiode) {
            return KanIkkeOppdatereMeldekortbehandling.ForMangeDagerUtfylt(
                antallUtfylt = it.antallDagerMedDeltattEllerFravær,
                maksAntall = meldeperiode.maksAntallDagerForMeldeperiode,
            ).left()
        }
        it.tilUtfyltMeldeperiode(meldeperiode)
    }

    // En behandling uten meldeperioder har ingenting å beregne.
    val oppdatertePerioder = meldeperioder.toNonEmptyListOrNull()?.let { utfylteMeldeperioder ->
        Meldeperiodebehandlinger(
            meldeperioder = utfylteMeldeperioder.map { utfylt ->
                val kjedeId = utfylt.meldeperiode.kjedeId
                val tidligereBehandlingerForKjede = this.meldekortbehandlinger
                    .hentIkkeAvbrutteBehandlingerForKjede(kjedeId)
                    .filter { it.id != meldekortbehandling.id }

                Meldeperiodebehandling(
                    dager = utfylt,
                    brukersMeldekort = this.ubehandledeBrukersMeldekort(kjedeId),
                    type = if (tidligereBehandlingerForKjede.isEmpty()) {
                        MeldeperiodebehandlingType.FØRSTE_BEHANDLING
                    } else {
                        MeldeperiodebehandlingType.KORRIGERING
                    },
                    meldekortbehandlingId = meldekortbehandling.id,
                )
            },
            beregning = this.beregnMeldekort(
                meldekortIdSomBeregnes = meldekortbehandling.id,
                meldeperioderSomBeregnes = utfylteMeldeperioder,
                beregningstidspunkt = nå(clock),
            ),
        )
    }

    return meldekortbehandling.oppdater(
        kommando = kommando,
        oppdatertePerioder = oppdatertePerioder,
        simuler = simuler,
        clock = clock,
    ).map { (meldekortbehandling, simulering) ->
        Triple(
            this.oppdaterMeldekortbehandling(meldekortbehandling),
            meldekortbehandling,
            simulering,
        )
    }
}

package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import arrow.core.nonEmptyListOf
import arrow.core.toNonEmptyListOrThrow
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import java.time.Clock
import java.time.LocalDateTime

/**
 * Endringen av sakens akkumulator når et meldekort fra bruker legges i den, se [Meldekortbehandling.erAkkumulator].
 * [sak] er saken med [akkumulator] lagt til eller oppdatert.
 */
sealed interface MeldekortAkkumulatorendring {
    val sak: Sak
    val akkumulator: MeldekortUnderBehandling

    /** Saken hadde verken en åpen akkumulator eller en annen åpen behandling som ikke er sendt til beslutning, så det er opprettet en ny akkumulator som er klar til behandling. */
    data class Opprettet(
        override val sak: Sak,
        override val akkumulator: MeldekortUnderBehandling,
    ) : MeldekortAkkumulatorendring

    /**
     * Meldekortet er lagt til i den åpne akkumulatoren.
     * Akkumulatoren skal bare lagres dersom den fortsatt er endret sist ved [forventetSistEndret], slik at endringer gjort i mellomtiden ikke overskrives.
     */
    data class Oppdatert(
        override val sak: Sak,
        override val akkumulator: MeldekortUnderBehandling,
        val forventetSistEndret: LocalDateTime,
    ) : MeldekortAkkumulatorendring
}

/**
 * Legger meldekortet fra bruker i sakens akkumulator, når den automatiske behandlingen av meldekortet er gitt opp.
 * Ligger kjeden allerede i akkumulatoren, knyttes meldekortet til kjedens meldeperiodebehandling.
 * Ellers legges kjeden til i den åpne akkumulatoren.
 * En åpen akkumulator har aldri vært tatt av en saksbehandler, så den har verken beregning, simulering eller utbetalingskontroll som må nulles ut.
 * Har saken ingen åpen akkumulator, opprettes en ny som er klar til behandling, med navkontoret fra [hentNavkontor].
 * Det opprettes ingen akkumulator dersom saken har en annen åpen behandling som ikke er sendt til beslutning, siden saksbehandler da kan ta med meldekortet der.
 *
 * @param prioritering prioriteringen meldekortet får i benken, som akkumulatoren arver dersom den ikke er prioritert fra før.
 * @return null dersom meldekortet ikke venter på behandling, kjeden har en annen åpen behandling som tar seg av meldekortet, eller saken har en annen åpen behandling som ikke er sendt til beslutning.
 */
suspend fun Sak.leggTilIMeldekortAkkumulator(
    brukersMeldekort: BrukersMeldekort,
    prioritering: Prioritering?,
    hentNavkontor: suspend () -> Navkontor,
    clock: Clock,
): MeldekortAkkumulatorendring? {
    if (!venterPåBehandling(brukersMeldekort)) {
        return null
    }

    val kjedeId = brukersMeldekort.kjedeId
    val nå = nå(clock)

    when (val åpenBehandlingForKjede = meldekortbehandlinger.hentÅpenBehandlingForKjede(kjedeId)) {
        null -> Unit

        is MeldekortUnderBehandling -> {
            if (!åpenBehandlingForKjede.erÅpenAkkumulator) {
                return null
            }
            // Behandlingen omfatter kjeden, så den har meldeperioder.
            val meldeperioder = checkNotNull(åpenBehandlingForKjede.meldeperioder)
            val oppdatert = åpenBehandlingForKjede.copy(
                meldeperioder = meldeperioder.copy(
                    meldeperioder = meldeperioder.map {
                        if (it.kjedeId == kjedeId) it.copy(brukersMeldekort = ubehandledeBrukersMeldekort(kjedeId)) else it
                    }.toNonEmptyListOrThrow(),
                ),
                prioritering = åpenBehandlingForKjede.prioritering ?: prioritering,
                sistEndret = nå,
            )
            return MeldekortAkkumulatorendring.Oppdatert(
                sak = oppdaterMeldekortbehandling(oppdatert),
                akkumulator = oppdatert,
                forventetSistEndret = åpenBehandlingForKjede.sistEndret,
            )
        }

        else -> return null
    }

    val akkumulator = meldekortbehandlinger.åpenAkkumulator
    if (akkumulator != null) {
        // Akkumulatoren er opprettet med en kjede, og kjedene kan bare endres av en saksbehandler som har tatt den.
        val meldeperioder = checkNotNull(akkumulator.meldeperioder)
        val oppdatert = akkumulator.copy(
            meldeperioder = Meldeperiodebehandlinger(
                meldeperioder = (meldeperioder + nyMeldeperiodebehandling(kjedeId, akkumulator.id))
                    .sortedBy { it.periode.fraOgMed }
                    .toNonEmptyListOrThrow(),
                beregning = null,
            ),
            prioritering = akkumulator.prioritering ?: prioritering,
            sistEndret = nå,
        )
        return MeldekortAkkumulatorendring.Oppdatert(
            sak = oppdaterMeldekortbehandling(oppdatert),
            akkumulator = oppdatert,
            forventetSistEndret = akkumulator.sistEndret,
        )
    }

    if (meldekortbehandlinger.harÅpenBehandlingFørBeslutning) {
        return null
    }

    val opprettet = nyMeldekortUnderBehandling(
        meldekortId = MeldekortId.random(),
        kjedeIder = nonEmptyListOf(kjedeId),
        navkontor = hentNavkontor(),
        saksbehandler = null,
        status = MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING,
        erAkkumulator = true,
        opprettet = nå,
        prioritering = prioritering ?: prioriteringFraKorrigeringSomVenterPåBehandling(nonEmptyListOf(kjedeId)),
        klagebehandling = null,
    )
    return MeldekortAkkumulatorendring.Opprettet(
        sak = leggTilMeldekortbehandling(opprettet),
        akkumulator = opprettet,
    )
}

package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.MeldeperiodeKjeder
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.tilUtfyltMeldeperiode
import java.time.Clock
import java.time.LocalDate

/**
 * Meldeperiodene som behandles i en meldekortbehandling.
 * Listen kan være tom mens behandlingen er under behandling, men må ha minst én meldeperiode før den sendes til beslutter.
 */
data class Meldeperiodebehandlinger(
    val meldeperioder: List<Meldeperiodebehandling>,
    val beregning: Beregning?,
) : List<Meldeperiodebehandling> by meldeperioder {

    constructor(
        meldeperiode: Meldeperiodebehandling,
        beregning: Beregning?,
    ) : this(listOf(meldeperiode), beregning)

    constructor(
        meldeperiode: UtfyltMeldeperiode,
        beregning: Beregning?,
        brukersMeldekort: List<BrukersMeldekort>,
        type: MeldeperiodebehandlingType,
        meldekortbehandlingId: MeldekortId,
    ) : this(
        listOf(
            Meldeperiodebehandling(
                dager = meldeperiode,
                brukersMeldekort = brukersMeldekort,
                type = type,
                meldekortbehandlingId = meldekortbehandlingId,
            ),
        ),
        beregning,
    )

    val erTom: Boolean get() = meldeperioder.isEmpty()

    /** Null dersom behandlingen ikke har noen meldeperioder. */
    val totalPeriode: Periode? = if (erTom) null else Periode(this.first().fraOgMed, this.last().tilOgMed)
    val fraOgMed: LocalDate? = totalPeriode?.fraOgMed
    val tilOgMed: LocalDate? = totalPeriode?.tilOgMed

    val kjedeIder: Set<MeldeperiodeKjedeId> = this.map { it.kjedeId }.toSet()

    /** Uten meldeperioder er det ingen dager å fylle ut, og perioden regnes som klar. */
    fun erKlarTilUtfylling(clock: Clock): Boolean {
        val fraOgMed = fraOgMed ?: return true
        return !LocalDate.now(clock).isBefore(fraOgMed)
    }

    val rammevedtakIder: List<VedtakId> by lazy {
        this.flatMap { it.meldeperiode.rammevedtak.verdier }.distinct()
    }

    val brukersMeldekort: List<BrukersMeldekort> by lazy { this.flatMap { it.brukersMeldekort } }

    fun markerBrukersMeldekortSomBehandlet(): Meldeperiodebehandlinger {
        return copy(meldeperioder = meldeperioder.map { it.markerBrukersMeldekortSomBehandlet() })
    }

    /** False for en tom behandling, siden den ikke har noen dager å vurdere. */
    val ingenDagerGirRett: Boolean by lazy { !erTom && this.all { it.meldeperiode.ingenDagerGirRett } }

    /**
     * Meldeperiodebehandlingene paret med tilhørende [no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregning] (matchet på `kjedeId`).
     * Init-blokken garanterer at parringen er entydig.
     *
     * Dersom det ikke er beregnet enda, vil [MeldeperiodebehandlingMedBeregning.meldeperiodeberegning] være `null`.
     */
    val meldeperioderMedBeregninger: List<MeldeperiodebehandlingMedBeregning> by lazy {
        meldeperioder.map { meldeperiodebehandling ->
            MeldeperiodebehandlingMedBeregning(
                meldeperiodebehandling = meldeperiodebehandling,
                meldeperiodeberegning = beregning?.singleOrNull { it.kjedeId == meldeperiodebehandling.kjedeId },
            )
        }
    }

    val erFullstendigUtfylt: Boolean by lazy { meldeperioder.all { it.erFullstendigUtfylt } }

    // Returnerer null dersom ingen kjeder har nyere meldeperioder (ingenting å oppdatere)
    fun oppdaterMedNyeKjeder(
        oppdaterteKjeder: MeldeperiodeKjeder,
    ): Meldeperiodebehandlinger? {
        val (erEndret, oppdaterteMeldeperioder) = this
            .fold(false to emptyList<Meldeperiodebehandling>()) { (erEndret, oppdaterteMeldeperioder), meldeperiode ->
                val sisteMeldeperiode = oppdaterteKjeder.hentSisteMeldeperiodeForKjede(meldeperiode.kjedeId)

                if (sisteMeldeperiode.versjon <= meldeperiode.meldeperiode.versjon) {
                    erEndret to oppdaterteMeldeperioder.plus(meldeperiode)
                } else {
                    true to oppdaterteMeldeperioder.plus(meldeperiode.copy(dager = sisteMeldeperiode.tilUtfyltMeldeperiode()))
                }
            }

        return if (erEndret) {
            Meldeperiodebehandlinger(oppdaterteMeldeperioder, null)
        } else {
            null
        }
    }

    init {
        require(
            meldeperioder.zipWithNext().all { (a, b) ->
                a.periode.tilOgMed.isBefore(b.periode.fraOgMed)
            },
        ) { "Meldeperiodene for en behandling må være sortert" }

        if (beregning != null) {
            // Beregningen kan inkludere flere/andre perioder enn behandlingen.
            // Dette kan f.eks. være påfølgende perioder ved korrigering av sykedager.
            // Det kan også være perioder som faller i et hull mellom behandlingens meldeperioder.
            // Det er ok; vi sjekker kun beregningene som gjelder kjedene i denne behandlingen.
            val beregnedeKjedeIder = beregning.beregninger
                .map { it.kjedeId }
                .filter { it in kjedeIder }
                .toSet()

            require(kjedeIder == beregnedeKjedeIder) {
                "Beregningen må omfatte alle kjedene i behandlingen - Forventet $kjedeIder, fant $beregnedeKjedeIder"
            }
        }
    }
}

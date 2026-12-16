package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningKilde
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregning
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.beregning.beregnRammebehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import java.time.LocalDate

/**
 * Beregner utbetalingen på nytt ut fra behandlingen den kommer fra, med vedtakene på saken slik de var rett før vedtaket ble opprettet.
 * Beregningen på utbetalingen leses fra behandlingen, så kontrollen regner ut fra behandlingens grunnlag i stedet for å lese den lagrede beregningen.
 * Gir `null` når behandlingen ikke gir noen beregning.
 */
fun Sak.kontrollberegn(utbetaling: VedtattUtbetaling): Beregning? {
    require(utbetaling.sakId == this.id) {
        "Utbetalingen tilhører en annen sak. ${utbetaling.enkelLoggKontekst}, sakId på saken: ${this.id}"
    }
    val vedtakslisteFørVedtaket = vedtaksliste.opprettetFør(utbetaling.opprettet)

    return when (val kilde = utbetaling.beregningKilde) {
        is BeregningKilde.BeregningKildeMeldekort -> {
            val behandling = requireNotNull(hentMeldekortbehandling(kilde.id)) {
                "Fant ikke meldekortbehandlingen for utbetalingen. ${utbetaling.enkelLoggKontekst}"
            }
            val meldeperioder = requireNotNull(behandling.meldeperioder) {
                "Meldekortbehandlingen for utbetalingen mangler meldeperioder. ${utbetaling.enkelLoggKontekst}"
            }
            vedtakslisteFørVedtaket.beregnMeldekort(
                meldekortIdSomBeregnes = kilde.id,
                meldeperioderSomBeregnes = meldeperioder.meldeperioder.map { it.dager },
                beregningstidspunkt = utbetaling.opprettet,
            )
        }

        is BeregningKilde.BeregningKildeRammebehandling -> {
            val behandling = requireNotNull(hentRammebehandling(kilde.id)) {
                "Fant ikke rammebehandlingen for utbetalingen. ${utbetaling.enkelLoggKontekst}"
            }
            vedtakslisteFørVedtaket.beregnRammebehandling(
                behandling = behandling,
                beregningstidspunkt = utbetaling.opprettet,
            )
        }
    }
}

/**
 * Kontrollberegner alle utbetalingene i kjeden fram til og med [utbetaling], og gir den siste kontrollberegningen av hver meldeperiode.
 * Det er disse meldeperiodene requesten til Hel Ved skal inneholde, også de som kopieres fra tidligere utbetalinger.
 * Gir `null` hvis en av utbetalingene i kjeden ikke gir noen kontrollberegning.
 */
fun Sak.kontrollberegnGjeldendeMeldeperioder(utbetaling: VedtattUtbetaling): List<MeldeperiodeBeregning>? {
    val indeks = utbetalinger.indexOfFirst { it.id == utbetaling.id }
    require(indeks >= 0) {
        "Fant ikke utbetalingen blant utbetalingene på saken. ${utbetaling.enkelLoggKontekst}"
    }
    val gjeldende = mutableMapOf<MeldeperiodeKjedeId, MeldeperiodeBeregning>()
    utbetalinger.take(indeks + 1).forEach { utbetalingIKjeden ->
        val kontrollberegning = kontrollberegn(utbetalingIKjeden) ?: return null
        kontrollberegning.beregninger.forEach { gjeldende[it.kjedeId] = it }
    }
    return gjeldende.values.sortedBy { it.periode.fraOgMed }
}

/**
 * Om [kontrollberegning] har de samme meldeperiodene, med samme ordinære beløp og barnetillegg hver dag, som beregningen.
 * Kontrollen gjelder bare beløpene, så tiltakstype, dagstatus, id-er og beregningstidspunkt sammenlignes ikke.
 */
fun Beregning.stemmerMed(kontrollberegning: Beregning?): Boolean =
    kontrollberegning != null && beløpPerDag() == kontrollberegning.beløpPerDag()

private data class BeløpForDag(
    val kjedeId: MeldeperiodeKjedeId,
    val dato: LocalDate,
    val beløp: Int,
    val beløpBarnetillegg: Int,
)

private fun Beregning.beløpPerDag(): List<BeløpForDag> =
    beregninger.flatMap { meldeperiode ->
        meldeperiode.dager.map { BeløpForDag(meldeperiode.kjedeId, it.dato, it.beløp, it.beløpBarnetillegg) }
    }

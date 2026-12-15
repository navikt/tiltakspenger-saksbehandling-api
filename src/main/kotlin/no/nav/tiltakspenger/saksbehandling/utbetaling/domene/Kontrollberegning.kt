package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningKilde
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.beregning.beregnRammebehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak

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
 * Om [kontrollberegning] har de samme meldeperiodene, dagene og beløpene som beregningen.
 * Id-en til en meldeperiodeberegning lages på nytt ved hver beregning, og beregningstidspunktet kan avvike, så de sammenlignes ikke.
 */
fun Beregning.stemmerMed(kontrollberegning: Beregning?): Boolean =
    kontrollberegning != null &&
        beregninger.size == kontrollberegning.beregninger.size &&
        beregninger.zip(kontrollberegning.beregninger).all { (lagret, kontroll) -> lagret.copy(id = kontroll.id) == kontroll }

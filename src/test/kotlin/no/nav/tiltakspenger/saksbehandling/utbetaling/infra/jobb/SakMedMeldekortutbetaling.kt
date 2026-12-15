package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.leggTilMeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.nySakMedVedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak

/**
 * En sak med ett meldekortvedtak, der utbetalingen stemmer med kontrollberegningen i [SendUtbetalingerJobb].
 */
fun sakMedMeldekortutbetaling(): Pair<Sak, Meldekortvedtak> {
    val clock = TikkendeKlokke()
    val (sak) = nySakMedVedtak(
        clock = clock,
        vedtaksperiode = Periode(31.desember(2024), 30.juni(2025)),
    ).first.genererMeldeperioder(clock)
    val sakMedMeldekort = sak.leggTilMeldekortBehandletAutomatisk(
        clock = clock,
        periode = sak.meldeperiodeKjeder.first().periode,
    ).first
    return sakMedMeldekort to sakMedMeldekort.meldekortvedtaksliste.single()
}

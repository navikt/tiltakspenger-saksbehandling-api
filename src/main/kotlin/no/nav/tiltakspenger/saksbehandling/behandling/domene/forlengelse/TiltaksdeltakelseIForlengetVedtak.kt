package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.leggSammen
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/**
 * En tiltaksdeltakelse som er innvilget i vedtaket en forlengelse forlenger.
 *
 * @param innvilgetIVedtaket Periodene tiltaksdeltakelsen er innvilget for i vedtaket og fortsatt er gjeldende i slutten av vedtaket.
 * Overlapper forlengelsen disse periodene, videreføres de uendret i forlengelsen.
 * @param forlengesFraOgMed Dagen etter at tiltaksdeltakelsen sist var innvilget i vedtaket.
 * Tiltaksdeltakelsen forlenges sammenhengende fra og med denne dagen, også når dagen er innenfor vedtaket.
 * @param kanForlenges Om tiltaksdeltakelsen i saksopplysningene kan innvilges og varer [forlengesFraOgMed].
 * En deltakelse som for eksempel er feilregistrert eller ikke lenger aktuell, kan ikke forlenges selv om datoene dekker forlengelsen.
 */
data class TiltaksdeltakelseIForlengetVedtak(
    val internDeltakelseId: TiltaksdeltakerId,
    val innvilgetIVedtaket: List<Periode>,
    val forlengesFraOgMed: LocalDate,
    val kanForlenges: Boolean,
)

/**
 * Tiltaksdeltakelsene i vedtaket [forlenger] forlenger, slik de er i saksopplysningene til forlengelsen.
 * Se [tiltaksdeltakelserIForlengetVedtak].
 *
 * Forlengelsen kan bare omgjøre den sammenhengende innvilgede perioden i slutten av vedtaket, som fortsatt er gjeldende.
 * Etter at forlengelsen er iverksatt, er ikke slutten av vedtaket lenger gjeldende, og da gis periodene i vedtaket uten denne begrensningen.
 */
fun Sak.tiltaksdeltakelserIForlengetVedtak(
    forlenger: ForlengerRammevedtak,
    saksopplysninger: Saksopplysninger,
): List<TiltaksdeltakelseIForlengetVedtak> {
    val vedtak = hentRammevedtakForId(forlenger.rammevedtakId)
    return vedtak.innvilgelsesperioder!!.tiltaksdeltakelserIForlengetVedtak(
        gjeldendeSlutt = vedtak.gjeldendeInnvilgetPerioder.lastOrNull { it.tilOgMed == forlenger.sisteInnvilgedeDag },
        saksopplysninger = saksopplysninger,
    )
}

/**
 * Tiltaksdeltakelsene i innvilgelsesperiodene til vedtaket som forlenges, sortert etter når de sist var innvilget i vedtaket, slik at deltakelsen fra slutten av vedtaket kommer først.
 *
 * Hver tiltaksdeltakelse kan forlenges fra dagen etter at den sist var innvilget i vedtaket, selv om vedtaket varer lenger for andre tiltaksdeltakelser.
 * Forlengelsen kan likevel ikke starte før [gjeldendeSlutt], og periodene i vedtaket avgrenses til den.
 *
 * @param gjeldendeSlutt Den sammenhengende innvilgede perioden i slutten av vedtaket, som fortsatt er gjeldende og kan omgjøres av forlengelsen.
 * Er null når slutten av vedtaket ikke lenger er gjeldende, og da avgrenses ingenting.
 */
fun Innvilgelsesperioder.tiltaksdeltakelserIForlengetVedtak(
    gjeldendeSlutt: Periode?,
    saksopplysninger: Saksopplysninger,
): List<TiltaksdeltakelseIForlengetVedtak> {
    val perioderMedVerdi = periodisering.perioderMedVerdi
    return perioderMedVerdi
        .sortedByDescending { it.periode.tilOgMed }
        .flatMap { (verdi) -> verdi.tiltaksdeltakelser.map { it.internDeltakelseId } }
        .distinct()
        .map { internDeltakelseId ->
            val innvilget = perioderMedVerdi
                .filter { (verdi) -> verdi.tiltaksdeltakelser.any { it.internDeltakelseId == internDeltakelseId } }
                .map { it.periode }
                .leggSammen()
            val dagenEtterInnvilget = innvilget.last().tilOgMed.plusDays(1)
            val forlengesFraOgMed = when (gjeldendeSlutt) {
                null -> dagenEtterInnvilget
                else -> maxOf(dagenEtterInnvilget, gjeldendeSlutt.fraOgMed)
            }
            TiltaksdeltakelseIForlengetVedtak(
                internDeltakelseId = internDeltakelseId,
                innvilgetIVedtaket = when (gjeldendeSlutt) {
                    null -> innvilget
                    else -> innvilget.mapNotNull { it.overlappendePeriode(gjeldendeSlutt) }
                },
                forlengesFraOgMed = forlengesFraOgMed,
                kanForlenges = saksopplysninger.getTiltaksdeltakelse(internDeltakelseId)
                    ?.let { it.kanInnvilges && it.lukketPeriode?.inneholder(forlengesFraOgMed) == true } == true,
            )
        }
}

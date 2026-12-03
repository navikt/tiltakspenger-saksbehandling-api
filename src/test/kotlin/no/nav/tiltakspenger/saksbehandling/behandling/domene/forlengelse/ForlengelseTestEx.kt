package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/** Tiltaksdeltakelsen på siste innvilgede dag i vedtaket forlengelsen [behandlingId] forlenger. */
fun Sak.tiltaksdeltakelsenSomForlenges(behandlingId: RammebehandlingId): TiltaksdeltakerId {
    val forlenger = (hentRammebehandling(behandlingId)!!.resultat as Revurderingsresultat.Forlengelse).forlenger
    return hentRammevedtakForId(forlenger.rammevedtakId).valgteTiltaksdeltakelser!!
        .hentVerdiForDag(forlenger.sisteInnvilgedeDag)!!
        .single()
        .internDeltakelseId
}

/** Antall dager per meldeperiode på siste innvilgede dag i vedtaket forlengelsen [behandlingId] forlenger. */
fun Sak.antallDagerIVedtaketSomForlenges(behandlingId: RammebehandlingId): AntallDagerForMeldeperiode {
    val forlenger = (hentRammebehandling(behandlingId)!!.resultat as Revurderingsresultat.Forlengelse).forlenger
    return hentRammevedtakForId(forlenger.rammevedtakId).antallDagerPerMeldeperiode!!
        .hentVerdiForDag(forlenger.sisteInnvilgedeDag)!!
}

/**
 * Antall dager i vedtaket forlengelsen [behandlingId] forlenger, for hele forlengelsen til og med [tilOgMed].
 * Er [tilOgMed] før forlengelsen starter, gjelder antall dager bare første dag i forlengelsen, slik at det er til og med-datoen som avvises.
 */
fun Sak.antallDagerForHeleForlengelsen(
    behandlingId: RammebehandlingId,
    tilOgMed: LocalDate,
): List<PeriodeMedVerdi<AntallDagerForMeldeperiode>> {
    val forlengesFraOgMed = (hentRammebehandling(behandlingId)!!.resultat as Revurderingsresultat.Forlengelse).forlenger.forlengesFraOgMed
    return listOf(
        PeriodeMedVerdi(
            verdi = antallDagerIVedtaketSomForlenges(behandlingId),
            periode = forlengesFraOgMed til maxOf(tilOgMed, forlengesFraOgMed),
        ),
    )
}

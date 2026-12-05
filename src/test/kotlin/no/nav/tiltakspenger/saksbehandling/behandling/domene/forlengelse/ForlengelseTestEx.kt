package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periode.toDTO
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.AntallDagerPerMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelseForTiltakDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperiodeForTiltakDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperioderDTO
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
 * Innvilgelsesperiodene for forlengelsen [behandlingId], der hver av [tiltaksdeltakelser] forlenges fra dagen etter vedtaket til og med sin egen dato.
 *
 * Periodene for hver tiltaksdeltakelse deles ved grensene for antall dager, siden hver grense for antall dager også må være en grense for en tiltaksdeltakelse.
 *
 * @param antallDagerPerMeldeperiode Null betyr antall dager på siste innvilgede dag i vedtaket som forlenges, for hele forlengelsen.
 */
fun Sak.innvilgelsesperioderForForlengelse(
    behandlingId: RammebehandlingId,
    tiltaksdeltakelser: List<Pair<TiltaksdeltakerId, LocalDate>>,
    antallDagerPerMeldeperiode: List<PeriodeMedVerdi<AntallDagerForMeldeperiode>>? = null,
): InnvilgelsesperioderDTO {
    val forlengesFraOgMed = (hentRammebehandling(behandlingId)!!.resultat as Revurderingsresultat.Forlengelse).forlenger.forlengesFraOgMed
    val antallDager = antallDagerPerMeldeperiode ?: listOf(
        PeriodeMedVerdi(
            verdi = antallDagerIVedtaketSomForlenges(behandlingId),
            periode = forlengesFraOgMed til tiltaksdeltakelser.maxOf { it.second },
        ),
    )
    return InnvilgelsesperioderDTO(
        tiltak = tiltaksdeltakelser.map { (id, tilOgMed) ->
            InnvilgelseForTiltakDTO(
                internDeltakelseId = id.toString(),
                perioder = antallDager
                    .mapNotNull { it.periode.overlappendePeriode(forlengesFraOgMed til tilOgMed) }
                    .map { InnvilgelsesperiodeForTiltakDTO(it.toDTO()) },
            )
        },
        antallDagerPerMeldeperiode = antallDager.map {
            AntallDagerPerMeldeperiodeDTO(periode = it.periode.toDTO(), antallDagerPerMeldeperiode = it.verdi.value)
        },
    )
}

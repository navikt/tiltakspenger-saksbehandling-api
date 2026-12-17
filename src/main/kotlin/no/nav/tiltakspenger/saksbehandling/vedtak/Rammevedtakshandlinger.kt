package no.nav.tiltakspenger.saksbehandling.vedtak

import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengerRammevedtak

/*
 * Reglene for hvilke handlinger som kan utføres på et rammevedtak.
 * Domenet håndhever dem når en revurdering startes eller konverteres, og [finnGyldigeKommandoer] bygger kommandoene til frontend på dem.
 */

/**
 * Sann når vedtaket har en gjeldende innvilget periode.
 * Domenet håndhever stans per sak og ikke per vedtak, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando.Stans.utledStansperiode].
 */
fun Rammevedtak.kanStanses(): Boolean = gjeldendeInnvilgetPerioder.isNotEmpty()

/**
 * Sann når vedtaket har en gjeldende innvilget periode.
 * Opphøret startes som en omgjøring av vedtaket, se [kanOmgjøres].
 * Perioden som opphøres håndheves per sak og ikke per vedtak når omgjøringen oppdateres.
 */
fun Rammevedtak.kanOpphøres(): Boolean = gjeldendeInnvilgetPerioder.isNotEmpty()

/**
 * Sann når vedtaket er gjeldende, helt eller delvis.
 * Avslag er aldri gjeldende, og kan derfor ikke omgjøres.
 */
fun Rammevedtak.kanOmgjøres(): Boolean = erGjeldende

/**
 * Forlengelsen av vedtaket med [vedtakId] slik den kan startes nå, eller null når vedtaket ikke kan forlenges.
 * Kaster hvis vedtaket ikke finnes i lista.
 * Et vedtak kan forlenges når det fortsatt er innvilget helt frem til slutten av vedtaksperioden, og forlengelsen kan dekke dagen etter, se [forlengelsenKanDekke].
 * Avslag, stans og opphør kan derfor ikke forlenges.
 * Det kan heller ikke vedtak der slutten er stanset, opphørt eller omgjort av et senere vedtak.
 */
fun Rammevedtaksliste.forlengelseAv(vedtakId: VedtakId): ForlengerRammevedtak? {
    val vedtak = hentRammevedtakForId(vedtakId)
    val sisteInnvilgedeDag = vedtak.innvilgelsesperioder?.tilOgMed ?: return null
    if (vedtak.periode.tilOgMed != sisteInnvilgedeDag) return null
    if (vedtak.gjeldendeInnvilgetPerioder.lastOrNull()?.tilOgMed != sisteInnvilgedeDag) return null

    val forlengesFraOgMed = sisteInnvilgedeDag.plusDays(1)
    if (!forlengelsenKanDekke(vedtak, forlengesFraOgMed til forlengesFraOgMed)) return null

    return ForlengerRammevedtak(rammevedtakId = vedtak.id, forlengesFraOgMed = forlengesFraOgMed)
}

/**
 * Sann når en forlengelse av [forlenget] kan dekke hele [periode].
 * Forlengelsen kan omgjøre slutten av [forlenget], og en stans eller et opphør av andre tiltaksdeltakelser enn dem [forlenget] innvilger.
 * Den kan ikke dekke dager et annet vedtak innvilger.
 * Den kan heller ikke dekke dager der en av tiltaksdeltakelsene i [forlenget] har vært innvilget i et vedtak, siden stansen eller opphøret da også gjelder dem.
 * Den kan heller ikke dekke dager [forlenget] selv opphører etter siste innvilgede dag.
 */
fun Rammevedtaksliste.forlengelsenKanDekke(forlenget: Rammevedtak, periode: Periode): Boolean {
    val innvilgelsesperioder = forlenget.innvilgelsesperioder!!
    val sisteInnvilgedeDag = innvilgelsesperioder.tilOgMed
    if (forlenget.periode.tilOgMed > sisteInnvilgedeDag && periode.overlapperMed(sisteInnvilgedeDag.plusDays(1) til forlenget.periode.tilOgMed)) {
        return false
    }

    val andreVedtak = tidslinje.krymp(periode).perioderMedVerdi.filter { it.verdi.id != forlenget.id }
    if (andreVedtak.isEmpty()) return true
    if (andreVedtak.any { innvilgetTidslinje.overlapper(it.periode) }) return false

    val tiltaksdeltakelser = innvilgelsesperioder.valgteTiltaksdeltagelser.verdier
        .flatMap { deltakelser -> deltakelser.map { it.internDeltakelseId } }
        .toSet()
    return vedtakUtenAvslag.none { vedtak ->
        vedtak.innvilgelsesperioder?.periodisering?.perioderMedVerdi.orEmpty().any { (verdi, innvilget) ->
            verdi.tiltaksdeltakelser.any { it.internDeltakelseId in tiltaksdeltakelser } &&
                andreVedtak.any { it.periode.overlapperMed(innvilget) }
        }
    }
}

package no.nav.tiltakspenger.saksbehandling.vedtak

import no.nav.tiltakspenger.libs.common.VedtakId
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
 * Et vedtak kan forlenges når det fortsatt er innvilget helt frem til slutten av vedtaksperioden, og dagen etter ikke dekkes av et annet vedtak.
 * Avslag, stans og opphør kan derfor ikke forlenges.
 * Det kan heller ikke vedtak der slutten er stanset, opphørt eller omgjort av et senere vedtak.
 */
fun Rammevedtaksliste.forlengelseAv(vedtakId: VedtakId): ForlengerRammevedtak? {
    val vedtak = hentRammevedtakForId(vedtakId)
    val sisteInnvilgedeDag = vedtak.innvilgelsesperioder?.tilOgMed ?: return null
    if (vedtak.periode.tilOgMed != sisteInnvilgedeDag) return null
    if (vedtak.gjeldendeInnvilgetPerioder.lastOrNull()?.tilOgMed != sisteInnvilgedeDag) return null

    val forlengesFraOgMed = sisteInnvilgedeDag.plusDays(1)
    if (tidslinje.overlapper(forlengesFraOgMed til forlengesFraOgMed)) return null

    return ForlengerRammevedtak(rammevedtakId = vedtak.id, forlengesFraOgMed = forlengesFraOgMed)
}

package no.nav.tiltakspenger.saksbehandling.vedtak

import arrow.core.toNonEmptyListOrThrow

/**
 * 0, 1 eller flere lovlige kommandoer man kan utføre på et rammevedtak.
 */
data class Rammevedtakskommandoer(
    val value: Set<Rammevedtakskommando>,
) : Set<Rammevedtakskommando> by value

/**
 * Kommandoene saksbehandler kan utføre på [vedtak], til visning i frontend.
 * Kommandoene bygger på reglene i `Rammevedtakshandlinger.kt`, og domenet skal bruke reglene direkte i stedet for kommandoene.
 */
fun Rammevedtaksliste.finnGyldigeKommandoer(vedtak: Rammevedtak): Rammevedtakskommandoer {
    return Rammevedtakskommandoer(
        setOfNotNull(
            vedtak.gyldigStanskommando(),
            vedtak.gyldigOmgjøringskommando(),
            vedtak.gyldigOpphørskommando(),
            gyldigForlengelseskommando(vedtak),
        ),
    )
}

/**
 * Hvis det er flere gjeldende innvilgede perioder (hull), støtter vi bare å stanse den siste.
 * Merk at til og med-verdien ikke kan styres av saksbehandler.
 * Saksbehandler kan kun velge fra og med-dato, og stanses alltid ut hele den gjeldende innvilgede vedtaksperioden.
 */
private fun Rammevedtak.gyldigStanskommando(): Rammevedtakskommando.Stans? {
    if (!kanStanses()) return null
    val sisteInnvilgedePeriode = gjeldendeInnvilgetPerioder.last()
    return Rammevedtakskommando.Stans(
        tidligsteFraOgMedDato = sisteInnvilgedePeriode.fraOgMed,
        tvungenStansTilOgMedDato = sisteInnvilgedePeriode.tilOgMed,
    )
}

private fun Rammevedtak.gyldigOmgjøringskommando(): Rammevedtakskommando.Omgjør? {
    if (!kanOmgjøres()) return null
    return Rammevedtakskommando.Omgjør(perioderSomKanOmgjøres = gjeldendePerioder.toNonEmptyListOrThrow())
}

private fun Rammevedtak.gyldigOpphørskommando(): Rammevedtakskommando.Opphør? {
    if (!kanOpphøres()) return null
    return Rammevedtakskommando.Opphør(innvilgelsesperioder = gjeldendeInnvilgetPerioder.toNonEmptyListOrThrow())
}

private fun Rammevedtaksliste.gyldigForlengelseskommando(vedtak: Rammevedtak): Rammevedtakskommando.Forleng? {
    return forlengelseAv(vedtak.id)?.let { Rammevedtakskommando.Forleng(forlengesFraOgMed = it.forlengesFraOgMed) }
}

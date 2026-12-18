package no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger

/**
 * Rettighetsperiodene og søknadene om dagpenger som dp-datadeling har for en person.
 */
data class Dagpengeopplysninger(
    val perioder: List<Dagpengeperiode>,
    val søknader: List<Dagpengesøknad>,
)

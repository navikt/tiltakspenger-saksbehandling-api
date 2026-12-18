package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import arrow.atomic.Atomic
import arrow.core.Either
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeopplysninger
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.DagpengerKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad

/**
 * Svarer med tom liste til en test har seedet dagpengeperioder eller dagpengesøknader for fnr-et med [leggTilDagpengeperioder] og [leggTilDagpengesøknader].
 *
 * Merk at faken ikke filtrerer på perioden den blir spurt om.
 */
class DagpengerFakeKlient : DagpengerKlient {
    private val perioderPerFnr = Atomic(mutableMapOf<Fnr, List<Dagpengeperiode>>())
    private val søknaderPerFnr = Atomic(mutableMapOf<Fnr, List<Dagpengesøknad>>())

    override suspend fun hentDagpenger(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, Dagpengeopplysninger> {
        return Either.Right(
            Dagpengeopplysninger(
                perioder = perioderPerFnr.get()[fnr] ?: emptyList(),
                søknader = søknaderPerFnr.get()[fnr] ?: emptyList(),
            ),
        )
    }

    /** Registrerer dagpengeperiodene faken skal svare med for [fnr]. */
    fun leggTilDagpengeperioder(fnr: Fnr, perioder: List<Dagpengeperiode>) {
        perioderPerFnr.get()[fnr] = perioder
    }

    /** Registrerer dagpengesøknadene faken skal svare med for [fnr]. */
    fun leggTilDagpengesøknader(fnr: Fnr, søknader: List<Dagpengesøknad>) {
        søknaderPerFnr.get()[fnr] = søknader
    }
}

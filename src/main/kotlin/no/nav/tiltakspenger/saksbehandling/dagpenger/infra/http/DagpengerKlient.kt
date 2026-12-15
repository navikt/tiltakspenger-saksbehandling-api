package no.nav.tiltakspenger.saksbehandling.dagpenger.infra.http

import arrow.core.Either
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengesøknad

interface DagpengerKlient {
    /** Gir periodene bruker har rett til dagpenger som overlapper [periode]. */
    suspend fun hentDagpengeperioder(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Dagpengeperiode>>

    /**
     * Gir alle søknadene bruker har om dagpenger i ny dagpengeløsning, uansett periode.
     * Søknader i Arena er ikke med.
     */
    suspend fun hentDagpengesøknader(
        fnr: Fnr,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Dagpengesøknad>>
}

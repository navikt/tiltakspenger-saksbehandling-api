package no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger

import arrow.core.Either
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeopplysninger

interface DagpengerKlient {
    /**
     * Gir rettighetsperiodene som overlapper [periode], inkludert pauser uten rett, og alle søknadene uansett periode.
     * Foreløpig kommer begge deler bare fra ny dagpengeløsning, ikke fra Arena.
     */
    suspend fun hentDagpenger(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, Dagpengeopplysninger>
}

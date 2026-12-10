package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Svarer med tom liste til en test har lagt inn ytelser med [leggTilYtelser] eller feil med [leggTilFeil] for fødselsnummeret.
 * Faken tar vare på oppslagene (i den rekkefølgen) den mottar, og filtrerer ikke på perioden.
 */
class UngSakFakeKlient : UngSakKlient {
    private val svarPerFnr = ConcurrentHashMap<Fnr, Either<HttpKlientError, List<Ytelse>>>()
    private val mottatteOppslag = CopyOnWriteArrayList<Oppslag>()

    data class Oppslag(
        val ident: Fnr,
        val periode: Periode,
    )

    val oppslag: List<Oppslag> get() = mottatteOppslag.toList()

    override suspend fun hentYtelserFraUngSak(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Ytelse>> {
        mottatteOppslag.add(Oppslag(ident = fnr, periode = periode))
        return svarPerFnr[fnr] ?: emptyList<Ytelse>().right()
    }

    fun leggTilYtelser(fnr: Fnr, ytelser: List<Ytelse>) {
        svarPerFnr[fnr] = ytelser.right()
    }

    fun leggTilFeil(fnr: Fnr, feil: HttpKlientError) {
        svarPerFnr[fnr] = feil.left()
    }
}

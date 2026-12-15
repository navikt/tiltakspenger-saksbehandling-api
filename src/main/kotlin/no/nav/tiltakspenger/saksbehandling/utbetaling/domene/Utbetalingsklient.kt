package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import arrow.core.Either
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.Ulid
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.common.personopplysning.Stedsinformasjon
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.rawResponseString
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.MeldeperiodeKjeder

interface Utbetalingsklient {
    /**
     * @param requestJson Requesten til Hel Ved på versjon 2, som sendes uendret.
     * Den lages og kontrolleres av den som kaller, slik at det er den kontrollerte requesten som sendes.
     */
    suspend fun iverksett(
        requestJson: String,
        correlationId: CorrelationId,
    ): Either<KunneIkkeUtbetale, SendtUtbetaling>

    suspend fun hentUtbetalingsstatus(
        utbetaling: UtbetalingDetSkalHentesStatusFor,
    ): Either<HttpKlientError, Utbetalingsstatus>

    suspend fun simuler(
        sakId: SakId,
        saksnummer: Saksnummer,
        behandlingId: Ulid,
        fnr: Fnr,
        saksbehandler: String,
        beregning: Beregning,
        brukersNavkontor: Navkontor,
        kanSendeInnHelgForMeldekort: Boolean,
        forrigeUtbetalingJson: String?,
        forrigeUtbetalingId: UtbetalingId?,
        meldeperiodeKjeder: MeldeperiodeKjeder,
    ): Either<KunneIkkeSimulere, SimuleringMedMetadata>

    /**
     * Ber Hel Ved videreføre alle kjedene i saken på [Oppdragsversjon.V3].
     * Hel Ved svarer OK også når saken allerede er migrert.
     */
    suspend fun migrerTilOppdragsversjon3(
        saksnummer: Saksnummer,
    ): Either<HttpKlientError, Unit>
}

sealed interface UtbetalingResponse {
    /**
     * Payloaden vi selv bygde.
     * Den finnes uansett utfall — også når kallet aldri ble sendt — så den er aldri null.
     */
    val request: String
    val response: String?
    val responseStatus: Int?
}

/**
 * @param request Payloaden vi selv bygde og sendte til helved.
 * Ikke noe [feil] vet om, derfor eget felt.
 * Persisteres for notoritet.
 * @param feil Underliggende HTTP-feil fra httpklient. [response] og [responseStatus] utledes herfra (persisteres for notoritet); brukes også til feillogging i kallende service.
 */
class KunneIkkeUtbetale(
    override val request: String,
    val feil: HttpKlientError,
) : UtbetalingResponse {
    override val response: String? get() = feil.rawResponseString
    override val responseStatus: Int? get() = feil.metadata.statusCode
}

/**
 * @param alleredeMottattTidligere `true` når utsjekk svarte at den hadde mottatt akkurat denne iverksettingen fra før (dedup, typisk fordi et tidligere forsøk lyktes uten at vi fikk registrert det).
 * Behandles som vanlig suksess; flagget finnes kun så kallere kan logge at dette skjedde uten å kjenne HTTP-kontrakten.
 */
data class SendtUtbetaling(
    override val request: String,
    override val response: String,
    override val responseStatus: Int,
    val alleredeMottattTidligere: Boolean,
) : UtbetalingResponse

/**
 * Utbetalingen er produsert på Kafka til Hel Ved ([Oppdragsversjon.V3]).
 * Hel Ved svarer ikke synkront, så status kommer senere på et eget topic.
 * Maskerer [request] i [toString] fordi rå utbetalingspayload inneholder personopplysninger.
 * @param request Meldingen vi produserte, som persisteres for notoritet og som grunnlag for neste utbetaling i saken.
 */
data class ProdusertUtbetaling(
    override val request: String,
) : UtbetalingResponse,
    Stedsinformasjon {
    override val response: String? = null
    override val responseStatus: Int? = null

    override fun begrunnelse(): String =
        "Rå utbetalingspayload til Hel Ved inneholder fødselsnummer, utbetalingsbeløp og betalende enhet for bruker."

    override fun toString(): String = "ProdusertUtbetaling(request=*****)"
}

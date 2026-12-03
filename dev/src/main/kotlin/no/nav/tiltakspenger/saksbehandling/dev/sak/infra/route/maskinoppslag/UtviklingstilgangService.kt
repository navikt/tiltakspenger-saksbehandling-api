package no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import no.nav.tiltakspenger.libs.common.GenerellSystembrukerrolle
import no.nav.tiltakspenger.libs.common.GenerellSystembrukerroller
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksbehandlerroller
import no.nav.tiltakspenger.libs.httpklient.loggFeil
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.Simuleringsaktør
import no.nav.tiltakspenger.saksbehandling.infra.route.RutetilgangService
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SakDTO
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.tilUsladdetSakDTO
import no.nav.tiltakspenger.saksbehandling.saksbehandler.EntraProxyClient
import no.nav.tiltakspenger.saksbehandling.saksbehandler.KanIkkeHenteGrupper
import java.time.Clock

/**
 * Testbrukeren et maskinkall opptrer som når kallet ikke oppgir `testident`.
 * Teamet har kontroll på rollene til denne testbrukeren i Entra.
 */
const val STANDARD_TESTIDENT = "Z994144"

private val navIdentformat = Regex("[A-Z][0-9]{6}")

private val logger = KotlinLogging.logger {}

private object TommeScopes :
    GenerellSystembrukerroller<GenerellSystembrukerrolle>,
    Set<GenerellSystembrukerrolle> by emptySet() {
    override val value: Set<GenerellSystembrukerrolle> = emptySet()
}

/**
 * Tilgang i utviklingsimaget: Et verifisert maskinkall opptrer som en testbruker med rollene fra Entra.
 * Alle andre kall går til [saksbehandlertilgang].
 */
class UtviklingstilgangService(
    private val saksbehandlertilgang: RutetilgangService,
    private val auditService: AuditService,
    private val clock: Clock,
    private val entraProxyClient: EntraProxyClient,
) : RutetilgangService {

    override suspend fun saksoppslagsaktør(call: ApplicationCall): Either<Pair<HttpStatusCode, ErrorJson>, Saksbehandler> {
        if (!call.erVerifisertMaskin()) return saksbehandlertilgang.saksoppslagsaktør(call)
        return call.testaktør()
    }

    override suspend fun saksoppslag(call: ApplicationCall, aktør: Saksbehandler, sak: Sak): SakDTO {
        if (!call.erVerifisertMaskin()) return saksbehandlertilgang.saksoppslag(call, aktør, sak)
        auditService.logMedBrukerId(
            brukerId = sak.fnr,
            navIdent = aktør.klientId,
            action = AuditLogEvent.Action.ACCESS,
            correlationId = call.correlationId(),
            contextMessage = "Maskin henter hele saken til brukeren",
        )
        val svar = sak.tilUsladdetSakDTO(aktør, clock)
        loggMaskinoppslag(operasjon = "saksoppslag", klientId = aktør.klientId, testaktør = aktør)
        return svar
    }

    override suspend fun simuleringsaktør(call: ApplicationCall): Either<Pair<HttpStatusCode, ErrorJson>, Simuleringsaktør> {
        if (!call.erVerifisertMaskin()) return saksbehandlertilgang.simuleringsaktør(call)
        return call.testaktør().map { Simuleringsaktør(saksbehandler = it, auditident = it.klientId) }
    }

    override suspend fun krevPersontilgangForSimulering(call: ApplicationCall, aktør: Simuleringsaktør, sakId: SakId) {
        if (!call.erVerifisertMaskin()) saksbehandlertilgang.krevPersontilgangForSimulering(call, aktør, sakId)
    }

    /**
     * Saksbehandleren et maskinkall opptrer som, med rollene testbrukeren har i Entra.
     * Kalleren kan oppgi en Nav-ident som `testident`, ellers brukes [STANDARD_TESTIDENT].
     * Identen slås alltid opp i Entra før prodkoden kalles, og systemidenten `tp-sak` stoppes av identformatet.
     */
    private suspend fun ApplicationCall.testaktør(): Either<Pair<HttpStatusCode, ErrorJson>, Saksbehandler> = either {
        val klientId = maskinensKlientId().bind()

        val testident = (request.queryParameters.getAll("testident") ?: listOf(STANDARD_TESTIDENT)).singleOrNull()
        ensure(testident != null && navIdentformat.matches(testident)) {
            HttpStatusCode.BadRequest to ErrorJson(
                melding = "Oppgi høyst én testident, som en Nav-ident med én stor bokstav og seks sifre.",
                kode = "ugyldig_testident",
            )
        }

        val grupper = entraProxyClient.hentGrupper(testident).mapLeft { feil ->
            when (feil) {
                is KanIkkeHenteGrupper.KallFeilet -> feil.httpKlientError.loggFeil(
                    logger = logger,
                    operasjon = "henting av grupper fra entra-proxy",
                    kontekst = "Skulle finne rollene til testidenten i et maskinoppslag",
                )
            }
            HttpStatusCode.InternalServerError to ErrorJson(melding = "Kunne ikke hente rollene til testidenten.", kode = "kunne_ikke_hente_roller")
        }.bind()
        val gruppeIder = grupper.map { it.id.toString() }.toSet()
        val roller = autoriserteBrukerroller().filter { it.objectId in gruppeIder }.map { it.name }
        ensure(roller.isNotEmpty()) {
            HttpStatusCode.Forbidden to ErrorJson(melding = "Testidenten har ingen av appens roller.", kode = "ingen_tilgang")
        }

        Saksbehandler(
            navIdent = testident,
            brukernavn = testident,
            epost = "",
            roller = Saksbehandlerroller(roller),
            klientId = klientId,
            klientnavn = "",
            scopes = TommeScopes,
        )
    }
}

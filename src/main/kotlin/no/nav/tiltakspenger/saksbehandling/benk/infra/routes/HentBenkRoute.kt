package no.nav.tiltakspenger.saksbehandling.benk.infra.routes

import arrow.core.Either
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.request.receiveText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.json.deserialize
import no.nav.tiltakspenger.libs.ktor.common.respond500InternalServerError
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkBehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFane
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMineSortering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkPaginering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkResponsMedTilgang
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkResponsUtenTilgang
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentBenkKommando
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentMineKommando
import no.nav.tiltakspenger.saksbehandling.benk.domene.KunneIkkeHenteBenk
import no.nav.tiltakspenger.saksbehandling.benk.domene.tilSortering
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkBehandlingsstatusDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkBeskyttelseDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkFaneDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkKlagebehandlingResultatDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkKlagebehandlingStatusDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkMeldekortInnsendingstypeDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkMeldekortKategoriDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkRevurderingResultatDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkSøknadsbehandlingResultatDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkSøknadstypeDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkTilbakekrevingKildeDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.BenkTilbakekrevingStatusDTO
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.tilDomene
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto.toDTO
import no.nav.tiltakspenger.saksbehandling.benk.service.BenkService
import no.nav.tiltakspenger.saksbehandling.infra.route.Standardfeil
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.route.kanSeBenken
import no.nav.tiltakspenger.saksbehandling.infra.route.loggOgSvarFeil
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingBehandling

private const val PATH = "/benk"

private const val FEIL_UGYLDIGE_FILTERVERDIER = "Noen av filterverdiene kunne ikke tolkes, så standardvisningen brukes"
private const val FEIL_UKJENT_FANE = "Fanen finnes ikke, så søknadsfanen vises"

private val logger = KotlinLogging.logger {}

/**
 * Benk v2.
 *
 * Én rute per fane, og hvert kall svarer med fanen pluss antallet i alle fanene.
 * Frontenden trenger begge deler for å tegne siden, og ville ellers måtte gjøre to kall for hvert fanebytte.
 *
 * Fanen ligger i url-en, og filterverdiene er typede enums i bodyen.
 * Begge kommer fra en url brukeren kan redigere, så en skrivefeil skal gi en standardvisning med `error` satt i responsen — ikke en 400 og en tom side.
 */
fun Route.hentBenkRoute(
    benkService: BenkService,
) {
    val tomRespons = benkService.tomRespons()

    suspend fun RoutingContext.svarMedSøknader(body: HentSøknaderBody, error: String?, saksbehandler: Saksbehandler, token: String) {
        val respons = benkService.hentSøknader(body.tilKommando(saksbehandler, call.correlationId()), token)
        svarMedBenk(respons, BenkFane.SØKNADER, saksbehandler, error)
    }

    listOf(PATH, "$PATH/soknader").forEach { sti ->
        post(sti) {
            logger.debug { "Mottatt post-request på $PATH/soknader" }
            val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
            val (body, error) = call.parseBodyEllerDefault(HentSøknaderBody())
            svarMedSøknader(body, error, saksbehandler, token)
        }
    }
    post("$PATH/revurderinger") {
        logger.debug { "Mottatt post-request på $PATH/revurderinger" }
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        val (body, error) = call.parseBodyEllerDefault(HentRevurderingerBody())
        val respons = benkService.hentRevurderinger(body.tilKommando(saksbehandler, call.correlationId()), token)
        svarMedBenk(respons, BenkFane.REVURDERINGER, saksbehandler, error)
    }
    post("$PATH/meldekort") {
        logger.debug { "Mottatt post-request på $PATH/meldekort" }
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        val (body, error) = call.parseBodyEllerDefault(HentMeldekortBody())
        val respons = benkService.hentMeldekort(body.tilKommando(saksbehandler, call.correlationId()), token)
        svarMedBenk(respons, BenkFane.MELDEKORT, saksbehandler, error)
    }
    post("$PATH/klage") {
        logger.debug { "Mottatt post-request på $PATH/klage" }
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        val (body, error) = call.parseBodyEllerDefault(HentKlageBody())
        val respons = benkService.hentKlager(body.tilKommando(saksbehandler, call.correlationId()), token)
        svarMedBenk(respons, BenkFane.KLAGE, saksbehandler, error)
    }
    post("$PATH/tilbakekreving") {
        logger.debug { "Mottatt post-request på $PATH/tilbakekreving" }
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        val (body, error) = call.parseBodyEllerDefault(HentTilbakekrevingBody())
        val respons = benkService.hentTilbakekrevinger(body.tilKommando(saksbehandler, call.correlationId()), token)
        svarMedBenk(respons, BenkFane.TILBAKEKREVING, saksbehandler, error)
    }
    post("$PATH/mine") {
        logger.debug { "Mottatt post-request på $PATH/mine" }
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        val (body, bodyError) = call.parseBodyEllerDefault(HentMineBody())
        val (kommando, error) = body.tilKommando(saksbehandler, call.correlationId(), bodyError)
        benkService.hentMine(kommando, token).fold(
            ifLeft = { svarMedFeil(it, BenkFane.MINE) },
            ifRight = { call.respondJson(value = it.toDTO(saksbehandler, error)) },
        )
    }

    // Catch-all for feilskrevne faner i url-en — svarer med søknadsfanen og error satt.
    post("$PATH/{...}") {
        val (saksbehandler, token) = autentiserMedBenktilgang(tomRespons) ?: return@post
        svarMedSøknader(HentSøknaderBody(), FEIL_UKJENT_FANE, saksbehandler, token)
    }
}

private fun HentSøknaderBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId) = HentBenkKommando(
    filtrering = BenkSøknaderFiltrering(
        status = filters.status?.tilDomene(),
        søknadstype = filters.søknadstype?.tilDomene(),
        resultat = filters.resultat?.tilDomene(),
        saksbehandler = filters.saksbehandler,
        skjulPåVent = filters.skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = filters.skjulEgneTilBeslutning,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
    ),
    sortering = sortering.tilSøknaderSortering(),
    paginering = BenkPaginering.fra(side),
    saksbehandler = saksbehandler,
    correlationId = correlationId,
)

private fun HentRevurderingerBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId) = HentBenkKommando(
    filtrering = BenkRevurderingerFiltrering(
        status = filters.status?.tilDomene(),
        resultat = filters.resultat?.tilDomene(),
        saksbehandler = filters.saksbehandler,
        skjulPåVent = filters.skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = filters.skjulEgneTilBeslutning,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
    ),
    sortering = sortering.tilRevurderingerSortering(),
    paginering = BenkPaginering.fra(side),
    saksbehandler = saksbehandler,
    correlationId = correlationId,
)

private fun HentMeldekortBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId) = HentBenkKommando(
    filtrering = BenkMeldekortFiltrering(
        status = filters.status?.tilDomene(),
        kategori = filters.kategori?.tilDomene(),
        innsendingstype = filters.innsendingstype?.tilDomene(),
        saksbehandler = filters.saksbehandler,
        skjulPåVent = filters.skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = filters.skjulEgneTilBeslutning,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
    ),
    sortering = sortering.tilMeldekortSortering(),
    paginering = BenkPaginering.fra(side),
    saksbehandler = saksbehandler,
    correlationId = correlationId,
)

private fun HentKlageBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId) = HentBenkKommando(
    filtrering = BenkKlageFiltrering(
        status = filters.status?.tilDomene(),
        resultat = filters.resultat?.tilDomene(),
        saksbehandler = filters.saksbehandler,
        skjulPåVent = filters.skjulPåVent,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
    ),
    sortering = sortering.tilKlageSortering(),
    paginering = BenkPaginering.fra(side),
    saksbehandler = saksbehandler,
    correlationId = correlationId,
)

private fun HentTilbakekrevingBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId) = HentBenkKommando(
    filtrering = BenkTilbakekrevingFiltrering(
        status = filters.status?.tilDomene(),
        kilde = filters.kilde?.tilDomene(),
        saksbehandler = filters.saksbehandler,
        minstebeløp = filters.minstebeløp(),
        skjulPåVent = filters.skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = filters.skjulEgneTilBeslutning,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
    ),
    sortering = sortering.tilTilbakekrevingSortering(),
    paginering = BenkPaginering.fra(side),
    saksbehandler = saksbehandler,
    correlationId = correlationId,
)

/**
 * Mine-fanen svarer med én seksjon per fane i stedet for én oversikt, så den har sitt eget svar.
 * Sorteringen er per seksjon, fordi hver seksjon er en tabell med fanens egne kolonner.
 * Paret sier hvilken kommando som skal kjøres, og feilmeldingen som skal vises i frontenden.
 */
private fun HentMineBody.tilKommando(saksbehandler: Saksbehandler, correlationId: CorrelationId, bodyError: String?): Pair<HentMineKommando, String?> {
    // Mine-fanen kan ikke være en seksjon i seg selv, og behandles som en ugyldig filterverdi.
    val seksjon = filters.seksjon?.tilDomene()?.takeIf { it != BenkFane.MINE }
    val error = bodyError ?: FEIL_UGYLDIGE_FILTERVERDIER.takeIf { filters.seksjon != null && seksjon == null }
    val kommando = HentMineKommando(
        fane = seksjon,
        skjulPåVent = filters.skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = filters.skjulEgneTilBeslutning,
        kunAdressebeskyttetEllerSkjermet = filters.beskyttelse != null,
        sortering = BenkMineSortering(
            søknader = sortering[BenkFaneDTO.SØKNADER].tilSøknaderSortering(),
            revurderinger = sortering[BenkFaneDTO.REVURDERINGER].tilRevurderingerSortering(),
            meldekort = sortering[BenkFaneDTO.MELDEKORT].tilMeldekortSortering(),
            klage = sortering[BenkFaneDTO.KLAGE].tilKlageSortering(),
            tilbakekreving = sortering[BenkFaneDTO.TILBAKEKREVING].tilTilbakekrevingSortering(),
        ),
        saksbehandler = saksbehandler,
        correlationId = correlationId,
    )
    return kommando to error
}

private fun String?.tilSøknaderSortering() = tilSortering(BenkSøknaderKolonne.entries, BenkSøknaderKolonne.STANDARD)

private fun String?.tilRevurderingerSortering() = tilSortering(BenkRevurderingerKolonne.entries, BenkRevurderingerKolonne.STANDARD)

private fun String?.tilMeldekortSortering() = tilSortering(BenkMeldekortKolonne.entries, BenkMeldekortKolonne.STANDARD)

private fun String?.tilKlageSortering() = tilSortering(BenkKlageKolonne.entries, BenkKlageKolonne.STANDARD)

private fun String?.tilTilbakekrevingSortering() = tilSortering(BenkTilbakekrevingKolonne.entries, BenkTilbakekrevingKolonne.STANDARD)

/** Svarer ut fanen, eller en serverfeil når fanen ikke kunne hentes. */
private suspend fun <T : BenkBehandling> RoutingContext.svarMedBenk(
    respons: Either<KunneIkkeHenteBenk, BenkResponsMedTilgang<T>>,
    fane: BenkFane,
    saksbehandler: Saksbehandler,
    error: String?,
) {
    respons.fold(
        ifLeft = { svarMedFeil(it, fane) },
        ifRight = { call.respondJson(value = it.toDTO(fane, saksbehandler, error)) },
    )
}

/**
 * Begge feilene gir serverfeil, og hver av dem logges nøyaktig én gang.
 * Tilgangskontrollen logger bulkkallet selv, med saksbehandleren og correlationId-en, så ruten logger ikke den.
 * Oppslaget av adressebeskyttelse og skjerming logger ikke, så ruten logger det med konteksten feilen bærer.
 */
private suspend fun RoutingContext.svarMedFeil(feil: KunneIkkeHenteBenk, fane: BenkFane) {
    when (feil) {
        KunneIkkeHenteBenk.Tilgangskontroll -> call.respond500InternalServerError(Standardfeil.serverfeil())

        is KunneIkkeHenteBenk.AdressebeskyttelseOgSkjerming -> call.loggOgSvarFeil(
            logger = logger,
            operasjon = "Filtrering av benken på adressebeskyttelse og skjerming",
            feil = feil,
            statusOgErrorJson = HttpStatusCode.InternalServerError to Standardfeil.serverfeil(),
            kontekst = "Fane $fane, correlationId ${call.correlationId()}",
        )
    }
}

/**
 * Brukere uten en rolle i `ROLLER_SOM_KAN_SE_BENK` får det tomme svaret, og null her avkorter håndteringen.
 * Sjekken ligger før body-parsing og servicekall, så slike kall ikke utløser databaseoppslag eller tilgangskall.
 */
private suspend fun RoutingContext.autentiserMedBenktilgang(tomRespons: BenkResponsUtenTilgang): Pair<Saksbehandler, String>? {
    val (saksbehandler, token) = autentiser() ?: return null
    if (!kanSeBenken(saksbehandler)) {
        call.respondJson(value = tomRespons.toDTO())
        return null
    }
    return saksbehandler to token
}

private suspend fun RoutingContext.autentiser(): Pair<Saksbehandler, String>? {
    val token = call.principal<TexasPrincipalInternal>()?.token ?: return null
    val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return null
    return saksbehandler to token
}

/**
 * Tolker bodyen, men faller tilbake på [default] framfor å svare 400 når den ikke lar seg deserialisere.
 * Paret sier hvilken body som ble brukt, og feilmeldingen som skal vises i frontenden når fallbacken ble brukt.
 */
private suspend inline fun <reified T> ApplicationCall.parseBodyEllerDefault(default: T): Pair<T, String?> {
    val bodyText = receiveText()
    if (bodyText.isBlank()) return default to null
    return Either.catch { deserialize<T>(bodyText) }.fold(
        ifLeft = {
            logger.debug { "Feil ved deserialisering av benk-request. Se sikkerlogg for mer kontekst." }
            Sikkerlogg.debug(it) { "Feil ved deserialisering av benk-request. Body: $bodyText" }
            default to FEIL_UGYLDIGE_FILTERVERDIER
        },
        ifRight = { it to null },
    )
}

/**
 * Requesten til søknadsfanen.
 * En ukjent enumverdi feiler deserialiseringen, og ruten svarer med standardvisningen og `error` satt.
 */
private data class HentSøknaderBody(
    val sortering: String? = null,
    val side: Int? = null,
    val filters: Filters = Filters(),
) {
    data class Filters(
        val status: BenkBehandlingsstatusDTO? = null,
        val søknadstype: BenkSøknadstypeDTO? = null,
        val resultat: BenkSøknadsbehandlingResultatDTO? = null,
        val saksbehandler: String? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val skjulPåVent: Boolean = false,
        val skjulEgneTilBeslutning: Boolean = false,
    )
}

private data class HentRevurderingerBody(
    val sortering: String? = null,
    val side: Int? = null,
    val filters: Filters = Filters(),
) {
    data class Filters(
        val status: BenkBehandlingsstatusDTO? = null,
        val resultat: BenkRevurderingResultatDTO? = null,
        val saksbehandler: String? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val skjulPåVent: Boolean = false,
        val skjulEgneTilBeslutning: Boolean = false,
    )
}

private data class HentMeldekortBody(
    val sortering: String? = null,
    val side: Int? = null,
    val filters: Filters = Filters(),
) {
    data class Filters(
        val status: BenkBehandlingsstatusDTO? = null,
        val kategori: BenkMeldekortKategoriDTO? = null,
        val innsendingstype: BenkMeldekortInnsendingstypeDTO? = null,
        val saksbehandler: String? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val skjulPåVent: Boolean = false,
        val skjulEgneTilBeslutning: Boolean = false,
    )
}

private data class HentKlageBody(
    val sortering: String? = null,
    val side: Int? = null,
    val filters: Filters = Filters(),
) {
    data class Filters(
        val status: BenkKlagebehandlingStatusDTO? = null,
        val resultat: BenkKlagebehandlingResultatDTO? = null,
        val saksbehandler: String? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val skjulPåVent: Boolean = false,
    )
}

private data class HentTilbakekrevingBody(
    val sortering: String? = null,
    val side: Int? = null,
    val filters: Filters = Filters(),
) {
    data class Filters(
        val status: BenkTilbakekrevingStatusDTO? = null,
        val kilde: BenkTilbakekrevingKildeDTO? = null,
        val saksbehandler: String? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val kunOverMinstebeløp: Boolean = false,
        val skjulPåVent: Boolean = false,
        val skjulEgneTilBeslutning: Boolean = false,
    ) {
        fun minstebeløp(): Long = if (kunOverMinstebeløp) {
            TilbakekrevingBehandling.MINSTEBELØP_FOR_TILBAKEKREVING
        } else {
            0
        }
    }
}

/**
 * Requesten til mine-fanen.
 * Fanen har ikke saksbehandlerfilteret — den er alltid avgrenset til den innloggede.
 * [sortering] er per seksjon, med fanens egne kolonner; en seksjon uten sortering får fanens standard.
 * [Filters.seksjon] viser bare én av seksjonene; `null` viser alle.
 */
private data class HentMineBody(
    val sortering: Map<BenkFaneDTO, String> = emptyMap(),
    val filters: Filters = Filters(),
) {
    data class Filters(
        val seksjon: BenkFaneDTO? = null,
        val beskyttelse: BenkBeskyttelseDTO? = null,
        val skjulPåVent: Boolean = false,
        val skjulEgneTilBeslutning: Boolean = false,
    )
}

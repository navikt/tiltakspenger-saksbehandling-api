package no.nav.tiltakspenger.saksbehandling.behandling.service.sak

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrNull
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.loggFeil
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.personklient.infra.pdl.dto.ForelderBarnRelasjonRolle
import no.nav.tiltakspenger.libs.personklient.infra.skjerming.FellesSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.KunneIkkeHenteEnkelPerson
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.infra.setup.krevTillattIdent
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.hentMeldeperiodeKjederMedKunRettIHelg
import no.nav.tiltakspenger.saksbehandling.person.BarnMedSkjerming
import no.nav.tiltakspenger.saksbehandling.person.EnkelPersonMedSkjerming
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.sak.NySak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon

class SakService(
    private val sakRepo: SakRepo,
    private val personService: PersonService,
    private val fellesSkjermingsklient: FellesSkjermingsklient,
    private val sessionFactory: SessionFactory,
    /** Hvilken versjon av Hel Veds API nye saker sender utbetalinger med. */
    private val oppdragsversjonForNyeSaker: Oppdragsversjon,
    private val tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    val logger = KotlinLogging.logger { }

    /**
     * @param oppdragsversjon se [NySak.opprett].
     */
    fun hentEllerOpprettSak(
        fnr: Fnr,
        correlationId: CorrelationId,
        oppdragsversjon: Oppdragsversjon? = null,
    ): Pair<Sak, Boolean> {
        sakRepo.hentForFnr(fnr)?.let { return it to false }
        krevTillattIdent(fnr, tillaterIdent)

        val nySak = NySak.opprett(
            fnr = fnr,
            saksnummer = sakRepo.hentNesteSaksnummer(),
            oppdragsversjonForNyeSaker = oppdragsversjonForNyeSaker,
            valgtOppdragsversjon = oppdragsversjon,
        )
        sakRepo.opprettSak(nySak.sak, nySak.oppdragsversjon)
        logger.info { "Opprettet ny sak med saksnummer ${nySak.sak.saksnummer}, correlationId $correlationId" }
        return nySak.sak to true
    }

    fun hentForSaksnummer(
        saksnummer: Saksnummer,
    ): Sak {
        return sakRepo.hentForSaksnummer(saksnummer)
            ?: throw IkkeFunnetException("Fant ikke sak med saksnummer $saksnummer")
    }

    fun hentForFnr(
        fnr: Fnr,
    ): Sak? {
        return sakRepo.hentForFnr(fnr)
    }

    /**
     * Henter saken til personen med [fnr], også når [fnr] er et historisk fødselsnummer eller d-nummer.
     * Finnes det ingen sak på [fnr], slås personens gjeldende fødselsnummer opp i PDL, og saken hentes på det.
     * Gir null når verken [fnr] eller det gjeldende fødselsnummeret har en sak.
     * Gjør ingen tilgangskontroll.
     */
    suspend fun hentForFnrInkludertHistoriske(
        fnr: Fnr,
    ): Either<KunneIkkeHenteFødselsnumre, Sak?> {
        sakRepo.hentForFnr(fnr)?.let { return it.right() }
        return personService.hentGjeldendeFnr(fnr).map { gjeldendeFnr ->
            gjeldendeFnr?.takeIf { it != fnr }?.let { sakRepo.hentForFnr(it) }
        }
    }

    /** Gjør ingen tilgangskontroll */
    fun hentForSakId(
        sakId: SakId,
    ): Sak {
        return sakRepo.hentForSakId(sakId) ?: throw IkkeFunnetException("Fant ikke sak med sakId $sakId")
    }

    /**
     * Merk at denne ikke skal sjekke om saksbehandler har tilgang til personen.
     */
    suspend fun hentEnkelPersonMedSkjermingForSakId(
        sakId: SakId,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteEnkelPerson, EnkelPersonMedSkjerming> {
        // Merk at denne IKKE skal sjekke tilgang til person, siden informasjonen skal vise til saksbehandleren, slik at hen skjønner at hen ikke kan behandle denne saken uten de riktige rollene.
        val fnr = sakRepo.hentFnrForSakId(sakId)!!
        return hentEnkelPersonMedSkjermingForFnr(fnr, correlationId)
    }

    suspend fun hentEnkelPersonMedSkjermingForFnr(
        fnr: Fnr,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteEnkelPerson, EnkelPersonMedSkjerming> {
        val erSkjermet = fellesSkjermingsklient.erSkjermetPerson(fnr, correlationId)
            .getOrElse { feil ->
                feil.httpKlientError.loggFeil(
                    logger = logger,
                    operasjon = "skjermingsoppslag for enkeltperson",
                    kontekst = "CorrelationId $correlationId",
                )
                return KunneIkkeHenteEnkelPerson.FeilVedKallMotSkjerming.left()
            }
        val person = personService.hentEnkelPersonFnr(fnr)
            .getOrElse { return KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl.left() }
        val personMedSkjerming =
            EnkelPersonMedSkjerming(
                person,
                erSkjermet,
            )
        return personMedSkjerming.right()
    }

    suspend fun hentBarnForSakId(
        sakId: SakId,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteEnkelPerson, List<BarnMedSkjerming>> = hentBarn(sakId, correlationId) { true }

    /**
     * Henter barnet med [barnFnr] fra folkeregisteret, bare hvis det er registrert som barn av søkeren i saken.
     * Relasjonen sjekkes før barnet slås opp, så vi slår aldri opp personer som ikke er søkers barn.
     */
    suspend fun hentBarnFraFolkeregister(
        sakId: SakId,
        barnFnr: Fnr,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteBarnFraFolkeregister, BarnMedSkjerming> =
        hentBarn(sakId, correlationId) { it == barnFnr }
            .mapLeft { KunneIkkeHenteBarnFraFolkeregister.FeilVedOppslag(it) }
            .flatMap { it.singleOrNull()?.right() ?: KunneIkkeHenteBarnFraFolkeregister.IkkeBarnAvSøker.left() }

    private suspend fun hentBarn(
        sakId: SakId,
        correlationId: CorrelationId,
        filter: (Fnr) -> Boolean,
    ): Either<KunneIkkeHenteEnkelPerson, List<BarnMedSkjerming>> {
        val fnr = hentFnrForSakId(sakId)
        val forelderBarnRelasjoner = personService.hentForeldrerBarnRelasjoner(fnr)
            .getOrElse { return KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl.left() }

        logger.debug { "Fant ${forelderBarnRelasjoner.size} relasjoner for person" }
        val barnasFnrs = forelderBarnRelasjoner
            .filter { it.relatertPersonsRolle == ForelderBarnRelasjonRolle.BARN }
            .mapNotNull { it.relatertPersonsIdent?.let { ident -> Fnr.fromString(ident) } }
            .distinct()
            .filter(filter)
            .toNonEmptyListOrNull()

        if (barnasFnrs.isNullOrEmpty()) {
            return emptyList<BarnMedSkjerming>().right()
        }
        logger.debug { "Fant ${barnasFnrs.size} unike barn for person" }

        val erBarnSkjermet = fellesSkjermingsklient.erSkjermetPersoner(barnasFnrs, correlationId)
            .getOrElse { feil ->
                feil.httpKlientError.loggFeil(
                    logger = logger,
                    operasjon = "skjermingsoppslag for barn",
                    kontekst = "Sak $sakId, ${barnasFnrs.size} barn, correlationId $correlationId",
                )
                return KunneIkkeHenteEnkelPerson.FeilVedKallMotSkjerming.left()
            }

        val barn = personService.hentPersoner(barnasFnrs)
            .getOrElse { return KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl.left() }

        logger.debug { "Fant ${barn.size} barn for person" }

        val barnMedSkjerming = barn.map { barn ->
            val erSkjermet = erBarnSkjermet[barn.fnr] ?: false
            BarnMedSkjerming(
                barn = barn,
                erSkjermet = erSkjermet,
            )
        }

        return barnMedSkjerming.right()
    }

    fun hentFnrForSakId(sakId: SakId): Fnr {
        return sakRepo.hentFnrForSakId(sakId) ?: throw IkkeFunnetException("Fant ikke sak med sakId $sakId")
    }

    fun hentFnrForSaksnummer(saksnummer: Saksnummer): Fnr {
        return sakRepo.hentFnrForSaksnummer(saksnummer)
            ?: throw IkkeFunnetException("Fant ikke sak med saksnummer $saksnummer")
    }

    fun markerSkalSendesTilMeldekortApi(
        sakId: SakId,
        sessionContext: SessionContext?,
    ) {
        sakRepo.markerSkalSendesTilMeldekortApi(
            sakId = sakId,
            sessionContext = sessionContext,
        )
    }

    fun oppdaterSkalSendeMeldeperioderTilDatadelingOgSkalSendesTilMeldekortApi(
        sakId: SakId,
        skalSendesTilMeldekortApi: Boolean,
        skalSendeMeldeperioderTilDatadeling: Boolean,
        sessionContext: SessionContext?,
    ) {
        sakRepo.oppdaterSkalSendeMeldeperioderTilDatadelingOgSkalSendesTilMeldekortApi(
            sakId = sakId,
            skalSendesTilMeldekortApi = skalSendesTilMeldekortApi,
            skalSendeMeldeperioderTilDatadeling = skalSendeMeldeperioderTilDatadeling,
            sessionContext = sessionContext,
        )
    }

    fun oppdaterKanSendeInnHelgForMeldekort(
        sakId: SakId,
        kanSendeHelg: Boolean,
    ): Either<KunneIkkeOppdatereHelgForMeldekort, Sak> {
        val sak = sakRepo.hentForSakId(sakId)
            ?: throw IkkeFunnetException("Fant ikke sak med sakId $sakId")

        if (!kanSendeHelg) {
            val kjederMedKunRettIHelg = sak.hentMeldeperiodeKjederMedKunRettIHelg()

            if (kjederMedKunRettIHelg.isNotEmpty()) {
                return KunneIkkeOppdatereHelgForMeldekort.HarMeldeperioderMedKunHelg(
                    kjederMedKunRettIHelg,
                ).left()
            }
        }

        val oppdatertSak = sak.oppdaterKanSendeInnHelgForMeldekort(kanSendeHelg)

        sessionFactory.withTransactionContext {
            sakRepo.oppdaterKanSendeInnHelgForMeldekort(
                sakId = oppdatertSak.id,
                oppdatertSak.kanSendeInnHelgForMeldekort,
                it,
            )
            sakRepo.markerSkalSendesTilMeldekortApi(
                sakId = oppdatertSak.id,
                sessionContext = it,
            )
        }

        return oppdatertSak.right()
    }
}

package no.nav.tiltakspenger.saksbehandling.behandling.service.behandling

import arrow.core.Either
import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.loggFeil
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.periode.Overlapp
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.leggSammen
import no.nav.tiltakspenger.libs.periode.ÅpenPeriode
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.overlapper
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaClient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengeperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengesøknader
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Tiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltakspengevedtakFraArena
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Ytelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.medPaddingForAndreYtelser
import no.nav.tiltakspenger.saksbehandling.dagpenger.infra.http.DagpengerKlient
import no.nav.tiltakspenger.saksbehandling.felles.loggFeil
import no.nav.tiltakspenger.saksbehandling.felles.min
import no.nav.tiltakspenger.saksbehandling.infra.route.SE_SIKKERLOGG
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http.loggFeil
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http.tilTiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http.tilTiltaksdeltakelseSomFratarRett
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.SokosUtbetaldataClient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import java.time.Clock
import java.time.LocalDate

class HentSaksopplysingerService(
    private val hentPersonopplysninger: suspend (fnr: Fnr) -> EnkelPerson,
    private val hentNåværendeOgHistoriskeFnr: suspend (fnr: Fnr) -> Either<KunneIkkeHenteFødselsnumre, Fødselsnumre>,
    private val tiltaksdeltakelseKlient: TiltaksdeltakelseKlient,
    private val sokosUtbetaldataClient: SokosUtbetaldataClient,
    private val tiltakspengerArenaClient: TiltakspengerArenaClient,
    private val ungSakKlient: UngSakKlient,
    private val ungSakErPåslått: Boolean,
    private val dagpengerKlient: DagpengerKlient,
    private val clock: Clock,
    private val tiltaksdeltakerRepo: TiltaksdeltakerRepo,
) {
    private val logger = KotlinLogging.logger {}

    /**
     * Tiltakspenger er alltid begrenset av tiltaksdeltakelsen(e) det er søkt på.
     * Derfor begrenser tiltaksdeltakelsesperioden(e) behandlingsgrunnlaget vårt.
     * Vi trenger kun vilkårsvurdere andre vilkår innenfor tiltaksdeltakelsen(e) sin(e) periode(r).
     * Vi gjør et unntak for Sokos' utbetaldata, siden denne måneden ikke nødvendigvis er utbetalt enda.
     * Derfor henter vi for en noe utvidet periode her.
     *
     * @param tiltaksdeltakelserDetErSøktTiltakspengerFor Alle søknader.
     * Merk at flere søknader kan gjelde samme tiltaksdeltakelse, mens periodene kan være endret.
     * @param aktuelleTiltaksdeltakelserForBehandlingen For søknadsbehandling vil det være den tiltaksdeltakelsen det er søkt for.
     * Husk og sett [inkluderOverlappendeTiltaksdeltakelserDetErSøktOm] til true dersom vi skal hente saksopplysninger for tiltaksdeltakelser som overlapper denne.
     * @param inkluderOverlappendeTiltaksdeltakelserDetErSøktOm Typisk bare brukt ved søknadsbehandling når det er søkt om mer enn 1 tiltaksdeltakelse.
     *
     * Kaster når tiltakshistorikken, PDL, Utbetaldata, ung-sak, Arena eller dp-datadeling ikke svarer, slik at automatiske behandlinger prøves på nytt og saksbehandler får en feil i stedet for ufullstendige saksopplysninger.
     * TODO: Returner Either i stedet for å kaste.
     *  Det krever at typealiasen HentSaksopplysninger og kallerne, både servicene og domenefunksjonene den sendes inn i, får en egen feilvariant med statuskode i rutene.
     */
    suspend fun hentSaksopplysningerFraRegistre(
        fnr: Fnr,
        correlationId: CorrelationId,
        tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
        aktuelleTiltaksdeltakelserForBehandlingen: List<TiltaksdeltakerId>,
        inkluderOverlappendeTiltaksdeltakelserDetErSøktOm: Boolean,
        sakId: SakId,
        sessionContext: SessionContext? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): Saksopplysninger {
        val oppslagstidspunkt = nå(clock)

        val (aktuelleTiltaksdeltakelser, tiltaksdeltakelserSomFratarRett) = hentAktuelleTiltaksdeltakelser(
            fnr = fnr,
            correlationId = correlationId,
            tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
            aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
            inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = inkluderOverlappendeTiltaksdeltakelserDetErSøktOm,
            sakId = sakId,
            sessionContext = sessionContext,
            loggkontekst = lagLoggcontext(
                correlationId = correlationId,
                sakId = sakId,
                saksnummer = saksnummer,
                behandlingId = behandlingId,
            ),
        )
        // TODO jah: På sikt bør vi hente per periode i listen og ikke den totale perioden.
        //  Dette er mest aktuelt ved revurdering av to eller flere tiltaksdeltakelser som ikke overlapper.
        //  TODO 2 jah + Bente: Vi bør nok også krympe perioden basert på kravtidspunktet, slik at vi ikke henter for langt tilbake i tid.
        val saksopplysningsperiode = aktuelleTiltaksdeltakelser.totalPeriode

        return Saksopplysninger(
            fødselsdato = hentPersonopplysninger(fnr).fødselsdato,
            // Vi tar foreløpig med de periodene
            tiltaksdeltakelser = aktuelleTiltaksdeltakelser,
            tiltaksdeltakelserSomFratarRett = saksopplysningsperiode
                ?.let { periode ->
                    tiltaksdeltakelserSomFratarRett
                        .filter { it.overlapper(periode) != Overlapp.Nei }
                        .map { it.tilTiltaksdeltakelseSomFratarRett(clock) }
                }
                ?: emptyList(),
            ytelser = saksopplysningsperiode
                ?.let {
                    hentYtelser(
                        saksopplysningsperiode = it,
                        fnr = fnr,
                        correlationId = correlationId,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        behandlingId = behandlingId,
                    )
                }
                ?: Ytelser.IkkeBehandlingsgrunnlag,
            tiltakspengevedtakFraArena = saksopplysningsperiode
                ?.let {
                    hentTiltakspengevedtakFraArena(
                        saksopplysningsperiode = it,
                        fnr = fnr,
                        correlationId = correlationId,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        behandlingId = behandlingId,
                    )
                }
                ?: TiltakspengevedtakFraArena.IkkeBehandlingsgrunnlag,
            dagpenger = saksopplysningsperiode
                ?.let {
                    hentDagpenger(
                        saksopplysningsperiode = it,
                        fnr = fnr,
                        correlationId = correlationId,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        behandlingId = behandlingId,
                    )
                }
                ?: Dagpengeperioder.IkkeBehandlingsgrunnlag,
            dagpengesøknader = saksopplysningsperiode
                ?.let {
                    hentDagpengesøknader(
                        fnr = fnr,
                        correlationId = correlationId,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        behandlingId = behandlingId,
                    )
                }
                ?: Dagpengesøknader.IkkeBehandlingsgrunnlag,
            oppslagstidspunkt = oppslagstidspunkt,
        )
    }

    /**
     * Gir de aktuelle tiltaksdeltakelsene som kan gi rett, og alle deltakelsene som fratar rett i tiltakshistorikken.
     * Deltakelsene som fratar rett avgrenses av kalleren, siden saksopplysningsperioden først er kjent når de aktuelle tiltaksdeltakelsene er det.
     */
    private suspend fun hentAktuelleTiltaksdeltakelser(
        fnr: Fnr,
        correlationId: CorrelationId,
        tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
        aktuelleTiltaksdeltakelserForBehandlingen: List<TiltaksdeltakerId>,
        inkluderOverlappendeTiltaksdeltakelserDetErSøktOm: Boolean,
        sakId: SakId,
        sessionContext: SessionContext? = null,
        loggkontekst: String,
    ): Pair<Tiltaksdeltakelser, List<Tiltaksdeltakelse.FratarRett>> {
        val fraTiltakshistorikk = tiltaksdeltakelseKlient.hentTiltaksdeltakelser(
            fnr = fnr,
            tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
            correlationId = correlationId,
        ).getOrElse { feil ->
            feil.loggFeil(logger, "henting av tiltaksdeltakelser fra tiltakshistorikk", loggkontekst)
            // TODO jah: Gjør om til left ved neste korsvei
            throw IllegalStateException("Kunne ikke hente tiltaksdeltakelser fra tiltakshistorikk. $loggkontekst")
        }
        val tiltaksdeltakelserSomKanGiRettTilTiltakspenger: List<Tiltaksdeltakelse.GirRett> = fraTiltakshistorikk.girRett
        val oppdaterteEksterneIderDetErSoktFor = tiltaksdeltakelserDetErSøktTiltakspengerFor.ider.map {
            tiltaksdeltakerRepo.hentEksternId(id = it, sessionContext = sessionContext)
        }
        // Henter oppdaterte tiltaksdeltakelser det er søkt på, ved forlengelse kan flere overlappe enn på søknadstidspunktet.
        val tiltaksdeltakelserDetErSøktPå = tiltaksdeltakelserSomKanGiRettTilTiltakspenger
            .filter { it.id.verdi in oppdaterteEksterneIderDetErSoktFor }
        val aktuelleEksterneTiltaksdeltakelseIderForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen.map {
            tiltaksdeltakerRepo.hentEksternId(id = it, sessionContext = sessionContext)
        }
        val aktuelleTiltaksdeltakelser = tiltaksdeltakelserDetErSøktPå
            .filter { it.id.verdi in aktuelleEksterneTiltaksdeltakelseIderForBehandlingen }
            .let { aktuelle ->
                if (inkluderOverlappendeTiltaksdeltakelserDetErSøktOm) {
                    tiltaksdeltakelserDetErSøktPå.overlappendeMed(aktuelle)
                } else {
                    aktuelle
                }
            }
        val tiltaksdeltakelser = aktuelleTiltaksdeltakelser.map {
            val internDeltakelseId = tiltaksdeltakerRepo.hentEllerLagre(
                eksternId = it.id.verdi,
                tiltakskode = it.tiltakskodeFraKilden,
                sakId = sakId,
                sessionContext = sessionContext,
            )
            it.tilTiltaksdeltakelseIntern(internDeltakelseId, clock)
        }
        return Tiltaksdeltakelser(tiltaksdeltakelser) to fraTiltakshistorikk.fratarRett
    }

    /**
     * Deltakelsene som overlapper med minst én av [andre].
     * Inkluderer tvilstilfellene der en manglende dato gjør at vi ikke kan si sikkert om de overlapper, se [ÅpenPeriode.overlapperMed].
     */
    private fun List<Tiltaksdeltakelse.GirRett>.overlappendeMed(
        andre: List<Tiltaksdeltakelse.GirRett>,
    ): List<Tiltaksdeltakelse.GirRett> = filter { deltakelse ->
        andre.any { ÅpenPeriode(it.fraOgMed, it.tilOgMed).overlapperMed(ÅpenPeriode(deltakelse.fraOgMed, deltakelse.tilOgMed)) != Overlapp.Nei }
    }

    private fun lagLoggcontext(
        correlationId: CorrelationId,
        sakId: SakId? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): String = buildString {
        append("correlationId: $correlationId")
        sakId?.let { append(", sakId: $it") }
        saksnummer?.let { append(", saksnummer: $it") }
        behandlingId?.let { append(", behandlingId: $it") }
    }

    private suspend fun hentYtelser(
        saksopplysningsperiode: Periode,
        fnr: Fnr,
        correlationId: CorrelationId,
        sakId: SakId? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): Ytelser {
        val loggkontekst = lagLoggcontext(
            correlationId = correlationId,
            sakId = sakId,
            saksnummer = saksnummer,
            behandlingId = behandlingId,
        )

        // Gjør et unntak for sokosperioden, siden måneden ikke nødvendigvis er utbetalt enda, henter vi fra 1. forrige måned.
        // Vi henter likevel aldri kortere tilbake i tid enn paddingen for andre ytelser.
        // Både sokos-utbetaldata og ung-sak starter fra samme oppslagsperiode for å unngå hull.
        val fellesOppslagsperiodeFraOgMed = min(
            saksopplysningsperiode.fraOgMed.minusMonths(1).withDayOfMonth(1),
            saksopplysningsperiode.medPaddingForAndreYtelser().fraOgMed,
        )

        val ytelserFraSokosUtbetaldata = hentYtelserFraSokosUtbetaldata(
            saksopplysningsperiode,
            fnr,
            correlationId,
            loggkontekst,
            utbetaldataFraOgMed = fellesOppslagsperiodeFraOgMed,
        )

        // ung-sak er per (14.12.2026) kun tilgjengelig i dev
        val ytelserFraUngSak =
            if (ungSakErPåslått) {
                hentYtelserFraUngSak(
                    saksopplysningsperiode,
                    fnr,
                    correlationId,
                    loggkontekst,
                    ungSakFraOgMed = fellesOppslagsperiodeFraOgMed,
                )
            } else {
                YtelserFraKilde.IngenOppslagsperiode
            }

        val sammenslåingAvYtelser = listOf(ytelserFraSokosUtbetaldata, ytelserFraUngSak)

        return slåSammenYtelserOgPerioder(
            hentetYtelser = sammenslåingAvYtelser.filterIsInstance<YtelserFraKilde.Hentet>(),
        )
    }

    private suspend fun hentYtelserFraUngSak(
        saksopplysningsperiode: Periode,
        fnr: Fnr,
        correlationId: CorrelationId,
        loggkontekst: String,
        ungSakFraOgMed: LocalDate,
    ): YtelserFraKilde.Hentet {
        // Perioden bygges fra felles startdato til slutten av saksopplysningsperioden for å unngå hull mellom kildene.
        val ungSakPeriode = Periode(
            fraOgMed = ungSakFraOgMed,
            tilOgMed = saksopplysningsperiode.tilOgMed,
        )

        val ytelserFraUngSak = ungSakKlient.hentYtelserFraUngSak(
            fnr = fnr,
            periode = ungSakPeriode,
            correlationId = correlationId,
        ).getOrElse { feil ->
            // Et tomt svar ville blitt lagret som IngenTreff, og da kunne en automatisk behandling gått videre uten at ytelser var sjekket.
            feil.loggFeil(logger, "henting av ytelser fra ung-sak", loggkontekst)
            // TODO osjohansen: Gjør om til left ved neste korsvei
            throw IllegalStateException("Kunne ikke hente ytelser fra ung-sak. $loggkontekst")
        }

        val ukjenteYtelser = ytelserFraUngSak.filterIsInstance<Ytelse.Ukjent>()

        if (ukjenteYtelser.isNotEmpty()) {
            val ukjenteKoder = ukjenteYtelser.mapNotNull { it.kildetekst }.distinct()

            logger.warn {
                "Mottok ukjent ytelsestype fra ung-sak. $loggkontekst. $SE_SIKKERLOGG"
            }
            Sikkerlogg.warn {
                "Mottok ukjent ytelsestype fra ung-sak: $ukjenteKoder. $loggkontekst"
            }
        }

        return YtelserFraKilde.Hentet(
            ytelser = ytelserFraUngSak,
            oppslagsperiode = ungSakPeriode,
        )
    }

    private suspend fun hentYtelserFraSokosUtbetaldata(
        saksopplysningsperiode: Periode,
        fnr: Fnr,
        correlationId: CorrelationId,
        loggkontekst: String,
        utbetaldataFraOgMed: LocalDate,
    ): YtelserFraKilde {
        // Vi spør ut måneden saksopplysningsperioden slutter i, men sokos-utbetaldata godtar ikke datoer etter i dag.
        val utbetaldataTilOgMed = saksopplysningsperiode.tilOgMed.let {
            min(LocalDate.now(clock), it.withDayOfMonth(it.lengthOfMonth()))
        }
        val utbetaldataPeriode =
            if (utbetaldataTilOgMed < utbetaldataFraOgMed) {
                return YtelserFraKilde.IngenOppslagsperiode
            } else {
                Periode(utbetaldataFraOgMed, utbetaldataTilOgMed)
            }
        val fødselsnumre = hentNåværendeOgHistoriskeFnr(fnr).getOrElse { feil ->
            feil.loggFeil(logger, Sikkerlogg, loggkontekst)
            // TODO jah: Gjør om til left ved neste korsvei
            throw IllegalStateException("Kunne ikke hente identer fra PDL. $loggkontekst")
        }
        val ytelserFraSokosUtbetaldata = sokosUtbetaldataClient.hentYtelserFraUtbetaldata(
            fødselsnumre,
            utbetaldataPeriode,
            correlationId,
        ).getOrElse { error ->
            // Et tomt svar ville blitt lagret som IngenTreff, og da kunne en automatisk behandling gått videre uten at ytelser var sjekket.
            error.loggFeil(logger, "henting av ytelser fra Utbetaldata", loggkontekst)
            // TODO jah: Gjør om til left ved neste korsvei
            throw IllegalStateException("Kunne ikke hente ytelser fra Utbetaldata. $loggkontekst")
        }
        // TODO: Metadataene fra sokos-utbetaldata (ytelser.metadata) brukes ikke ennå.
        // Planen er å skrive om litt, slik at behandlingen kan peke på utbetalingsoversikten i stedet for å lagre metadataene selv.

        return YtelserFraKilde.Hentet(
            ytelser = ytelserFraSokosUtbetaldata.ytelser,
            oppslagsperiode = utbetaldataPeriode,
        )
    }

    private fun slåSammenYtelserOgPerioder(
        hentetYtelser: List<YtelserFraKilde.Hentet>,
    ): Ytelser {
        if (hentetYtelser.isEmpty()) return Ytelser.IkkeBehandlingsgrunnlag

        val sammenslåtteYtelser = hentetYtelser.flatMap { it.ytelser }

        val sammenslåttePerioder = hentetYtelser.map { it.oppslagsperiode }.leggSammen()
        require(sammenslåttePerioder.size == 1) {
            "Forventet én sammenhengende oppslagsperiode uten hull etter sammenslåing, men fikk ${sammenslåttePerioder.size}."
        }

        return Ytelser.fromList(
            ytelser = sammenslåtteYtelser,
            oppslagsperiode = sammenslåttePerioder.single(),
            oppslagstidspunkt = nå(clock),
        )
    }

    private suspend fun hentTiltakspengevedtakFraArena(
        saksopplysningsperiode: Periode,
        fnr: Fnr,
        correlationId: CorrelationId,
        sakId: SakId? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): TiltakspengevedtakFraArena {
        val arenaPeriode = saksopplysningsperiode.medPaddingForAndreYtelser()
        val arenaTpVedtak = tiltakspengerArenaClient.hentTiltakspengevedtakFraArena(
            fnr,
            arenaPeriode,
            correlationId,
        ).getOrElse { error ->
            // Et tomt svar ville blitt lagret som IngenTreff, og da kunne en automatisk behandling gått videre uten at tiltakspengevedtak var sjekket.
            val loggkontekst = lagLoggcontext(
                correlationId = correlationId,
                sakId = sakId,
                saksnummer = saksnummer,
                behandlingId = behandlingId,
            )
            error.loggFeil(logger, "henting av tiltakspengevedtak fra Arena", loggkontekst)
            // TODO jah: Gjør om til left ved neste korsvei
            throw IllegalStateException("Kunne ikke hente tiltakspengevedtak fra Arena. $loggkontekst")
        }
        return TiltakspengevedtakFraArena.fromList(
            arenaTpVedtak = arenaTpVedtak,
            oppslagsperiode = arenaPeriode,
            oppslagstidspunkt = nå(clock),
        )
    }

    /** Henter for samme periode som tiltakspengevedtakene fra Arena, siden vi har det samme juridiske grunnlaget for oppslaget. */
    private suspend fun hentDagpenger(
        saksopplysningsperiode: Periode,
        fnr: Fnr,
        correlationId: CorrelationId,
        sakId: SakId? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): Dagpengeperioder {
        val oppslagsperiode = saksopplysningsperiode.medPaddingForAndreYtelser()
        val dagpengeperioder = dagpengerKlient.hentDagpengeperioder(
            fnr,
            oppslagsperiode,
            correlationId,
        ).getOrElse { error ->
            // Et tomt svar ville blitt lagret som IngenTreff, og da kunne en automatisk behandling gått videre uten at dagpenger var sjekket.
            val loggkontekst = lagLoggcontext(
                correlationId = correlationId,
                sakId = sakId,
                saksnummer = saksnummer,
                behandlingId = behandlingId,
            )
            error.loggFeil(logger, "henting av dagpenger fra dp-datadeling", loggkontekst)
            throw IllegalStateException("Kunne ikke hente dagpenger fra dp-datadeling. $loggkontekst")
        }
        return Dagpengeperioder.fromList(
            dagpengeperioder = dagpengeperioder,
            oppslagsperiode = oppslagsperiode,
            oppslagstidspunkt = nå(clock),
        )
    }

    /**
     * Søknadene vises kun til saksbehandler, men vi feiler likevel heller enn å lagre et tomt svar som IngenTreff.
     * Ellers ville saksbehandler fått inntrykk av at bruker ikke har søkt dagpenger.
     */
    private suspend fun hentDagpengesøknader(
        fnr: Fnr,
        correlationId: CorrelationId,
        sakId: SakId? = null,
        saksnummer: Saksnummer? = null,
        behandlingId: RammebehandlingId? = null,
    ): Dagpengesøknader {
        val dagpengesøknader = dagpengerKlient.hentDagpengesøknader(
            fnr,
            correlationId,
        ).getOrElse { error ->
            val loggkontekst = lagLoggcontext(
                correlationId = correlationId,
                sakId = sakId,
                saksnummer = saksnummer,
                behandlingId = behandlingId,
            )
            error.loggFeil(logger, "henting av dagpengesøknader fra dp-datadeling", loggkontekst)
            throw IllegalStateException("Kunne ikke hente dagpengesøknader fra dp-datadeling. $loggkontekst")
        }
        return Dagpengesøknader.fromList(
            dagpengesøknader = dagpengesøknader,
            oppslagstidspunkt = nå(clock),
        )
    }

    private sealed interface YtelserFraKilde {
        data class Hentet(
            val ytelser: List<Ytelse>,
            val oppslagsperiode: Periode,
        ) : YtelserFraKilde

        data object IngenOppslagsperiode : YtelserFraKilde
    }
}

package no.nav.tiltakspenger.saksbehandling.benk.infra.repo

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.ktor.server.testing.ApplicationTestBuilder
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksbehandlerrolle
import no.nav.tiltakspenger.libs.common.Saksbehandlerroller
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.finnGyldigeKommandoer
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkAntallPerFane
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkBehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFane
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFaneantall
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandlingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandlingStatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekort
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortType
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortTypefilter
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMineSortering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkPrioritering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurdering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSortering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSorteringKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSorteringRetning
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadsbehandlingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadstype
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekreving
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingKilde
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingStatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentBenkKommando
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentMineKommando
import no.nav.tiltakspenger.saksbehandling.benk.domene.finnGyldigeKommandoer
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.finnGyldigeKommandoer
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettKlagebehandlingTilVurdering
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortMedForMyeFravær
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettAutomatiskBehandlingKlarTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettAutomatiskStansKlarTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgBesluttertarMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgKlagebehandlingTilAvvisning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgKlagebehandlingTilOpprettholdelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgMottaOppretholdtKlagebehandlingFraKa
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingOgSettPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandlingMedAvslag
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettTilbakekrevingBehandlingTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettTilbakekrevingBehandlingTilGodkjenning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendRevurderingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settKlagebehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settMeldekortbehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settRammebehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startBehandlingAvManueltRegistrertSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tildelTilbakekrevingBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.underkjenn
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.konsumerTilbakekrevingshendelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import org.intellij.lang.annotations.Language
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * Aggregat-test for benk v2, jf. testtaksonomien i `AGENTS.md`.
 *
 * Benken er nettopp en spørring på tvers av alle saker, så totalantallet er featuren og ikke en krykke.
 * Derfor kjører hver test isolert, og derfor kalles `hent*(limit)` direkte.
 *
 * Tilstanden bygges gjennom prodstiene: routene, konsumentene og jobbene, slik de kjører i nais.
 */
class BenkAggregatTest {

    private fun <F : BenkFiltrering, K : BenkSorteringKolonne> command(
        filtrering: F,
        kolonne: K,
        retning: BenkSorteringRetning = BenkSorteringRetning.ASC,
    ) = HentBenkKommando(
        filtrering = filtrering,
        sortering = BenkSortering(kolonne, retning),
        saksbehandler = ObjectMother.saksbehandler(),
        correlationId = CorrelationId.generate(),
    )

    private fun søknaderCommand(
        status: BenkBehandlingsstatus? = null,
        søknadstype: BenkSøknadstype? = null,
        resultat: BenkSøknadsbehandlingResultat? = null,
        saksbehandler: String? = null,
        kolonne: BenkSøknaderKolonne = BenkSøknaderKolonne.KRAVTIDSPUNKT,
        retning: BenkSorteringRetning = BenkSorteringRetning.ASC,
        skjulPåVent: Boolean = false,
        skjulVenterPåAnnenSaksbehandler: Boolean = false,
    ) = command(
        BenkSøknaderFiltrering(status, søknadstype, resultat, saksbehandler, skjulPåVent, skjulVenterPåAnnenSaksbehandler),
        kolonne,
        retning,
    )

    private fun revurderingerCommand(
        status: BenkBehandlingsstatus? = null,
        resultat: BenkRevurderingResultat? = null,
        saksbehandler: String? = null,
        skjulPåVent: Boolean = false,
        skjulVenterPåAnnenSaksbehandler: Boolean = false,
        kolonne: BenkRevurderingerKolonne = BenkRevurderingerKolonne.STARTET,
        retning: BenkSorteringRetning = BenkSorteringRetning.ASC,
    ) = command(
        BenkRevurderingerFiltrering(status, resultat, saksbehandler, skjulPåVent, skjulVenterPåAnnenSaksbehandler),
        kolonne,
        retning,
    )

    private fun meldekortCommand(
        status: BenkBehandlingsstatus? = null,
        type: BenkMeldekortTypefilter? = null,
        saksbehandler: String? = null,
        skjulPåVent: Boolean = false,
        skjulVenterPåAnnenSaksbehandler: Boolean = false,
    ) = command(
        BenkMeldekortFiltrering(status, type, saksbehandler, skjulPåVent, skjulVenterPåAnnenSaksbehandler),
        BenkMeldekortKolonne.PERIODE,
    )

    private fun klageCommand(
        status: BenkKlagebehandlingStatus? = null,
        resultat: BenkKlagebehandlingResultat? = null,
        saksbehandler: String? = null,
        skjulPåVent: Boolean = false,
    ) = command(BenkKlageFiltrering(status, resultat, saksbehandler, skjulPåVent), BenkKlageKolonne.KRAVTIDSPUNKT)

    private fun tilbakekrevingCommand(
        status: BenkTilbakekrevingStatus? = null,
        kilde: BenkTilbakekrevingKilde? = null,
        saksbehandler: String? = null,
        minstebeløp: Long = 0,
        skjulPåVent: Boolean = false,
        skjulVenterPåAnnenSaksbehandler: Boolean = false,
        kolonne: BenkTilbakekrevingKolonne = BenkTilbakekrevingKolonne.STARTET,
    ) = command(
        BenkTilbakekrevingFiltrering(status, kilde, saksbehandler, minstebeløp, skjulPåVent, skjulVenterPåAnnenSaksbehandler),
        kolonne,
    )

    /**
     * Til forskjell fra de andre fanene er den innloggede saksbehandleren selve utvalget i mine-fanen, så den er et eget argument her.
     */
    private fun mineKommando(
        fane: BenkFane? = null,
        innlogget: Saksbehandler = ObjectMother.saksbehandler(),
        skjulPåVent: Boolean = false,
        skjulEgneTilBeslutning: Boolean = false,
        sortering: BenkMineSortering = BenkMineSortering(),
    ) = HentMineKommando(
        fane = fane,
        skjulPåVent = skjulPåVent,
        skjulVenterPåAnnenSaksbehandler = skjulEgneTilBeslutning,
        sortering = sortering,
        saksbehandler = innlogget,
        correlationId = CorrelationId.generate(),
    )

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen viser åpne søknadsbehandlinger, men ikke søknader uten behandling`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // Søknader som ingen har tatt tak i, er ikke behandlinger og skal ikke ligge på benken.
            opprettSakOgSøknad(tac = tac)
            val (sakUnderBehandling, søknad, underBehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            // Iverksatte behandlinger er ferdige, og skal ikke ligge på benken.
            iverksettSøknadsbehandling(tac = tac)

            val oversikt = tac.benkContext.benkRepo.hentSøknader(søknaderCommand())

            oversikt.totalAntall shouldBe 1
            oversikt.totalAntallUfiltrert shouldBe 1

            val rad = oversikt.behandlinger.single()
            rad.id shouldBe underBehandling.id
            rad.felles.sakId shouldBe sakUnderBehandling.id
            rad.felles.fnr shouldBe søknad.fnr
            rad.felles.saksnummer shouldBe søknad.saksnummer
            rad.felles.startet shouldBe underBehandling.opprettet
            rad.felles.sistEndret shouldBe underBehandling.sistEndret
            rad.felles.saksbehandler shouldBe ObjectMother.saksbehandler().navIdent
            rad.felles.beslutter shouldBe null
            rad.felles.erUnderkjent shouldBe false
            rad.felles.ventestatus.erSattPåVent shouldBe false
            rad.felles.ventestatus.begrunnelse shouldBe null
            rad.felles.ventestatus.frist shouldBe null
            rad.status shouldBe BenkBehandlingsstatus.UNDER_BEHANDLING
            rad.søknadstype shouldBe BenkSøknadstype.DIGITAL
            rad.kravtidspunkt shouldBe søknad.mottatt
            rad.resultat shouldBe BenkSøknadsbehandlingResultat.INNVILGELSE
            rad.vedtaksperiode shouldBe underBehandling.vedtaksperiode.shouldNotBeNull()
            // Kommandoene på raden er de samme reglene som på selve behandlingen — dette pinner speilingen.
            rad.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe
                underBehandling.finnGyldigeKommandoer(ObjectMother.saksbehandler()) - SaksbehandlerBehandlingKommando.Avbryt
        }
    }

    /**
     * Papirsøknaden registreres etter den digitale, men kom inn til Nav før den.
     * Benken skal prioritere etter når søknaden kom inn, ikke etter når vi registrerte den.
     */
    @Test
    @IsolatedDatabaseTest
    fun `papirsøknad får mottatt dato som kravtidspunkt og sorteres foran en digital søknad som kom inn senere`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (digitalSak, digitalSøknad, _) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val papirMottatt = digitalSøknad.mottatt.toLocalDate().minusDays(10)
            val (papirSak, _) = opprettSakOgSøknad(tac = tac)
            startBehandlingAvManueltRegistrertSøknad(
                tac = tac,
                saksnummer = papirSak.saksnummer,
                journalpostId = "journalpost-papir",
                manueltSattSøknadMottattDato = papirMottatt,
            )

            val rader = tac.benkContext.benkRepo.hentSøknader(søknaderCommand()).behandlinger

            rader.map { it.felles.sakId } shouldBe listOf(papirSak.id, digitalSak.id)
            rader.first().søknadstype shouldBe BenkSøknadstype.PAPIR_SKJEMA
            rader.first().kravtidspunkt shouldBe papirMottatt.atStartOfDay()
            rader.last().kravtidspunkt shouldBe digitalSøknad.mottatt
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen viser underkjent og ventestatus`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakUnderkjent) = underkjenn(tac = tac)
            val (sakPåVent) = opprettSøknadsbehandlingOgSettPåVent(tac = tac)!!

            val oversikt = tac.benkContext.benkRepo.hentSøknader(søknaderCommand())

            oversikt.behandlinger.single { it.felles.sakId == sakUnderkjent.id }.felles.erUnderkjent shouldBe true
            oversikt.behandlinger.single { it.felles.sakId == sakPåVent.id }.felles.ventestatus.let {
                it.erSattPåVent shouldBe true
                (it.begrunnelse != null) shouldBe true
                (it.frist != null) shouldBe true
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `en underkjent behandling er ikke lenger underkjent når den er sendt til beslutning på nytt`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, behandlingId) = underkjenn(tac = tac)
            sendSøknadsbehandlingTilBeslutningForBehandlingId(tac, sak.id, behandlingId)

            val rad = tac.benkContext.benkRepo.hentSøknader(søknaderCommand()).behandlinger.single { it.felles.sakId == sak.id }

            rad.felles.erUnderkjent shouldBe false
            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).attesteringer.harVærtSendtTilbake() shouldBe true
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `skjulPåVent tar bort behandlingene som er satt på vent`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sakPåVent) = opprettSøknadsbehandlingOgSettPåVent(tac = tac)!!

            val repo = tac.benkContext.benkRepo

            repo.hentSøknader(søknaderCommand()).totalAntall shouldBe 2

            val filtrert = repo.hentSøknader(søknaderCommand(skjulPåVent = true))

            filtrert.totalAntall shouldBe 1
            filtrert.totalAntallUfiltrert shouldBe 2
            filtrert.behandlinger.none { it.felles.sakId == sakPåVent.id } shouldBe true
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen filtrerer på status, søknadstype, resultat og saksbehandler`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakKlarTilBehandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val (sakUnderBehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val repo = tac.benkContext.benkRepo

            repo.hentSøknader(søknaderCommand(status = BenkBehandlingsstatus.UNDER_BEHANDLING)).let {
                it.totalAntall shouldBe 1
                it.totalAntallUfiltrert shouldBe 2
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
            repo.hentSøknader(søknaderCommand(søknadstype = BenkSøknadstype.DIGITAL)).totalAntall shouldBe 2
            repo.hentSøknader(søknaderCommand(søknadstype = BenkSøknadstype.PAPIR_SKJEMA)).let {
                it.totalAntall shouldBe 0
                it.totalAntallUfiltrert shouldBe 2
                it.behandlinger shouldBe emptyList()
            }
            repo.hentSøknader(søknaderCommand(resultat = BenkSøknadsbehandlingResultat.INNVILGELSE)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
            repo.hentSøknader(søknaderCommand(resultat = BenkSøknadsbehandlingResultat.AVSLAG)).totalAntall shouldBe 0
            repo.hentSøknader(søknaderCommand(resultat = BenkSøknadsbehandlingResultat.IKKE_VALGT)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakKlarTilBehandling.id
            }
            repo.hentSøknader(søknaderCommand(saksbehandler = ObjectMother.saksbehandler().navIdent)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT)).totalAntall shouldBe 2
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_SAKSBEHANDLER)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakKlarTilBehandling.id
            }
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_BESLUTTER)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen filtrerer på identen som beslutter også`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val saksbehandlerOgBeslutter = ObjectMother.saksbehandlerOgBeslutter("Z999999")
            // Identen er saksbehandler på den første behandlingen og beslutter på den andre — filteret treffer begge.
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandlerOgBeslutter)
            val (sakUnderBeslutning, _, underBeslutningId, _) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            taRammebehandlinger(tac, listOf(sakUnderBeslutning.id to underBeslutningId), saksbehandlerOgBeslutter)

            val oversikt = tac.benkContext.benkRepo.hentSøknader(
                søknaderCommand(saksbehandler = saksbehandlerOgBeslutter.navIdent),
            )

            oversikt.totalAntall shouldBe 2
            oversikt.behandlinger.single { it.felles.sakId == sakUnderBeslutning.id }.let {
                it.felles.saksbehandler shouldBe ObjectMother.saksbehandler().navIdent
                it.felles.beslutter shouldBe saksbehandlerOgBeslutter.navIdent
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen filtrerer på ikke-tildelt saksbehandler, beslutter eller begge`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // Ingen av rollene tildelt — treffes av IKKE_TILDELT og IKKE_TILDELT_SAKSBEHANDLER.
            val (sakKlarTilBehandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            // Kun saksbehandler tildelt — treffes av IKKE_TILDELT og IKKE_TILDELT_BESLUTTER.
            val (sakUnderBehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            // Begge rollene tildelt — treffes ikke av noen av filtrene.
            val (sakUnderBeslutning, _, underBeslutningId, _) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            taRammebehandlinger(tac, listOf(sakUnderBeslutning.id to underBeslutningId), ObjectMother.beslutter())
            val repo = tac.benkContext.benkRepo

            repo.hentSøknader(søknaderCommand()).totalAntall shouldBe 3
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT)).let {
                it.totalAntall shouldBe 2
                it.behandlinger.map { b -> b.felles.sakId }.toSet() shouldBe
                    setOf(sakKlarTilBehandling.id, sakUnderBehandling.id)
            }
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_SAKSBEHANDLER)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakKlarTilBehandling.id
            }
            repo.hentSøknader(søknaderCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_BESLUTTER)).let {
                it.totalAntall shouldBe 1
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen gir identene som er tildelt en rad i fanen, ufiltrert`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // To rader med samme saksbehandler for å pinne at listen er distinct.
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sakTilBeslutning, _, tilBeslutningId, _) = sendSøknadsbehandlingTilBeslutning(
                tac = tac,
                saksbehandler = ObjectMother.saksbehandler("Z999999"),
            )
            taRammebehandlinger(tac, listOf(sakTilBeslutning.id to tilBeslutningId), ObjectMother.beslutter())
            val repo = tac.benkContext.benkRepo

            repo.hentSøknader(søknaderCommand()).let {
                it.saksbehandlere shouldBe listOf("Z12345", "Z999999")
                it.besluttere shouldBe listOf("B12345")
            }

            // Listene er ufiltrerte: en ident som filteret tar bort, skal fortsatt være et valg i nedtrekkslisten.
            repo.hentSøknader(søknaderCommand(saksbehandler = "Z999999")).let {
                it.totalAntall shouldBe 1
                it.saksbehandlere shouldBe listOf("Z12345", "Z999999")
                it.besluttere shouldBe listOf("B12345")
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen skjuler behandlinger innlogget saksbehandler har sendt til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // Kommandoens saksbehandler er ObjectMother.saksbehandler(), som også er standarden i byggerne.
            val (sakEgenTilBeslutning) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            val (sakEgenUnderBeslutning, _, underBeslutningId, _) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            taRammebehandlinger(tac, listOf(sakEgenUnderBeslutning.id to underBeslutningId), ObjectMother.beslutter())
            val (sakAnnensTilBeslutning) = sendSøknadsbehandlingTilBeslutning(
                tac = tac,
                saksbehandler = ObjectMother.saksbehandler("enAnnenSaksbehandler"),
            )
            val (sakEgenUnderBehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val repo = tac.benkContext.benkRepo

            repo.hentSøknader(søknaderCommand()).totalAntall shouldBe 4

            repo.hentSøknader(søknaderCommand(skjulVenterPåAnnenSaksbehandler = true)).let {
                it.totalAntall shouldBe 2
                it.totalAntallUfiltrert shouldBe 4
                it.behandlinger.none { rad -> rad.felles.sakId == sakEgenTilBeslutning.id } shouldBe true
                it.behandlinger.none { rad -> rad.felles.sakId == sakEgenUnderBeslutning.id } shouldBe true
                it.behandlinger.map { rad -> rad.felles.sakId }.toSet() shouldBe
                    setOf(sakAnnensTilBeslutning.id, sakEgenUnderBehandling.id)
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen sorterer stigende og synkende, og respekterer limit`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // Behandlingene opprettes med samme tidsstempel, så fnr er den eneste kolonnen sorteringen kan observeres på her.
            // Fnr-generatoren er strengt stigende, så fnrEn sorteres alltid før fnrTo.
            val fnrEn = ObjectMother.gyldigFnr()
            val fnrTo = ObjectMother.gyldigFnr()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = fnrTo)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = fnrEn)
            val repo = tac.benkContext.benkRepo

            fun kommando(retning: BenkSorteringRetning) =
                søknaderCommand(kolonne = BenkSøknaderKolonne.FNR, retning = retning)

            repo.hentSøknader(kommando(BenkSorteringRetning.ASC)).behandlinger.map { it.felles.fnr } shouldBe
                listOf(fnrEn, fnrTo)
            repo.hentSøknader(kommando(BenkSorteringRetning.DESC)).behandlinger.map { it.felles.fnr } shouldBe
                listOf(fnrTo, fnrEn)
            repo.hentSøknader(kommando(BenkSorteringRetning.ASC), limit = 1).let {
                // Limit kutter radene, men ikke tellingene: benken skal kunne si at den viser én av to.
                it.behandlinger.size shouldBe 1
                it.totalAntall shouldBe 2
            }
            repo.hentSøknader(kommando(BenkSorteringRetning.ASC), limit = 1, offset = 1).let {
                // Offset flytter vinduet uten å røre tellingene: side to viser den andre av to.
                it.behandlinger.map { rad -> rad.felles.fnr } shouldBe listOf(fnrTo)
                it.totalAntall shouldBe 2
            }
            repo.hentSøknader(kommando(BenkSorteringRetning.ASC), limit = 1, offset = 2).let {
                // En side forbi slutten er tom, ikke en feil.
                it.behandlinger shouldBe emptyList()
                it.totalAntall shouldBe 2
            }
            repo.hentSøknader(søknaderCommand()).behandlinger.size shouldBe 2
        }
    }

    /**
     * Prioriterte behandlinger skal alltid ligge øverst, uansett hvilken kolonne og retning saksbehandleren sorterer på.
     * Fnr-generatoren er strengt stigende, så den prioriterte i midten ville ellers ligget i midten i begge retninger.
     */
    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen viser prioriterte behandlinger øverst uansett sortering`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val fnrEn = ObjectMother.gyldigFnr()
            val fnrPrioritert = ObjectMother.gyldigFnr()
            val fnrTre = ObjectMother.gyldigFnr()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = fnrEn)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac = tac,
                fnr = fnrPrioritert,
                prioriteringBegrunnelse = "Bruker står uten inntekt",
            )
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = fnrTre)
            val repo = tac.benkContext.benkRepo

            fun sorterteRader(retning: BenkSorteringRetning) =
                repo.hentSøknader(søknaderCommand(kolonne = BenkSøknaderKolonne.FNR, retning = retning)).behandlinger

            sorterteRader(BenkSorteringRetning.ASC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrEn, fnrTre)
            sorterteRader(BenkSorteringRetning.DESC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrTre, fnrEn)
            sorterteRader(BenkSorteringRetning.ASC).map { it.prioritering } shouldBe
                listOf(BenkPrioritering("Bruker står uten inntekt"), null, null)
            // Mine-fanen gjenbruker fanens spørring, så prioriteringen gjelder der også.
            repo.hentMine(mineKommando()).getValue(BenkFane.SØKNADER).behandlinger.first().felles.fnr shouldBe fnrPrioritert
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen viser prioriterte behandlinger øverst uansett sortering`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val fnrEn = ObjectMother.gyldigFnr()
            val fnrPrioritert = ObjectMother.gyldigFnr()
            val fnrTre = ObjectMother.gyldigFnr()
            listOf(fnrEn, fnrPrioritert, fnrTre).forEach { fnr ->
                val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac, fnr = fnr)
                oppdaterRevurderingStans(
                    tac = tac,
                    sakId = sak.id,
                    behandlingId = revurdering.id,
                    prioriteringBegrunnelse = if (fnr == fnrPrioritert) "Haster" else null,
                )
            }
            val repo = tac.benkContext.benkRepo

            fun sorterteRader(retning: BenkSorteringRetning) =
                repo.hentRevurderinger(
                    command(BenkRevurderingerFiltrering(null, null, null), BenkRevurderingerKolonne.FNR, retning),
                ).behandlinger

            sorterteRader(BenkSorteringRetning.ASC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrEn, fnrTre)
            sorterteRader(BenkSorteringRetning.DESC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrTre, fnrEn)
            sorterteRader(BenkSorteringRetning.ASC).map { it.prioritering } shouldBe
                listOf(BenkPrioritering("Haster"), null, null)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen sorterer på ventestatusfrist, med rader uten frist sist uansett retning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakSent) = opprettSøknadsbehandlingOgSettPåVent(tac = tac, frist = 10.januar(2026))!!
            val (sakTidlig) = opprettSøknadsbehandlingOgSettPåVent(tac = tac, frist = 5.januar(2026))!!
            val (sakIkkePåVent) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val repo = tac.benkContext.benkRepo

            fun sorterteSaker(retning: BenkSorteringRetning) =
                repo.hentSøknader(søknaderCommand(kolonne = BenkSøknaderKolonne.VENTESTATUS_FRIST, retning = retning))
                    .behandlinger.map { it.felles.sakId }

            sorterteSaker(BenkSorteringRetning.ASC) shouldBe listOf(sakTidlig.id, sakSent.id, sakIkkePåVent.id)
            sorterteSaker(BenkSorteringRetning.DESC) shouldBe listOf(sakSent.id, sakTidlig.id, sakIkkePåVent.id)
        }
    }

    /**
     * Tiltaket har ikke startet, så den automatiske behandlingen settes på vent med `venter_til` og uten frist.
     * Benken viser tidspunktet den venter til adskilt fra fristen.
     */
    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen viser tidspunktet en automatisk behandling venter til adskilt fra fristen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = 1.juni(2025),
                    tom = 30.juni(2025),
                    status = TiltakDeltakerstatus.VenterPåOppstart,
                ),
            )
            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling = behandling,
                correlationId = CorrelationId.generate(),
            )
            val venterTil = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).venterTil.shouldNotBeNull()

            tac.benkContext.benkRepo.hentSøknader(søknaderCommand()).behandlinger.single().felles.ventestatus.let {
                it.erSattPåVent shouldBe true
                it.frist shouldBe null
                it.venterTil shouldBe venterTil
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen tilbyr hent tilbake på en automatisk behandlet søknadsbehandling klar til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val saksbehandler = ObjectMother.saksbehandler()
            val (_, _, opprettetBehandling) = opprettAutomatiskBehandlingKlarTilBeslutning(tac = tac)
            val behandling = tac.behandlingContext.rammebehandlingRepo.hent(opprettetBehandling.id)

            val rad = tac.benkContext.benkRepo.hentSøknader(søknaderCommand()).behandlinger.single()

            rad.status shouldBe BenkBehandlingsstatus.KLAR_TIL_BESLUTNING
            rad.felles.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            rad.felles.beslutter shouldBe null
            rad.felles.ventestatus.erSattPåVent shouldBe false
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(SaksbehandlerBehandlingKommando.HentTilbake)
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe behandling.finnGyldigeKommandoer(saksbehandler) - SaksbehandlerBehandlingKommando.Avbryt
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen sorterer på sist endret`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            // Den tikkende klokka gjør at den andre saken får et senere sist_endret enn den første.
            val (sakFørst) = opprettSøknadsbehandlingOgSettPåVent(tac = tac)!!
            val (sakSist) = opprettSøknadsbehandlingOgSettPåVent(tac = tac)!!
            val repo = tac.benkContext.benkRepo

            fun sorterteSaker(retning: BenkSorteringRetning) =
                repo.hentSøknader(søknaderCommand(kolonne = BenkSøknaderKolonne.SIST_ENDRET, retning = retning))
                    .behandlinger.map { it.felles.sakId }

            sorterteSaker(BenkSorteringRetning.ASC) shouldBe listOf(sakFørst.id, sakSist.id)
            sorterteSaker(BenkSorteringRetning.DESC) shouldBe listOf(sakSist.id, sakFørst.id)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen sorterer på resultat, der ikke-valgt er en vanlig verdi`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakAvslag) = opprettSøknadsbehandlingUnderBehandlingMedAvslag(tac = tac)
            val (sakInnvilgelse) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sakIkkeValgt) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val repo = tac.benkContext.benkRepo

            fun sorterteSaker(retning: BenkSorteringRetning) =
                repo.hentSøknader(søknaderCommand(kolonne = BenkSøknaderKolonne.RESULTAT, retning = retning))
                    .behandlinger.map { it.felles.sakId }

            sorterteSaker(BenkSorteringRetning.ASC) shouldBe listOf(sakAvslag.id, sakIkkeValgt.id, sakInnvilgelse.id)
            sorterteSaker(BenkSorteringRetning.DESC) shouldBe listOf(sakInnvilgelse.id, sakIkkeValgt.id, sakAvslag.id)
        }
    }

    /**
     * En søknadsbehandling der saksbehandler ikke har valgt vedtaksperiode ennå, har ingen vedtaksperiode.
     * Den skal ligge nederst uansett retning, på linje med de andre kolonnene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen viser og sorterer på vedtaksperiode, med rader uten vedtaksperiode sist uansett retning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val tidligPeriode = 1.januar(2025) til 31.mars(2025)
            val senPeriode = 1.april(2025) til 30.juni(2025)
            val (sakSen) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac = tac,
                innvilgelsesperioder = ObjectMother.innvilgelsesperioder(senPeriode),
            )
            val (sakTidlig) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac = tac,
                innvilgelsesperioder = ObjectMother.innvilgelsesperioder(tidligPeriode),
            )
            val (sakUten) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val repo = tac.benkContext.benkRepo

            fun sorterteRader(retning: BenkSorteringRetning) =
                repo.hentSøknader(søknaderCommand(kolonne = BenkSøknaderKolonne.VEDTAKSPERIODE, retning = retning))
                    .behandlinger.map { it.felles.sakId to it.vedtaksperiode }

            sorterteRader(BenkSorteringRetning.ASC) shouldBe listOf(
                sakTidlig.id to tidligPeriode,
                sakSen.id to senPeriode,
                sakUten.id to null,
            )
            sorterteRader(BenkSorteringRetning.DESC) shouldBe listOf(
                sakSen.id to senPeriode,
                sakTidlig.id to tidligPeriode,
                sakUten.id to null,
            )
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen viser åpne revurderinger`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            oppdaterRevurderingStans(tac = tac, sakId = sak.id, behandlingId = revurdering.id)
            val repo = tac.benkContext.benkRepo

            val oversikt = repo.hentRevurderinger(revurderingerCommand())

            oversikt.totalAntall shouldBe 1
            oversikt.behandlinger.single().let {
                it.felles.sakId shouldBe sak.id
                it.felles.saksbehandler shouldBe ObjectMother.saksbehandler().navIdent
                it.id shouldBe revurdering.id
                it.status shouldBe BenkBehandlingsstatus.UNDER_BEHANDLING
                it.resultat shouldBe BenkRevurderingResultat.STANS
                it.vedtaksperiode shouldBe tac.sakContext.sakRepo.hentForSakId(sak.id)!!
                    .hentRammebehandling(revurdering.id)!!.vedtaksperiode.shouldNotBeNull()
                it.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe
                    revurdering.finnGyldigeKommandoer(ObjectMother.saksbehandler()) - SaksbehandlerBehandlingKommando.KonverterRevurdering - SaksbehandlerBehandlingKommando.Avbryt
            }

            repo.hentRevurderinger(revurderingerCommand(resultat = BenkRevurderingResultat.STANS)).totalAntall shouldBe 1
            repo.hentRevurderinger(
                revurderingerCommand(resultat = BenkRevurderingResultat.OMGJØRING),
            ).totalAntall shouldBe 0
            repo.hentRevurderinger(
                revurderingerCommand(status = BenkBehandlingsstatus.KLAR_TIL_BESLUTNING),
            ).totalAntall shouldBe 0
            repo.hentRevurderinger(
                revurderingerCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT),
            ).totalAntall shouldBe 1
            repo.hentRevurderinger(
                revurderingerCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_SAKSBEHANDLER),
            ).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen viser og filtrerer på ubestemte revurderinger`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (_, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val repo = tac.benkContext.benkRepo

            repo.hentRevurderinger(revurderingerCommand()).behandlinger.single().let {
                it.id shouldBe revurdering.id
                it.resultat shouldBe BenkRevurderingResultat.UBESTEMT
            }
            repo.hentRevurderinger(revurderingerCommand(resultat = BenkRevurderingResultat.UBESTEMT)).totalAntall shouldBe 1
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen tilbyr hent tilbake på en automatisk behandlet revurdering klar til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val saksbehandler = ObjectMother.saksbehandler()
            val (_, revurdering) = opprettAutomatiskStansKlarTilBeslutning(tac)

            val rad = tac.benkContext.benkRepo.hentRevurderinger(revurderingerCommand()).behandlinger.single()

            rad.status shouldBe BenkBehandlingsstatus.KLAR_TIL_BESLUTNING
            rad.felles.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(SaksbehandlerBehandlingKommando.HentTilbake)
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe revurdering.finnGyldigeKommandoer(saksbehandler) - SaksbehandlerBehandlingKommando.Avbryt
        }
    }

    /**
     * Jobben for endringer i tiltaksdeltakelse oppretter stansen under automatisk behandling.
     * Den skal vises på benken på samme måte som en søknadsbehandling under automatisk behandling.
     */
    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen viser revurderinger under automatisk behandling`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val revurdering = opprettAutomatiskRevurdering(tac) {
                it.medPeriode(tilOgMed = 20.april(2025)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)
            }
            val repo = tac.benkContext.benkRepo

            repo.hentRevurderinger(revurderingerCommand()).let { oversikt ->
                oversikt.totalAntall shouldBe 1
                oversikt.behandlinger.single().let {
                    it.id shouldBe revurdering.id
                    it.felles.sakId shouldBe revurdering.sakId
                    it.felles.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                    it.status shouldBe BenkBehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                    it.resultat shouldBe BenkRevurderingResultat.STANS
                    // Kommandoene på raden er de samme reglene som på selve behandlingen — dette pinner speilingen.
                    it.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe
                        revurdering.finnGyldigeKommandoer(ObjectMother.saksbehandler()) - SaksbehandlerBehandlingKommando.Avbryt
                }
            }
            repo.hentRevurderinger(
                revurderingerCommand(status = BenkBehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING),
            ).totalAntall shouldBe 1
            repo.hentPersoner(BenkFane.REVURDERINGER) shouldBe listOf(revurdering.fnr)
            repo.hentAntallPerFane(ObjectMother.saksbehandler().navIdent).revurderinger.totalt shouldBe 1
        }
    }

    /**
     * Iverksetter en innvilgelse og lar jobben for endringer i tiltaksdeltakelse opprette en revurdering under automatisk behandling når deltakelsen endres til [nåtilstand].
     */
    private suspend fun ApplicationTestBuilder.opprettAutomatiskRevurdering(
        tac: TestApplicationContextMedPostgres,
        nåtilstand: (TiltaksdeltakelseIntern) -> TiltaksdeltakelseIntern,
    ): Rammebehandling {
        val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = ObjectMother.innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
        )
        tac.oppdaterTiltaksdeltakelse(sak.fnr, nåtilstand(deltakelse))
        tac.tiltakContext.tiltaksdeltakerRepo.registrerUbehandletEndring(
            id = deltakelse.internDeltakelseId,
            sakId = sak.id,
            tidspunkt = nå(tac.clock).minusMinutes(20),
        )
        tac.behandlingContext.oppdatertTiltaksdeltakelseJobb.håndterUbehandledeEndringer()
        return tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last()
            .also { it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING }
    }

    @Test
    @IsolatedDatabaseTest
    fun `revurderingsfanen skjuler behandlinger innlogget saksbehandler har sendt til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            oppdaterRevurderingStans(tac = tac, sakId = sak.id, behandlingId = revurdering.id)
            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, revurdering.id)
            // En revurdering under behandling hos samme saksbehandler skal fortsatt vises.
            val (sakUnderBehandling) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            val repo = tac.benkContext.benkRepo

            repo.hentRevurderinger(revurderingerCommand()).totalAntall shouldBe 2

            repo.hentRevurderinger(revurderingerCommand(skjulVenterPåAnnenSaksbehandler = true)).let {
                it.totalAntall shouldBe 1
                it.totalAntallUfiltrert shouldBe 2
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser meldekortbehandling uten meldeperioder`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, meldekortbehandling) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = emptyList(),
            )!!

            tac.benkContext.benkRepo.hentMeldekort(meldekortCommand()).behandlinger.single().let {
                it.id shouldBe meldekortbehandling.id
                it.typeOgAntall() shouldBe Triple(BenkMeldekortType.MELDEKORTBEHANDLING, 0, 0)
                it.meldeperioder shouldBe emptyList()
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser meldekortbehandlinger med status og periode`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakUtenBeregning, _, _, meldekortbehandling) =
                iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)!!
            val (sakMedBeregning, _, _, meldekortbehandlingMedBeregning) =
                iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac = tac)!!
            val repo = tac.benkContext.benkRepo

            val oversikt = repo.hentMeldekort(meldekortCommand())

            oversikt.totalAntall shouldBe 2
            oversikt.behandlinger.single { it.felles.sakId == sakUtenBeregning.id }.let {
                it.id shouldBe meldekortbehandling.id
                it.typeOgAntall() shouldBe Triple(BenkMeldekortType.MELDEKORTBEHANDLING, 1, 0)
                it.status shouldBe BenkBehandlingsstatus.UNDER_BEHANDLING
                it.meldeperioder shouldBe listOf(meldekortbehandling.periode)
                it.felles.saksbehandler shouldBe ObjectMother.saksbehandler().navIdent
                it.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe
                    meldekortbehandling.finnGyldigeKommandoer(ObjectMother.saksbehandler()) - SaksbehandlerBehandlingKommando.Avbryt
            }
            oversikt.behandlinger.single { it.felles.sakId == sakMedBeregning.id }.let {
                it.status shouldBe BenkBehandlingsstatus.KLAR_TIL_BESLUTNING
                it.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe
                    meldekortbehandlingMedBeregning.finnGyldigeKommandoer(ObjectMother.saksbehandler()) - SaksbehandlerBehandlingKommando.Avbryt
            }

            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.MELDEKORT_TIL_ETTERKONTROLL)).totalAntall shouldBe 0
            repo.hentMeldekort(
                meldekortCommand(status = BenkBehandlingsstatus.KLAR_TIL_BESLUTNING),
            ).totalAntall shouldBe 1
            repo.hentMeldekort(meldekortCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT)).totalAntall shouldBe 2
            repo.hentMeldekort(
                meldekortCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_SAKSBEHANDLER),
            ).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser prioriterte behandlinger øverst uansett sortering`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val fnrEn = ObjectMother.gyldigFnr()
            val fnrPrioritert = ObjectMother.gyldigFnr()
            val fnrTre = ObjectMother.gyldigFnr()
            listOf(fnrEn, fnrPrioritert, fnrTre).forEach { fnr ->
                val (sak, _, _, meldekortbehandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac, fnr = fnr)!!
                oppdaterMeldekortbehandling(
                    tac = tac,
                    sakId = sak.id,
                    meldekortId = meldekortbehandling.id,
                    prioriteringBegrunnelse = if (fnr == fnrPrioritert) "Haster" else null,
                )
            }
            val repo = tac.benkContext.benkRepo

            fun sorterteRader(retning: BenkSorteringRetning) =
                repo.hentMeldekort(
                    command(BenkMeldekortFiltrering(null, null, null), BenkMeldekortKolonne.FNR, retning),
                ).behandlinger

            sorterteRader(BenkSorteringRetning.ASC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrEn, fnrTre)
            sorterteRader(BenkSorteringRetning.DESC).map { it.felles.fnr } shouldBe listOf(fnrPrioritert, fnrTre, fnrEn)
            sorterteRader(BenkSorteringRetning.ASC).map { it.prioritering } shouldBe
                listOf(BenkPrioritering("Haster"), null, null)
            // Mine-fanen gjenbruker fanens spørring, så prioriteringen gjelder der også.
            repo.hentMine(mineKommando()).getValue(BenkFane.MELDEKORT).behandlinger.first().felles.fnr shouldBe fnrPrioritert
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser alle meldeperiodene en behandling dekker, i kronologisk rekkefølge`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val kjeder = sak.meldeperiodeKjeder.take(2)

            opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                // Sender i omvendt rekkefølge for å verifisere at benken sorterer dem.
                kjedeIder = kjeder.reversed().map { it.kjedeId },
            )!!

            val oversikt = tac.benkContext.benkRepo.hentMeldekort(meldekortCommand())

            oversikt.behandlinger.single().meldeperioder shouldBe kjeder.map { it.periode }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen samler innsendte og korrigerte meldekort som venter på behandling, på én rad per sak`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            // Første kort i kjeden behandles automatisk; korrigeringen etterpå faller til manuell behandling og havner på benken.
            mottaAutomatiskMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()
            tac.utbetalingContext.oppdaterUtbetalingsstatusJobb.oppdaterUtbetalingsstatus()
            val (_, korrigering) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 1)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            val oversikt = repo.hentMeldekort(meldekortCommand())

            // Raden dekker begge kjedene, og har id-en til det sist mottatte meldekortet.
            oversikt.behandlinger.single().let {
                it.typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 1)
                it.id shouldBe innsendt.id
                it.felles.startet shouldBe korrigering.mottatt
                it.felles.sistEndret shouldBe innsendt.mottatt
                it.meldeperioder shouldBe sak.meldeperiodeKjeder.take(2).map { kjede -> kjede.periode }
                it.status shouldBe BenkBehandlingsstatus.KLAR_TIL_BEHANDLING
                it.felles.saksbehandler shouldBe null
                // Meldekort som venter på at noen starter en behandling, har ingen behandling å utføre kommandoer på.
                it.finnGyldigeKommandoer(ObjectMother.saksbehandler()) shouldBe emptyList()
            }

            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.MELDEKORT_TIL_ETTERKONTROLL)).totalAntall shouldBe 0
            repo.hentMeldekort(meldekortCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT)).totalAntall shouldBe 1
            // Raden har begge innsendingstypene, og hører derfor til begge i filteret.
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.FØRSTE_INNSENDING)).totalAntall shouldBe 1
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.KORRIGERING)).totalAntall shouldBe 1

            // Når kjeden med korrigeringen er under behandling, står det innsendte meldekortet igjen alene på raden.
            opprettMeldekortbehandlingForSakId(tac = tac, sakId = sak.id, kjedeId = korrigering.kjedeId)!!

            val alle = repo.hentMeldekort(meldekortCommand())
            // Kjeden er behandlet automatisk før, så behandlingen er en korrigering.
            alle.behandlinger.map { it.typeOgAntall() }.toSet() shouldBe setOf(
                Triple(BenkMeldekortType.MELDEKORTBEHANDLING, 0, 1),
                Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0),
            )
            alle.behandlinger.single { it.type == BenkMeldekortType.UBEHANDLET_MELDEKORT }.let {
                it.id shouldBe innsendt.id
                it.felles.startet shouldBe innsendt.mottatt
                it.meldeperioder shouldBe listOf(sak.meldeperiodeKjeder[1].periode)
            }

            // Når typene er fordelt på hver sin rad, gir filteret bare raden med typen.
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.FØRSTE_INNSENDING))
                .behandlinger.map { it.typeOgAntall() } shouldBe listOf(Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0))
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.KORRIGERING))
                .behandlinger.map { it.typeOgAntall() } shouldBe listOf(Triple(BenkMeldekortType.MELDEKORTBEHANDLING, 0, 1))
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser nyeste meldekort som innsendt når det erstattet en ubehandlet førstegangsinnsending`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            // Begge mottas før jobben kjører, så førstegangsinnsendingen erstattes av det nyeste, som venter på manuell behandling.
            val (_, førstegangsinnsending) = mottaAutomatiskMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            val (_, nyeste) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(førstegangsinnsending.id)!!
                .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FINNES_NYERE_MELDEKORT
            tac.benkContext.benkRepo.hentMeldekort(meldekortCommand()).behandlinger.single().let {
                it.id shouldBe nyeste.id
                it.typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0)
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser ikke eldre meldekort på kjeden mens det nyeste venter på automatisk behandling`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            // Den åpne stansen gjør at det nyeste meldekortet blir stående i køen for automatisk behandling.
            val (sak) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            val (_, eldre) = mottaAutomatiskMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            val (_, nyeste) = mottaAutomatiskMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
            // Det eldre meldekortet markeres først som erstattet når det nyeste er ferdig behandlet.
            brukersMeldekortRepo.hentForMeldekortId(eldre.id)!!.let {
                it.behandletAutomatiskStatus shouldBe eldre.behandletAutomatiskStatus
                it.behandlesAutomatisk shouldBe true
            }
            brukersMeldekortRepo.hentForMeldekortId(nyeste.id)!!.let {
                it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.ER_UNDER_REVURDERING
                it.behandlesAutomatisk shouldBe true
            }
            tac.benkContext.benkRepo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 0
        }
    }

    /**
     * Første meldekort behandles automatisk fredag 2. mai 2025.
     * Lørdagen er ikke en virkedag, så korrigeringen prioriteres om den mottas innen utgangen av mandag 5. mai.
     * Korrigeringen og meldekortet for neste kjede legges i samme akkumulator, som arver prioriteringen og erstatter radene for meldekortene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser akkumulatoren med prioriteringen fra korrigering som ikke kunne behandles automatisk`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            mottaAutomatiskMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()
            tac.utbetalingContext.oppdaterUtbetalingsstatusJobb.oppdaterUtbetalingsstatus()
            mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
            mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 1)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().let {
                it.type shouldBe BenkMeldekortType.MELDEKORTBEHANDLING
                it.prioritering shouldBe BenkPrioritering(
                    "Korrigert meldekort ble mottatt kort tid etter forrige meldekort for perioden, men kunne ikke behandles automatisk.",
                )
                it.status shouldBe BenkBehandlingsstatus.KLAR_TIL_BEHANDLING
                it.felles.saksbehandler shouldBe null
                it.meldeperioder shouldBe listOf(sak.meldeperiodeKjeder[0].periode, sak.meldeperiodeKjeder[1].periode)
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser ventestatus, og skjulPåVent tar bort raden`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val frist = LocalDate.now(tac.clock).plusWeeks(1)
            val (sak, _, _, meldekortbehandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)!!
            settMeldekortbehandlingPåVent(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                saksbehandlerEllerBeslutter = ObjectMother.saksbehandler(),
                begrunnelse = "Venter på dokumentasjon",
                frist = frist,
            )
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().felles.ventestatus.let {
                it.erSattPåVent shouldBe true
                it.begrunnelse shouldBe "Venter på dokumentasjon"
                it.frist shouldBe frist
            }

            repo.hentMeldekort(meldekortCommand(skjulPåVent = true)).let {
                it.totalAntall shouldBe 0
                it.totalAntallUfiltrert shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen skjuler behandlinger innlogget saksbehandler har sendt til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac = tac)!!
            // En meldekortbehandling under behandling hos samme saksbehandler skal fortsatt vises.
            val (sakUnderBehandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)!!
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 2

            repo.hentMeldekort(meldekortCommand(skjulVenterPåAnnenSaksbehandler = true)).let {
                it.totalAntall shouldBe 1
                it.totalAntallUfiltrert shouldBe 2
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser ikke innsendt meldekort når en nyere behandling finnes for kjeden`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0)

            // Behandlingen har behandlet meldekortet, så det faller bort fra benken.
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!

            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 0

            // Korrigeringen er mottatt etter iverksettelsen, og er derfor ikke behandlet.
            mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 0, 1)

            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!

            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser ikke meldekort der behandlingen er avbrutt i ettertid`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0)

            val (_, behandling, _) = opprettMeldekortbehandlingForSakId(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().type shouldBe BenkMeldekortType.MELDEKORTBEHANDLING

            // Avbrytelsen markerer meldekortet som behandlet, så det kommer ikke tilbake på benken.
            avbrytMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = behandling.id)!!

            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser korrigering inntil den åpne behandlingen er oppdatert`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val (_, behandling, _) = opprettMeldekortbehandlingForSakId(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().type shouldBe BenkMeldekortType.MELDEKORTBEHANDLING

            // Den åpne behandlingen er ikke knyttet til korrigeringen, så begge radene vises.
            mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            // Rekkefølgen mellom de to radene er udefinert — begge dekker samme kjede, og sekundærsorteringen på sak skiller dem ikke.
            repo.hentMeldekort(meldekortCommand()).let {
                it.totalAntall shouldBe 2
                it.behandlinger.map { rad -> rad.type }.toSet() shouldBe
                    setOf(BenkMeldekortType.MELDEKORTBEHANDLING, BenkMeldekortType.UBEHANDLET_MELDEKORT)
            }

            // Når behandlingen lagres, knyttes den til korrigeringen, og korrigeringen faller bort.
            oppdaterMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = behandling.id)!!

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().type shouldBe BenkMeldekortType.MELDEKORTBEHANDLING
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser korrigering mottatt mens behandlingen var til beslutning, også etter at behandlingen er iverksatt`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val (_, tilBeslutning) = opprettOgBesluttertarMeldekortbehanding(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!
            mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 2

            // Iverksettelsen er nyere enn korrigeringen, men behandlingen ble ikke lagret etter at korrigeringen kom, så korrigeringen er ikke behandlet.
            iverksettMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = tilBeslutning.id)!!

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 0, 1)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser ikke meldekort som er erstattet av en nyere innsending som er behandlet automatisk`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, eldre) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0)

            val meldeperiode = sak.meldeperiodeKjeder[0].hentSisteMeldeperiode()
            val (_, nyere) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = meldeperiode.id,
                sakId = sak.id,
                dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
                journalpostId = UUID.randomUUID().toString(),
            )
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            // Den automatiske behandlingen knyttes også til det eldste meldekortet, som dermed er behandlet, selv om det nyere er grunnlaget.
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.brukersMeldekort.associate { it.id to (it.behandlingId != null) } shouldBe
                mapOf(nyere!!.id to true, eldre.id to true)
            repo.hentMeldekort(meldekortCommand()).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortfanen viser meldekort markert til etterkontroll i en egen type inntil de er behandlet`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, innsendt) = mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 0)
            mottaManueltMeldekortForKjede(tac, sak, kjedeIndeks = 1)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val repo = tac.benkContext.benkRepo

            // Markeringen settes bare av V289, så testen setter den direkte.
            (tac.sessionFactory as PostgresSessionFactory).withSession { session ->
                session.run(
                    queryOf(
                        "update meldekort_bruker set til_etterkontroll = true where id = :id",
                        mapOf("id" to innsendt.id.toString()),
                    ).asUpdate,
                )
            }

            // Etterkontrollen går foran de andre typene på raden, og raden hører bare til etterkontrolltypen i filteret.
            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.MELDEKORT_TIL_ETTERKONTROLL, 2, 0)
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.MELDEKORT_TIL_ETTERKONTROLL)).totalAntall shouldBe 1
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.FØRSTE_INNSENDING)).totalAntall shouldBe 0

            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = innsendt.kjedeId)!!

            repo.hentMeldekort(meldekortCommand()).behandlinger.single().typeOgAntall() shouldBe Triple(BenkMeldekortType.UBEHANDLET_MELDEKORT, 1, 0)
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.MELDEKORT_TIL_ETTERKONTROLL)).totalAntall shouldBe 0
            repo.hentMeldekort(meldekortCommand(type = BenkMeldekortTypefilter.FØRSTE_INNSENDING)).totalAntall shouldBe 1
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `klagefanen viser åpne klagebehandlinger`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val saksbehandler = ObjectMother.saksbehandler("saksbehandlerKlagebehandling")
            val (sakAvvist, klageAvvist) = opprettSakOgKlagebehandlingTilAvvisning(tac = tac)!!
            val (sakMedResultat, _, klageMedResultat) = opprettSakOgKlagebehandlingTilOpprettholdelse(tac = tac)!!
            val (sakTilVurdering, _, _, klageTilVurdering) =
                iverksettSøknadsbehandlingOgOpprettKlagebehandlingTilVurdering(tac = tac)!!
            val repo = tac.benkContext.benkRepo

            val oversikt = repo.hentKlager(klageCommand())

            oversikt.totalAntall shouldBe 3
            oversikt.behandlinger.single { it.felles.sakId == sakAvvist.id }.let {
                it.id shouldBe klageAvvist.id
                it.felles.saksbehandler shouldBe saksbehandler.navIdent
                it.felles.beslutter shouldBe null
                it.felles.erUnderkjent shouldBe false
                it.status shouldBe BenkKlagebehandlingStatus.UNDER_BEHANDLING
                it.resultat shouldBe BenkKlagebehandlingResultat.AVVIST
                it.felles.startet shouldBe klageAvvist.opprettet
            }
            oversikt.behandlinger.single { it.felles.sakId == sakMedResultat.id }.let {
                it.resultat shouldBe BenkKlagebehandlingResultat.OPPRETTHOLDT
                it.felles.sistEndret shouldBe klageMedResultat.sistEndret
            }
            // En klage med oppfylte formkrav som ikke er vurdert ennå, har ikke noe resultat.
            oversikt.behandlinger.single { it.felles.sakId == sakTilVurdering.id }.let {
                it.id shouldBe klageTilVurdering.id
                it.resultat shouldBe null
            }

            repo.hentKlager(klageCommand(resultat = BenkKlagebehandlingResultat.OPPRETTHOLDT)).totalAntall shouldBe 1
            repo.hentKlager(klageCommand(resultat = BenkKlagebehandlingResultat.OMGJØR)).totalAntall shouldBe 0
            repo.hentKlager(klageCommand(status = BenkKlagebehandlingStatus.UNDER_BEHANDLING)).totalAntall shouldBe 3
            repo.hentKlager(klageCommand(saksbehandler = saksbehandler.navIdent)).totalAntall shouldBe 3
            repo.hentKlager(klageCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT)).totalAntall shouldBe 3
            repo.hentKlager(klageCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_SAKSBEHANDLER)).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `klagefanen viser ventestatus, og skjulPåVent tar bort raden`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, klage) = opprettSakOgKlagebehandlingTilAvvisning(tac = tac)!!
            settKlagebehandlingPåVent(
                tac = tac,
                sakId = sak.id,
                klagebehandlingId = klage.id,
                begrunnelse = "Venter på svar fra bruker",
                frist = 13.februar(2026),
            )!!
            val repo = tac.benkContext.benkRepo

            repo.hentKlager(klageCommand()).behandlinger.single().felles.ventestatus.let {
                it.erSattPåVent shouldBe true
                it.begrunnelse shouldBe "Venter på svar fra bruker"
                it.frist shouldBe 13.februar(2026)
            }

            repo.hentKlager(klageCommand(skjulPåVent = true)).let {
                it.totalAntall shouldBe 0
                it.totalAntallUfiltrert shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `klagefanen viser klage mottatt fra klageinstans som klar til ferdigstilling`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, mottattFraKa, _) = opprettSakOgMottaOppretholdtKlagebehandlingFraKa(tac = tac)!!

            val oversikt = tac.benkContext.benkRepo.hentKlager(klageCommand())

            oversikt.behandlinger.single().let {
                it.felles.sakId shouldBe sak.id
                it.id shouldBe mottattFraKa.id
                it.status shouldBe BenkKlagebehandlingStatus.KLAR_TIL_FERDIGSTILLING
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `tilbakekrevingsfanen viser åpne tilbakekrevinger med utledet status`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakTilBehandling, tilBehandling) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            val (sakTilGodkjenning) = opprettTilbakekrevingBehandlingTilGodkjenning(tac = tac)
            val repo = tac.benkContext.benkRepo

            val oversikt = repo.hentTilbakekrevinger(tilbakekrevingCommand())

            oversikt.totalAntall shouldBe 2
            oversikt.behandlinger.single { it.felles.sakId == sakTilBehandling.id }.let {
                it.id shouldBe tilBehandling.id
                it.status shouldBe BenkTilbakekrevingStatus.TIL_BEHANDLING
                it.kilde shouldBe BenkTilbakekrevingKilde.MELDEKORT
                it.beløp shouldBe tilBehandling.totaltFeilutbetaltBeløp
                it.kravgrunnlagPeriode shouldBe tilBehandling.kravgrunnlagTotalPeriode
                it.felles.saksbehandler shouldBe null
                it.felles.beslutter shouldBe null
                it.felles.erUnderkjent shouldBe false
                it.felles.ventestatus.erSattPåVent shouldBe false
                it.finnGyldigeKommandoer(ObjectMother.tilbakekrevingSaksbehandler()) shouldBe
                    tilBehandling.gyldigeKommandoer(ObjectMother.tilbakekrevingSaksbehandler())
            }
            oversikt.behandlinger.single { it.felles.sakId == sakTilGodkjenning.id }.status shouldBe
                BenkTilbakekrevingStatus.TIL_GODKJENNING

            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(status = BenkTilbakekrevingStatus.TIL_BEHANDLING),
            ).totalAntall shouldBe 1
            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(kilde = BenkTilbakekrevingKilde.MELDEKORT),
            ).totalAntall shouldBe 2
            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(kilde = BenkTilbakekrevingKilde.RAMMEVEDTAK),
            ).totalAntall shouldBe 0
            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT),
            ).totalAntall shouldBe 2
            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(saksbehandler = BenkFiltrering.IKKE_TILDELT_BESLUTTER),
            ).totalAntall shouldBe 0
            // Minstebeløpsfilteret er benkens eneste tallfilter, og skal kutte begge veier.
            repo.hentTilbakekrevinger(tilbakekrevingCommand(minstebeløp = 1)).totalAntall shouldBe 2
            repo.hentTilbakekrevinger(tilbakekrevingCommand(minstebeløp = 1_000_000)).totalAntall shouldBe 0
            // Begge behandlingene får samme klokke-styrte kravgrunnlagperiode, så rekkefølgen er ikke observerbar — spørringen skal bare gå gjennom.
            repo.hentTilbakekrevinger(
                tilbakekrevingCommand(kolonne = BenkTilbakekrevingKolonne.KRAVGRUNNLAG_PERIODE),
            ).totalAntall shouldBe 2
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `tilbakekrevingsfanen utleder under-statuser fra hvem som har tatt behandlingen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakTilBehandling, tilBehandling) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            val (sakTilGodkjenning, tilGodkjenning) = opprettTilbakekrevingBehandlingTilGodkjenning(tac = tac)
            tildelTilbakekrevingBehandling(tac = tac, sakId = sakTilBehandling.id, tilbakekrevingId = tilBehandling.id)!!
            // Tildelingen går beslutter-veien når behandlingen er til godkjenning.
            tildelTilbakekrevingBehandling(
                tac = tac,
                sakId = sakTilGodkjenning.id,
                tilbakekrevingId = tilGodkjenning.id,
                saksbehandler = ObjectMother.tilbakekrevingBeslutter("beslutterSomTar"),
            )!!

            val oversikt = tac.benkContext.benkRepo.hentTilbakekrevinger(tilbakekrevingCommand())

            oversikt.totalAntall shouldBe 2
            oversikt.behandlinger.single { it.felles.sakId == sakTilBehandling.id }.let {
                it.status shouldBe BenkTilbakekrevingStatus.UNDER_BEHANDLING
                it.felles.saksbehandler shouldBe "saksbehandlerSomTar"
            }
            oversikt.behandlinger.single { it.felles.sakId == sakTilGodkjenning.id }.let {
                it.status shouldBe BenkTilbakekrevingStatus.UNDER_GODKJENNING
                it.felles.beslutter shouldBe "beslutterSomTar"
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `tilbakekrevingsfanen viser venter-status, og skjulPåVent tar bort raden`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, tilBehandling) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            sendTilbakekrevingHendelseOgKjørJobb(
                tac = tac,
                sak = sak,
                tilbakeBehandlingId = tilBehandling.tilbakeBehandlingId,
                behandlingsstatus = "TIL_BEHANDLING",
                forrigeBehandlingsstatus = "TIL_BEHANDLING",
                venterGjenopptas = 28.februar(2026),
            )
            val repo = tac.benkContext.benkRepo

            repo.hentTilbakekrevinger(tilbakekrevingCommand()).behandlinger.single().felles.ventestatus.let {
                it.erSattPåVent shouldBe true
                it.begrunnelse shouldBe "AVVENTER_BRUKERUTTALELSE"
                it.frist shouldBe 28.februar(2026)
            }

            repo.hentTilbakekrevinger(tilbakekrevingCommand(skjulPåVent = true)).let {
                it.totalAntall shouldBe 0
                it.totalAntallUfiltrert shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `tilbakekrevingsfanen skjuler behandlinger innlogget saksbehandler har sendt til godkjenning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakTilGodkjenning, tilBehandling) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            tildelTilbakekrevingBehandling(
                tac = tac,
                sakId = sakTilGodkjenning.id,
                tilbakekrevingId = tilBehandling.id,
                saksbehandler = ObjectMother.tilbakekrevingSaksbehandler(),
            )!!
            sendTilbakekrevingHendelseOgKjørJobb(
                tac = tac,
                sak = tac.sakContext.sakRepo.hentForSakId(sakTilGodkjenning.id)!!,
                tilbakeBehandlingId = tilBehandling.tilbakeBehandlingId,
                behandlingsstatus = "TIL_GODKJENNING",
                forrigeBehandlingsstatus = "TIL_BEHANDLING",
            )
            // En behandling under behandling hos samme saksbehandler skal fortsatt vises.
            val (sakUnderBehandling, underBehandling) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            tildelTilbakekrevingBehandling(
                tac = tac,
                sakId = sakUnderBehandling.id,
                tilbakekrevingId = underBehandling.id,
                saksbehandler = ObjectMother.tilbakekrevingSaksbehandler(),
            )!!
            val repo = tac.benkContext.benkRepo

            repo.hentTilbakekrevinger(tilbakekrevingCommand()).let {
                it.totalAntall shouldBe 2
                it.behandlinger.single { rad -> rad.felles.sakId == sakTilGodkjenning.id }.status shouldBe
                    BenkTilbakekrevingStatus.TIL_GODKJENNING
            }

            repo.hentTilbakekrevinger(tilbakekrevingCommand(skjulVenterPåAnnenSaksbehandler = true)).let {
                it.totalAntall shouldBe 1
                it.totalAntallUfiltrert shouldBe 2
                it.behandlinger.single().felles.sakId shouldBe sakUnderBehandling.id
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `tilbakekrevingsfanen viser opprettede behandlinger, men ikke avsluttede`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            // Legacy-benken viste ikke OPPRETTET; v2 viser den bevisst, slik at saksbehandler ser behandlingen før noen har tatt den.
            val (sakKunOpprettet) = iverksettSøknadsbehandlingOgMeldekortbehandling(tac = tac)!!
            sendTilbakekrevingHendelseOgKjørJobb(
                tac = tac,
                sak = tac.sakContext.sakRepo.hentForSakId(sakKunOpprettet.id)!!,
                tilbakeBehandlingId = "tilbake-kun-opprettet",
                behandlingsstatus = "OPPRETTET",
                forrigeBehandlingsstatus = null,
            )
            val (sakAvsluttet, tilbakekrevingSomAvsluttes) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            sendTilbakekrevingHendelseOgKjørJobb(
                tac = tac,
                sak = sakAvsluttet,
                tilbakeBehandlingId = tilbakekrevingSomAvsluttes.tilbakeBehandlingId,
                behandlingsstatus = "AVSLUTTET",
                forrigeBehandlingsstatus = "TIL_BEHANDLING",
            )

            val oversikt = tac.benkContext.benkRepo.hentTilbakekrevinger(tilbakekrevingCommand())

            oversikt.totalAntall shouldBe 1
            oversikt.behandlinger.single().let {
                it.felles.sakId shouldBe sakKunOpprettet.id
                it.status shouldBe BenkTilbakekrevingStatus.OPPRETTET
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `hver fane gir personene som har en rad i fanen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val søknad = ObjectMother.gyldigFnr()
            val revurdering = ObjectMother.gyldigFnr()
            val meldekort = ObjectMother.gyldigFnr()
            val klage = ObjectMother.gyldigFnr()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = søknad)
            val (sak, _, _, åpenRevurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac, fnr = revurdering)
            oppdaterRevurderingStans(tac = tac, sakId = sak.id, behandlingId = åpenRevurdering.id)
            iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac, fnr = meldekort)
            opprettSakOgKlagebehandlingTilAvvisning(tac = tac, fnr = klage)
            val (tilbakekrevingSak) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)

            val repo = tac.benkContext.benkRepo

            repo.hentPersoner(BenkFane.SØKNADER) shouldBe listOf(søknad)
            repo.hentPersoner(BenkFane.REVURDERINGER) shouldBe listOf(revurdering)
            repo.hentPersoner(BenkFane.MELDEKORT) shouldBe listOf(meldekort)
            repo.hentPersoner(BenkFane.KLAGE) shouldBe listOf(klage)
            repo.hentPersoner(BenkFane.TILBAKEKREVING) shouldBe listOf(tilbakekrevingSak.fnr)
            shouldThrow<IllegalArgumentException> { repo.hentPersoner(BenkFane.MINE) }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `personavgrensningen tar bort radene til andre personer i alle fanene`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val søknad = ObjectMother.gyldigFnr()
            val revurdering = ObjectMother.gyldigFnr()
            val meldekort = ObjectMother.gyldigFnr()
            val klage = ObjectMother.gyldigFnr()
            val sistOpprettet = ObjectMother.gyldigFnr()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = søknad)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, fnr = sistOpprettet)
            val (sak, _, _, åpenRevurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac, fnr = revurdering)
            oppdaterRevurderingStans(tac = tac, sakId = sak.id, behandlingId = åpenRevurdering.id)
            iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac, fnr = meldekort)
            opprettSakOgKlagebehandlingTilAvvisning(tac = tac, fnr = klage)
            val (tilbakekrevingSak) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)

            val repo = tac.benkContext.benkRepo

            // Avgrensningen skjer før limit: den sist opprettede kommer sist i sorteringen, men er likevel den ene raden på siden.
            repo.hentSøknader(søknaderCommand().avgrensTil(setOf(sistOpprettet)), limit = 1).let {
                it.behandlinger.map { rad -> rad.fnr } shouldBe listOf(sistOpprettet)
                it.totalAntall shouldBe 1
            }

            val søknader = repo.hentSøknader(søknaderCommand().avgrensTil(setOf(søknad)))
            søknader.totalAntall shouldBe 1
            søknader.totalAntallUfiltrert shouldBe 2
            søknader.behandlinger.map { it.fnr } shouldBe listOf(søknad)
            repo.hentSøknader(søknaderCommand().avgrensTil(emptySet())).totalAntall shouldBe 0

            repo.hentRevurderinger(revurderingerCommand().avgrensTil(setOf(revurdering))).totalAntall shouldBe 1
            repo.hentRevurderinger(revurderingerCommand().avgrensTil(emptySet())).totalAntall shouldBe 0
            repo.hentMeldekort(meldekortCommand().avgrensTil(setOf(meldekort))).totalAntall shouldBe 1
            repo.hentMeldekort(meldekortCommand().avgrensTil(emptySet())).totalAntall shouldBe 0
            repo.hentKlager(klageCommand().avgrensTil(setOf(klage))).totalAntall shouldBe 1
            repo.hentKlager(klageCommand().avgrensTil(emptySet())).totalAntall shouldBe 0
            repo.hentTilbakekrevinger(tilbakekrevingCommand().avgrensTil(setOf(tilbakekrevingSak.fnr))).totalAntall shouldBe 1
            repo.hentTilbakekrevinger(tilbakekrevingCommand().avgrensTil(emptySet())).totalAntall shouldBe 0
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `antall per fane telles uten filter`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            oppdaterRevurderingStans(tac = tac, sakId = sak.id, behandlingId = revurdering.id)
            iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)
            opprettSakOgKlagebehandlingTilAvvisning(tac = tac)
            opprettTilbakekrevingBehandlingTilBehandling(tac = tac)

            tac.benkContext.benkRepo.hentAntallPerFane(ObjectMother.saksbehandler().navIdent) shouldBe
                BenkAntallPerFane(
                    søknader = BenkFaneantall(totalt = 1, klarTilBehandling = 0, klarTilBeslutning = 0),
                    revurderinger = BenkFaneantall(totalt = 1, klarTilBehandling = 0, klarTilBeslutning = 0),
                    meldekort = BenkFaneantall(totalt = 1, klarTilBehandling = 0, klarTilBeslutning = 0),
                    klage = BenkFaneantall(totalt = 1, klarTilBehandling = 0, klarTilBeslutning = 0),
                    // Tilbakekrevingen er ikke tildelt noen, og er derfor klar til behandling.
                    tilbakekreving = BenkFaneantall(totalt = 1, klarTilBehandling = 1, klarTilBeslutning = 0),
                    // Klagen er tildelt en annen saksbehandler, og tilbakekrevingen er ikke tildelt noen.
                    mine = BenkFaneantall(totalt = 3, klarTilBehandling = 0, klarTilBeslutning = 0),
                )

            // Mine-tallet er per innlogget saksbehandler, til forskjell fra de andre fanenes.
            tac.benkContext.benkRepo.hentAntallPerFane("Z000000").let {
                it.mine.totalt shouldBe 0
                it.søknader.totalt shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `antall per fane teller radene som er klare til behandling og beslutning, uten dem på vent`() {
        // Den automatiske meldekortjobben kjører bare når økonomisystemet kan være åpent.
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val meg = ObjectMother.saksbehandler()
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            // Å sette en behandling på vent gir den status klar til behandling, men den er ikke klar.
            opprettSøknadsbehandlingOgSettPåVent(tac = tac, saksbehandler = meg)
            sendSøknadsbehandlingTilBeslutning(tac = tac, saksbehandler = meg)
            iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac = tac, saksbehandler = meg)
            opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            opprettTilbakekrevingBehandlingTilGodkjenning(tac = tac)
            // Et innsendt meldekort som ingen har tatt tak i, er klart til behandling.
            val (sakInnsendt) = iverksettSøknadsbehandling(tac = tac)
            mottaManueltMeldekortForKjede(tac, sakInnsendt)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val antall = tac.benkContext.benkRepo.hentAntallPerFane(meg.navIdent)

            antall.søknader shouldBe BenkFaneantall(totalt = 3, klarTilBehandling = 1, klarTilBeslutning = 1)
            antall.revurderinger shouldBe BenkFaneantall(totalt = 0, klarTilBehandling = 0, klarTilBeslutning = 0)
            antall.meldekort shouldBe BenkFaneantall(totalt = 2, klarTilBehandling = 1, klarTilBeslutning = 1)
            antall.klage shouldBe BenkFaneantall(totalt = 0, klarTilBehandling = 0, klarTilBeslutning = 0)
            // Tilbakekreving har egne statuser for de to stegene: til behandling og til godkjenning.
            antall.tilbakekreving shouldBe BenkFaneantall(totalt = 2, klarTilBehandling = 1, klarTilBeslutning = 1)
            // Mine er radene den innloggede har sendt til beslutning, og som venter på en beslutter.
            antall.mine shouldBe BenkFaneantall(totalt = 2, klarTilBehandling = 0, klarTilBeslutning = 2)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen viser behandlingene tildelt innlogget saksbehandler, som én seksjon per fane`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val meg = ObjectMother.tilbakekrevingSaksbehandler()
            val (sakSøknad, _, søknadsbehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sakRevurdering, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)
            oppdaterRevurderingStans(tac = tac, sakId = sakRevurdering.id, behandlingId = revurdering.id)
            val (sakMeldekort, _, _, meldekortbehandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)!!
            val (sakKlage, klagebehandling, _) = opprettSakOgKlagebehandlingTilAvvisning(tac = tac, saksbehandler = meg)!!
            val (sakTilbakekreving, tilbakekreving) = opprettTilbakekrevingBehandlingTilBehandling(tac = tac)
            tildelTilbakekrevingBehandling(tac, sakTilbakekreving.id, tilbakekreving.id, meg)!!

            // Ikke mine: en behandling tildelt noen andre, og et innsendt meldekort som venter på at noen tar det.
            val (sakAnnen) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac = tac,
                saksbehandler = ObjectMother.saksbehandler("Z999999"),
            )
            val (sakInnsendt) = iverksettSøknadsbehandling(tac = tac)
            mottaManueltMeldekortForKjede(tac, sakInnsendt)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val seksjoner = tac.benkContext.benkRepo.hentMine(mineKommando())

            seksjoner.keys.toList() shouldBe listOf(
                BenkFane.SØKNADER,
                BenkFane.REVURDERINGER,
                BenkFane.MELDEKORT,
                BenkFane.KLAGE,
                BenkFane.TILBAKEKREVING,
            )
            // Det ufiltrerte totalet er «mine i seksjonen», ikke alle i fanen.
            seksjoner.values.forEach {
                it.totalAntall shouldBe 1
                it.totalAntallUfiltrert shouldBe 1
            }

            (seksjoner.getValue(BenkFane.SØKNADER).behandlinger.single() as BenkSøknadsbehandling).let {
                it.felles.sakId shouldBe sakSøknad.id
                it.id shouldBe søknadsbehandling.id
                it.status shouldBe BenkBehandlingsstatus.UNDER_BEHANDLING
                it.resultat shouldBe BenkSøknadsbehandlingResultat.INNVILGELSE
                it.felles.saksbehandler shouldBe meg.navIdent
            }
            (seksjoner.getValue(BenkFane.REVURDERINGER).behandlinger.single() as BenkRevurdering).let {
                it.id shouldBe revurdering.id
                it.resultat shouldBe BenkRevurderingResultat.STANS
            }
            (seksjoner.getValue(BenkFane.MELDEKORT).behandlinger.single() as BenkMeldekort).let {
                it.felles.sakId shouldBe sakMeldekort.id
                it.id shouldBe meldekortbehandling.id
                it.type shouldBe BenkMeldekortType.MELDEKORTBEHANDLING
            }
            (seksjoner.getValue(BenkFane.KLAGE).behandlinger.single() as BenkKlagebehandling).let {
                it.felles.sakId shouldBe sakKlage.id
                it.id shouldBe klagebehandling.id
                it.resultat shouldBe BenkKlagebehandlingResultat.AVVIST
            }
            (seksjoner.getValue(BenkFane.TILBAKEKREVING).behandlinger.single() as BenkTilbakekreving).let {
                it.id shouldBe tilbakekreving.id
                it.status shouldBe BenkTilbakekrevingStatus.UNDER_BEHANDLING
                it.kravgrunnlagPeriode shouldBe tilbakekreving.kravgrunnlagTotalPeriode
            }

            // Den andre saksbehandleren ser sin egen behandling — og bare den.
            tac.benkContext.benkRepo.hentMine(mineKommando(innlogget = ObjectMother.saksbehandler("Z999999"))).let {
                it.getValue(BenkFane.SØKNADER).behandlinger.single().felles.sakId shouldBe sakAnnen.id
                it.values.sumOf { oversikt -> oversikt.totalAntall } shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen treffer identen som beslutter, også på tilbakekreving`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val beslutter = ObjectMother.saksbehandlerOgBeslutter(
                navIdent = "Z888888",
                roller = Saksbehandlerroller(
                    Saksbehandlerrolle.SAKSBEHANDLER,
                    Saksbehandlerrolle.BESLUTTER,
                    Saksbehandlerrolle.TILBAKEKREVING,
                ),
            )
            val (sakUnderBeslutning, _, underBeslutningId, _) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            val (sakTilGodkjenning, tilGodkjenning) = opprettTilbakekrevingBehandlingTilGodkjenning(tac = tac)
            val repo = tac.benkContext.benkRepo

            repo.hentMine(mineKommando(innlogget = beslutter)).values.sumOf { it.totalAntall } shouldBe 0

            taRammebehandlinger(tac, listOf(sakUnderBeslutning.id to underBeslutningId), beslutter)
            tildelTilbakekrevingBehandling(
                tac = tac,
                sakId = sakTilGodkjenning.id,
                tilbakekrevingId = tilGodkjenning.id,
                saksbehandler = beslutter,
            )!!

            repo.hentMine(mineKommando(innlogget = beslutter)).let {
                it.getValue(BenkFane.SØKNADER).behandlinger.single().felles.let { rad ->
                    rad.sakId shouldBe sakUnderBeslutning.id
                    rad.saksbehandler shouldBe ObjectMother.saksbehandler().navIdent
                    rad.beslutter shouldBe beslutter.navIdent
                }
                (it.getValue(BenkFane.TILBAKEKREVING).behandlinger.single() as BenkTilbakekreving).let { rad ->
                    rad.felles.sakId shouldBe sakTilGodkjenning.id
                    rad.status shouldBe BenkTilbakekrevingStatus.UNDER_GODKJENNING
                    rad.felles.beslutter shouldBe beslutter.navIdent
                }
            }
            repo.hentAntallPerFane(beslutter.navIdent).mine.totalt shouldBe 2
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen avgrenser til én seksjon, og filtrerer på skjulPåVent og skjulEgneTilBeslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakUnderBehandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            val (sakMeldekort) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac = tac)!!
            // Sendt til beslutning av meg, men fortsatt «min» som saksbehandler.
            sendSøknadsbehandlingTilBeslutning(tac = tac)
            // En behandling under behandling som settes på vent mister saksbehandleren sin.
            // For å få en på-vent-rad som fortsatt er «min», settes den på vent fra under beslutning — da beholdes saksbehandleren.
            val beslutter = ObjectMother.saksbehandlerOgBeslutter("Z777777")
            val (sakPåVent, _, påVentId, _) = sendSøknadsbehandlingTilBeslutning(tac = tac)
            taRammebehandlinger(tac, listOf(sakPåVent.id to påVentId), beslutter)
            settRammebehandlingPåVent(
                tac = tac,
                sakId = sakPåVent.id,
                rammebehandlingId = påVentId,
                saksbehandler = beslutter,
            )!!
            val repo = tac.benkContext.benkRepo

            repo.hentMine(mineKommando()).let {
                it.getValue(BenkFane.SØKNADER).totalAntall shouldBe 3
                it.getValue(BenkFane.MELDEKORT).totalAntall shouldBe 1
            }
            repo.hentMine(mineKommando(fane = BenkFane.MELDEKORT)).let {
                it.keys shouldBe setOf(BenkFane.MELDEKORT)
                it.getValue(BenkFane.MELDEKORT).behandlinger.single().felles.sakId shouldBe sakMeldekort.id
            }
            repo.hentMine(mineKommando(fane = BenkFane.SØKNADER, skjulPåVent = true)).getValue(BenkFane.SØKNADER).let {
                it.totalAntall shouldBe 2
                it.totalAntallUfiltrert shouldBe 3
                it.behandlinger.none { b -> b.felles.sakId == sakPåVent.id } shouldBe true
            }
            repo.hentMine(mineKommando(fane = BenkFane.SØKNADER, skjulEgneTilBeslutning = true)).getValue(BenkFane.SØKNADER).let {
                it.behandlinger.map { b -> b.felles.sakId } shouldBe listOf(sakUnderBehandling.id)
                it.totalAntallUfiltrert shouldBe 3
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen sorterer hver seksjon med fanens egne kolonner`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)

            val sortering = BenkMineSortering(
                søknader = BenkSortering(BenkSøknaderKolonne.SIST_ENDRET, BenkSorteringRetning.DESC),
            )
            tac.benkContext.benkRepo.hentMine(mineKommando(sortering = sortering)).getValue(BenkFane.SØKNADER)
                .behandlinger.also { it.size shouldBe 3 }
                .zipWithNext().forEach { (før, etter) ->
                    (før.felles.sistEndret >= etter.felles.sistEndret) shouldBe true
                }
        }
    }

    /**
     * Sender en behandling_endret-hendelse fra tilbakekrevingskomponenten og kjører hendelsejobben, slik hendelsene flyter i prod.
     * Dekker tilstandene tilbakekreving-builderne ikke har egne funksjoner for: venter, OPPRETTET uten videre flyt og AVSLUTTET.
     */
    private fun sendTilbakekrevingHendelseOgKjørJobb(
        tac: TestApplicationContextMedPostgres,
        sak: Sak,
        tilbakeBehandlingId: String,
        behandlingsstatus: String,
        forrigeBehandlingsstatus: String?,
        totaltFeilutbetaltBeløp: BigDecimal = BigDecimal("1000.00"),
        venterGjenopptas: LocalDate? = null,
    ) {
        val venterJson = venterGjenopptas?.let { """{"grunn": "AVVENTER_BRUKERUTTALELSE", "gjenopptas": "$it"}""" } ?: "null"
        val forrigeJson = forrigeBehandlingsstatus?.let { "\"$it\"" } ?: "null"

        @Language("JSON")
        val hendelseJson = """
            {
                "hendelsestype": "behandling_endret",
                "versjon": 1,
                "eksternFagsakId": "${sak.saksnummer.verdi}",
                "hendelseOpprettet": "${nå(tac.clock).plusSeconds(30)}",
                "eksternBehandlingId": "${sak.utbetalinger.first().id.uuidPart()}",
                "tilbakekreving": {
                    "behandlingId": "$tilbakeBehandlingId",
                    "sakOpprettet": "${nå(tac.clock)}",
                    "varselSendt": null,
                    "behandlingsstatus": "$behandlingsstatus",
                    "forrigeBehandlingsstatus": $forrigeJson,
                    "totaltFeilutbetaltBeløp": ${totaltFeilutbetaltBeløp.toPlainString()},
                    "venter": $venterJson,
                    "saksbehandlingURL": "https://tilbakekreving.nav.no/behandling/$tilbakeBehandlingId",
                    "fullstendigPeriode": {
                        "fom": "${LocalDate.now(tac.clock).minusMonths(1)}",
                        "tom": "${LocalDate.now(tac.clock)}"
                    }
                }
            }
        """.trimIndent()

        val hendelseId = konsumerTilbakekrevingshendelse(
            key = sak.fnr.verdi,
            value = hendelseJson,
            tilbakekrevingHendelseRepo = tac.tilbakekrevingContext.tilbakekrevingHendelseRepo,
            clock = tac.clock,
        )!!
        // Jobbens kø-spørring går på tvers av saker, så vi kjører kun vår egen hendelse.
        tac.tilbakekrevingContext.behandleTilbakekrevingHendelserJobb.håndterHendelse(hendelseId)
    }

    /** Sender inn et rent brukers meldekort via motta-ruta, klart for automatisk behandling. */
    private suspend fun ApplicationTestBuilder.mottaAutomatiskMeldekortForKjede(
        tac: TestApplicationContextMedPostgres,
        sak: Sak,
        kjedeIndeks: Int = 0,
    ): Pair<Sak, BrukersMeldekort> {
        val meldeperiode = sak.meldeperiodeKjeder[kjedeIndeks].hentSisteMeldeperiode()
        val (oppdatertSak, brukersMeldekort, _) = mottaMeldekortRequest(
            tac = tac,
            meldeperiodeId = meldeperiode.id,
            sakId = sak.id,
            dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
            journalpostId = UUID.randomUUID().toString(),
        )
        return oppdatertSak to brukersMeldekort!!
    }

    /**
     * Sender inn brukers meldekort via motta-ruta, og markerer det som gitt opp uten å legge det i en akkumulator.
     * Meldekort som gis opp nå, havner i sakens akkumulator, så meldekortfanen viser bare meldekort fra bruker som ble gitt opp før akkumulatoren fantes, eller som ikke kunne legges i den.
     * Hjelperen skriver derfor statusen direkte, slik jobben gjorde før akkumulatoren.
     */
    private suspend fun ApplicationTestBuilder.mottaManueltMeldekortForKjede(
        tac: TestApplicationContextMedPostgres,
        sak: Sak,
        kjedeIndeks: Int = 0,
    ): Pair<Sak, BrukersMeldekort> {
        val (oppdatertSak, brukersMeldekort) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks)
        tac.meldekortContext.brukersMeldekortRepo.oppdaterAutomatiskBehandletStatus(
            meldekortId = brukersMeldekort.id,
            status = MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR,
            behandlesAutomatisk = false,
            metadata = brukersMeldekort.behandletAutomatiskForsøkshistorikk,
            prioritering = null,
        )
        return oppdatertSak to brukersMeldekort
    }

    /** Kategorien vises i én kolonne og antallet første innsendinger og korrigeringer i en annen, så de sjekkes samlet. */
    private fun BenkMeldekort.typeOgAntall() = Triple(type, antallFørsteInnsendinger, antallKorrigeringer)
}

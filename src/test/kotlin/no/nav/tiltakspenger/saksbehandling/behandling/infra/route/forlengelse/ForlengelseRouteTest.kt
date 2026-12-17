package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.forlengelse

import arrow.core.nonEmptyListOf
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juli
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periode.toDTO
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.tilIkkeTomPeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnMedBarnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV1
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2
import no.nav.tiltakspenger.saksbehandling.barnetillegg.lagreBarnetilleggSomV1
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.BarnSomFyller16
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengerRammevedtak
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.tiltaksdeltakelsenSomForlenges
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.RevurderingsresultatType
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.SøknadsbehandlingsresultatType
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.tilOppdaterBarnetilleggDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.AntallDagerPerMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelseForTiltakDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperiodeForTiltakDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperioderDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.RammebehandlingResultatTypeDTO
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggForBarnISøknaden
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggMedIdent
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperiode
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.forhåndsvisVedtaksbrevForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterForlengelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendRevurderingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startForlengelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.søknad.domene.BarnetilleggFraSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv
import org.json.JSONObject
import org.junit.jupiter.api.Test
import java.time.LocalDate

/**
 * Vedtaket som forlenges, innvilger 1. januar til 31. mars 2025.
 * Tiltaksdeltakelsen varer til 30. juni 2025, så vedtaket kan forlenges frem til da.
 */
class ForlengelseRouteTest {
    private val vedtaksperiode = 1.januar(2025) til 31.mars(2025)

    private suspend fun ApplicationTestBuilder.iverksettVedtakSomKanForlenges(
        tac: TestApplicationContext,
        barnetillegg: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        barnFraSøknad: List<BarnetilleggFraSøknad> = emptyList(),
        barnetilleggForSøknad: ((Søknad) -> Barnetillegg)? = null,
    ): Pair<Sak, Rammevedtak> {
        val deltakelse = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val (sak, _, vedtak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelse),
            barnetillegg = barnetillegg,
            barnFraSøknad = barnFraSøknad,
            barnetilleggForSøknad = barnetilleggForSøknad,
        )
        return sak to vedtak
    }

    private suspend fun ApplicationTestBuilder.startOgOppdaterForlengelse(
        tac: TestApplicationContext,
        sak: Sak,
        vedtak: Rammevedtak,
        barnetillegg: Barnetillegg? = null,
    ): Rammebehandling {
        val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
        return oppdaterForlengelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = forlengelse.id,
            tilOgMed = 31.mai(2025),
            barnetillegg = barnetillegg,
            begrunnelseVilkårsvurdering = "Tiltaket er forlenget",
            fritekstTilVedtaksbrev = "Vedtaket ditt er forlenget",
        ).second
    }

    private suspend fun ApplicationTestBuilder.sendTilBeslutningOgTa(tac: TestApplicationContext, sakId: SakId, behandling: Rammebehandling) {
        sendRevurderingTilBeslutningForBehandlingId(tac, sakId, behandling.id)
        taRammebehandlinger(tac, behandlinger = listOf(sakId to behandling.id), saksbehandler = ObjectMother.beslutter())
    }

    /** To barn med barnetillegg i vedtaket, der det eldste fyller 16 år 1. mai 2025, midt i forlengelsen. */
    private val barnFraSøknadDerEttFyller16 = listOf(
        barnetilleggMedIdent(fødselsdato = 1.januar(2015)),
        barnetilleggMedIdent(fødselsdato = 1.mai(2009)),
    )

    private suspend fun ApplicationTestBuilder.iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac: TestApplicationContext) =
        iverksettVedtakSomKanForlenges(
            tac = tac,
            barnFraSøknad = barnFraSøknadDerEttFyller16,
            barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)),
        )

    /** Barna som fyller 16 år, i brevet som forhåndsvises for forlengelsen med [tilOgMed] og eventuelt [barnetillegg] valgt av saksbehandler. */
    private suspend fun ApplicationTestBuilder.barnSomFyller16IForhåndsvisning(
        tac: TestApplicationContext,
        sakId: SakId,
        behandling: Rammebehandling,
        tilOgMed: LocalDate = 31.mai(2025),
        barnetillegg: Barnetillegg? = null,
    ): BarnSomFyller16? {
        forhåndsvisVedtaksbrevForBehandlingId(
            tac = tac,
            sakId = sakId,
            behandlingId = behandling.id,
            resultat = RammebehandlingResultatTypeDTO.FORLENGELSE,
            tilOgMed = tilOgMed,
            barnetillegg = barnetillegg?.tilOppdaterBarnetilleggDTO(),
        )
        return tac.forlengelsesbrev.last().also { it.forhåndsvisning shouldBe true }.barnSomFyller16
    }

    /** Barna som fyller 16 år, i vedtaksbrevet som journalføres når [behandling] iverksettes. */
    private suspend fun ApplicationTestBuilder.barnSomFyller16IJournalførtBrev(
        tac: TestApplicationContext,
        sakId: SakId,
        behandling: Rammebehandling,
    ): BarnSomFyller16? {
        sendTilBeslutningOgTa(tac, sakId, behandling)
        iverksettForBehandlingId(tac, sakId, behandling.id).shouldNotBeNull()
        return tac.forlengelsesbrev.last().also { it.forhåndsvisning shouldBe false }.barnSomFyller16
    }

    private fun Rammebehandling.barnetilleggsperioder(): List<PeriodeMedVerdi<AntallBarn>> =
        barnetilleggsperioder.shouldNotBeNull().perioderMedVerdi.toList()

    private fun feil(status: Int) = ForventetRespons(status, contentType = "application/json; charset=UTF-8")

    private fun String.skalHaFeilkode(kode: String) {
        JSONObject(this).getString("kode") shouldBe kode
    }

    /** Innvilgelsesperiodene for en forlengelse der hver tiltaksdeltakelse har sine egne perioder. */
    private fun forlengelsesperioder(
        tiltak: List<Pair<TiltaksdeltakerId, List<Periode>>>,
        antallDager: List<Pair<Periode, Int>>,
        erReversertOpphør: Boolean = false,
    ) = InnvilgelsesperioderDTO(
        tiltak = tiltak.map { (id, perioder) ->
            InnvilgelseForTiltakDTO(
                internDeltakelseId = id.toString(),
                erReversertOpphør = erReversertOpphør,
                perioder = perioder.map { InnvilgelsesperiodeForTiltakDTO(it.toDTO()) },
            )
        },
        antallDagerPerMeldeperiode = antallDager.map { (periode, antall) -> AntallDagerPerMeldeperiodeDTO(periode.toDTO(), antall) },
    )

    /** To tiltaksdeltakelser i vedtaket som forlenges, der den korte varer til 30. april og den lange til 30. juni 2025. */
    private suspend fun ApplicationTestBuilder.iverksettVedtakMedToTiltaksdeltakelser(
        tac: TestApplicationContext,
    ): Triple<Sak, Rammevedtak, Pair<TiltaksdeltakerId, TiltaksdeltakerId>> {
        val kortDeltakelse = tac.tiltaksdeltakelse(1.januar(2025) til 30.april(2025))
        val langDeltakelse = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = kortDeltakelse,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, kortDeltakelse),
        )
        iverksettSøknadsbehandling(
            tac = tac,
            sakId = sak.id,
            fnr = sak.fnr,
            tiltaksdeltakelse = langDeltakelse,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, langDeltakelse),
        )
        val (_, vedtak) = iverksettRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            innvilgelsesperioder = innvilgelsesperioder(
                innvilgelsesperiode(vedtaksperiode, nonEmptyListOf(kortDeltakelse, langDeltakelse)),
            ),
        )
        return Triple(sak, vedtak, kortDeltakelse.internDeltakelseId to langDeltakelse.internDeltakelseId)
    }

    /**
     * To tiltaksdeltakelser som varer til 30. juni 2025, der vedtaket som forlenges, innvilger A i hele vedtaksperioden og B til og med februar.
     * Begge søknadene har [barnFraSøknad], og [barnetillegg] lager barnetillegget i søknadsbehandlingene og vedtaket fra søknaden.
     */
    private suspend fun ApplicationTestBuilder.iverksettVedtakDerBSlutterIFebruar(
        tac: TestApplicationContext,
        barnFraSøknad: List<BarnetilleggFraSøknad> = emptyList(),
        barnetillegg: ((Søknad) -> Barnetillegg)? = null,
    ): Triple<Sak, Rammevedtak, Pair<TiltaksdeltakelseIntern, TiltaksdeltakelseIntern>> {
        val deltakelseA = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val deltakelseB = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelseA,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseA),
            barnFraSøknad = barnFraSøknad,
            barnetilleggForSøknad = barnetillegg,
        )
        val (_, søknadB) = iverksettSøknadsbehandling(
            tac = tac,
            sakId = sak.id,
            fnr = sak.fnr,
            tiltaksdeltakelse = deltakelseB,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseB),
            barnFraSøknad = barnFraSøknad,
            barnetilleggForSøknad = barnetillegg,
        )
        val (_, vedtak) = iverksettRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            innvilgelsesperioder = innvilgelsesperioder(
                innvilgelsesperiode(1.januar(2025) til 28.februar(2025), nonEmptyListOf(deltakelseA, deltakelseB)),
                innvilgelsesperiode(1.mars(2025) til 31.mars(2025), deltakelseA),
            ),
            barnetilleggRevurdering = barnetillegg?.invoke(søknadB) ?: Barnetillegg.utenBarnetillegg(),
        )
        return Triple(sak, vedtak, deltakelseA to deltakelseB)
    }

    /** Barnetillegg valgt av saksbehandler, med antall barn per periode. */
    private fun antallBarn(vararg perioder: Pair<Periode, Int>): Barnetillegg = barnetillegg(
        periodiseringAntallBarn = perioder.map { (periode, antall) -> PeriodeMedVerdi(AntallBarn(antall), periode) }.tilIkkeTomPeriodisering(),
    )

    private fun Rammebehandling.tiltakOgAntallDager() = innvilgelsesperioder.shouldNotBeNull().periodisering.perioderMedVerdi.map {
        Triple(it.periode, it.verdi.tiltaksdeltakelser.map { deltakelse -> deltakelse.internDeltakelseId }.toSet(), it.verdi.antallDagerPerMeldeperiode.value)
    }

    @Test
    fun `forlenger vedtaket fra dagen etter det slutter til ny til og med-dato`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)

            val (_, startet, startetJson) = startForlengelse(tac, sak.id, vedtak.id)!!
            startet.resultat shouldBe Revurderingsresultat.Forlengelse.opprett(ForlengerRammevedtak(vedtak.id, 1.april(2025)))
            startetJson.getString("resultat") shouldBe "FORLENGELSE"
            startetJson.getString("forlengerRammevedtakId") shouldBe vedtak.id.toString()
            startetJson.getString("forlengesFraOgMed") shouldBe "2025-04-01"

            val (_, oppdatert, oppdatertJson) = oppdaterForlengelse(tac, sak.id, startet.id, tilOgMed = 31.mai(2025))
            JSONObject(oppdatertJson).getBoolean("harEndretBarnetillegg") shouldBe false
            JSONObject(oppdatertJson).getJSONArray("tiltaksdeltakelserIVedtaket").toString() shouldEqualJson
                """[{"internDeltakelseId":"${vedtak.valgteTiltaksdeltakelser!!.verdier.single().single().internDeltakelseId}","innvilgetIVedtaket":[{"fraOgMed":"2025-01-01","tilOgMed":"2025-03-31"}],"forlengesFraOgMed":"2025-04-01","kanForlenges":true}]"""
            oppdatert.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (1.april(2025) til 31.mai(2025))
            oppdatert.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn.ZERO, 1.april(2025) til 31.mai(2025)))

            forhåndsvisVedtaksbrevForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = startet.id,
                resultat = RammebehandlingResultatTypeDTO.FORLENGELSE,
                tilOgMed = 31.mai(2025),
            ).third shouldBe "pdf"

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (sakEtter, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, startet.id)!!

            forlengelsesvedtak.periode shouldBe (1.april(2025) til 31.mai(2025))
            sakEtter.rammevedtaksliste.innvilgetTidslinje.totalPeriode shouldBe (1.januar(2025) til 31.mai(2025))
            sakEtter.rammevedtaksliste.forlengelseAv(vedtak.id).shouldBeNull()
            sakEtter.rammevedtaksliste.forlengelseAv(forlengelsesvedtak.id).shouldNotBeNull().forlengesFraOgMed shouldBe 1.juni(2025)

            startForlengelse(tac, sak.id, vedtak.id, forventet = feil(400)).shouldBeNull()
        }
    }

    @Test
    fun `forlenger med antall dager per meldeperiode periodisert av saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)
            val (_, startet) = startForlengelse(tac, sak.id, vedtak.id)!!
            val antallDager = listOf(
                PeriodeMedVerdi(AntallDagerForMeldeperiode(6), 1.april(2025) til 30.april(2025)),
                PeriodeMedVerdi(AntallDagerForMeldeperiode(4), 1.mai(2025) til 31.mai(2025)),
            )

            val (_, oppdatert) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = startet.id,
                tilOgMed = 31.mai(2025),
                antallDagerPerMeldeperiode = antallDager,
            )

            vedtak.antallDagerPerMeldeperiode.shouldNotBeNull().verdier.distinct() shouldBe listOf(AntallDagerForMeldeperiode.default)
            oppdatert.antallDagerPerMeldeperiode.shouldNotBeNull().perioderMedVerdi.toList() shouldBe antallDager
            oppdatert.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (1.april(2025) til 31.mai(2025))

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, startet.id)!!
            forlengelsesvedtak.antallDagerPerMeldeperiode.shouldNotBeNull().perioderMedVerdi.toList() shouldBe antallDager
        }
    }

    @Test
    fun `forlenger flere tiltaksdeltakelser til hver sin til og med-dato`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakMedToTiltaksdeltakelser(tac)
            val (kortDeltakelse, langDeltakelse) = deltakelser
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
            val antallDager = listOf(
                PeriodeMedVerdi(AntallDagerForMeldeperiode(8), 1.april(2025) til 15.mai(2025)),
                PeriodeMedVerdi(AntallDagerForMeldeperiode(6), 16.mai(2025) til 31.mai(2025)),
            )
            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                tiltaksdeltakelser = listOf(
                    kortDeltakelse to 31.mai(2025),
                    langDeltakelse to 31.mai(2025),
                ),
                forventet = feil(400),
            ).third.skalHaFeilkode("tiltaksdeltakelsen_dekker_ikke_forlengelsen")
            val (_, oppdatert) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                tiltaksdeltakelser = listOf(
                    kortDeltakelse to 30.april(2025),
                    langDeltakelse to 31.mai(2025),
                ),
                antallDagerPerMeldeperiode = antallDager,
            )

            val forventet = listOf(
                Triple(1.april(2025) til 30.april(2025), setOf(kortDeltakelse, langDeltakelse), 8),
                Triple(1.mai(2025) til 15.mai(2025), setOf(langDeltakelse), 8),
                Triple(16.mai(2025) til 31.mai(2025), setOf(langDeltakelse), 6),
            )

            oppdatert.tiltakOgAntallDager() shouldBe forventet

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.periode shouldBe (1.april(2025) til 31.mai(2025))
            forlengelsesvedtak.rammebehandling.tiltakOgAntallDager() shouldBe forventet
        }
    }

    @Test
    fun `hver tiltaksdeltakelse forlenges fra dagen etter at den sist var innvilget, og kan deles opp for å endre antall dager`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakMedToTiltaksdeltakelser(tac)
            val (kortDeltakelse, langDeltakelse) = deltakelser
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            suspend fun oppdaterMedPerioder(kort: List<Periode>, lang: List<Periode>, antallDager: List<Pair<Periode, Int>>) =
                oppdaterForlengelse(
                    tac = tac,
                    sakId = sak.id,
                    behandlingId = forlengelse.id,
                    innvilgelsesperioder = forlengelsesperioder(
                        tiltak = listOf(kortDeltakelse to kort, langDeltakelse to lang),
                        antallDager = antallDager,
                    ),
                    forventet = feil(400),
                ).third

            oppdaterMedPerioder(
                listOf(1.april(2025) til 30.april(2025)),
                listOf(11.april(2025) til 31.mai(2025)),
                listOf((1.april(2025) til 31.mai(2025)) to 8),
            ).skalHaFeilkode("tiltaksdeltakelsen_må_forlenges_fra")

            val (_, oppdatert, json) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        kortDeltakelse to listOf(1.april(2025) til 30.april(2025)),
                        langDeltakelse to listOf(1.april(2025) til 30.april(2025), 1.mai(2025) til 31.mai(2025)),
                    ),
                    antallDager = listOf((1.april(2025) til 30.april(2025)) to 8, (1.mai(2025) til 31.mai(2025)) to 6),
                ),
            )

            val forventet = listOf(
                Triple(1.april(2025) til 30.april(2025), setOf(kortDeltakelse, langDeltakelse), 8),
                Triple(1.mai(2025) til 31.mai(2025), setOf(langDeltakelse), 6),
            )
            oppdatert.tiltakOgAntallDager() shouldBe forventet
            JSONObject(json).getJSONObject("innvilgelsesperioder").getJSONArray("tiltak").length() shouldBe 2

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.periode shouldBe (1.april(2025) til 31.mai(2025))
            forlengelsesvedtak.rammebehandling.tiltakOgAntallDager() shouldBe forventet
        }
    }

    @Test
    fun `forlengelsen kan ha hull, både samlet og for hver tiltaksdeltakelse, og dagene i hullene innvilges ikke`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakMedToTiltaksdeltakelser(tac)
            val (kortDeltakelse, langDeltakelse) = deltakelser
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, oppdatert) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        kortDeltakelse to listOf(1.april(2025) til 10.april(2025)),
                        langDeltakelse to listOf(1.april(2025) til 10.april(2025), 21.april(2025) til 31.mai(2025), 16.juni(2025) til 30.juni(2025)),
                    ),
                    antallDager = listOf(
                        (1.april(2025) til 10.april(2025)) to 8,
                        (21.april(2025) til 31.mai(2025)) to 8,
                        (16.juni(2025) til 30.juni(2025)) to 6,
                    ),
                ),
            )

            val forventet = listOf(
                Triple(1.april(2025) til 10.april(2025), setOf(kortDeltakelse, langDeltakelse), 8),
                Triple(21.april(2025) til 31.mai(2025), setOf(langDeltakelse), 8),
                Triple(16.juni(2025) til 30.juni(2025), setOf(langDeltakelse), 6),
            )
            oppdatert.tiltakOgAntallDager() shouldBe forventet

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.periode shouldBe (1.april(2025) til 30.juni(2025))
            forlengelsesvedtak.rammebehandling.tiltakOgAntallDager() shouldBe forventet
        }
    }

    @Test
    fun `barnetillegget utledes bare for dagene forlengelsen innvilger, når den har hull`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac)
            val (oppdatertSak, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
            val tiltaksdeltakerId = oppdatertSak.tiltaksdeltakelsenSomForlenges(forlengelse.id)
            val perioder = listOf(1.april(2025) til 20.april(2025), 11.mai(2025) til 31.mai(2025))

            val (_, oppdatert, json) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(tiltaksdeltakerId to perioder),
                    antallDager = perioder.map { it to 10 },
                ),
            )

            JSONObject(json).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            oppdatert.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 20.april(2025)),
                PeriodeMedVerdi(AntallBarn(1), 11.mai(2025) til 31.mai(2025)),
            )
            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            iverksettForBehandlingId(tac, sak.id, forlengelse.id).shouldNotBeNull()
        }
    }

    @Test
    fun `barnetillegget i eldre vedtak utledes eller videreføres bare for dagene forlengelsen innvilger, når den har hull`() {
        withTestApplicationContextAndPostgres { tac ->
            val perioder = listOf(1.april(2025) til 20.april(2025), 11.mai(2025) til 31.mai(2025))

            suspend fun forlengMedHull(sak: Sak, vedtak: Rammevedtak): Pair<Rammebehandling, String> {
                tac.lagreBarnetilleggSomV1(vedtak.rammebehandling.id)
                val (oppdatertSak, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
                val (_, oppdatert, json) = oppdaterForlengelse(
                    tac = tac,
                    sakId = sak.id,
                    behandlingId = forlengelse.id,
                    innvilgelsesperioder = forlengelsesperioder(
                        tiltak = listOf(oppdatertSak.tiltaksdeltakelsenSomForlenges(forlengelse.id) to perioder),
                        antallDager = perioder.map { it to 10 },
                    ),
                )
                return oppdatert to json
            }

            val (utledet, utledetJson) = iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac).let { (sak, vedtak) -> forlengMedHull(sak, vedtak) }
            JSONObject(utledetJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            utledet.barnetillegg.shouldBeInstanceOf<BarnetilleggV1>()
            utledet.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 20.april(2025)),
                PeriodeMedVerdi(AntallBarn(1), 11.mai(2025) til 31.mai(2025)),
            )

            val (videreførtSak, videreførtVedtak) = iverksettVedtakSomKanForlenges(tac, barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)))
            val (videreført, videreførtJson) = forlengMedHull(videreførtSak, videreførtVedtak)
            JSONObject(videreførtJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe true
            videreført.barnetilleggsperioder() shouldBe perioder.map { PeriodeMedVerdi(AntallBarn(1), it) }
            sendTilBeslutningOgTa(tac, videreførtSak.id, videreført)
            iverksettForBehandlingId(tac, videreførtSak.id, videreført.id).shouldNotBeNull()
        }
    }

    @Test
    fun `tiltaksdeltakelse som sluttet tidligere i vedtaket, forlenges fra dagen etter, og resten av vedtaket videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(
                tac = tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                barnetillegg = { barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)) },
            )
            val a = deltakelser.first.internDeltakelseId
            val b = deltakelser.second.internDeltakelseId
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            suspend fun oppdater(vararg tiltak: Pair<TiltaksdeltakerId, Periode>, forventet: ForventetRespons? = null) =
                oppdaterForlengelse(
                    tac = tac,
                    sakId = sak.id,
                    behandlingId = forlengelse.id,
                    innvilgelsesperioder = forlengelsesperioder(
                        tiltak = tiltak.map { (id, periode) -> id to listOf(periode) },
                        antallDager = listOf((tiltak.minOf { it.second.fraOgMed } til tiltak.maxOf { it.second.tilOgMed }) to 10),
                    ),
                    forventet = forventet ?: ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
                )

            oppdater(a to (1.april(2025) til 31.mai(2025)), b to (1.mars(2025) til 31.mai(2025)), forventet = feil(400))
                .third.skalHaFeilkode("forlengelse_må_videreføre_vedtaket")
            oppdater(a to (1.mars(2025) til 31.mai(2025)), b to (2.mars(2025) til 31.mai(2025)), forventet = feil(400))
                .third.skalHaFeilkode("tiltaksdeltakelsen_må_forlenges_fra")
            oppdater(a to (1.februar(2025) til 31.mai(2025)), b to (1.mars(2025) til 31.mai(2025)), forventet = feil(400))
                .third.skalHaFeilkode("forlengelse_må_starte_første_dag_som_forlenges")

            // Frontend sender den videreførte og den forlengede delen av et tiltak som to tilstøtende perioder.
            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        a to listOf(1.mars(2025) til 31.mars(2025), 1.april(2025) til 31.mai(2025)),
                        b to listOf(1.mars(2025) til 31.mai(2025)),
                    ),
                    antallDager = listOf((1.mars(2025) til 31.mai(2025)) to 10),
                ),
            ).second.tiltakOgAntallDager() shouldBe listOf(Triple(1.mars(2025) til 31.mai(2025), setOf(a, b), 10))

            val (_, oppdatert, json) = oppdater(a to (1.mars(2025) til 31.mai(2025)), b to (1.mars(2025) til 31.mai(2025)))
            JSONObject(json).getJSONArray("tiltaksdeltakelserIVedtaket").toString() shouldEqualJson
                """
                [
                  {"internDeltakelseId":"$a","innvilgetIVedtaket":[{"fraOgMed":"2025-01-01","tilOgMed":"2025-03-31"}],"forlengesFraOgMed":"2025-04-01","kanForlenges":true},
                  {"internDeltakelseId":"$b","innvilgetIVedtaket":[{"fraOgMed":"2025-01-01","tilOgMed":"2025-02-28"}],"forlengesFraOgMed":"2025-03-01","kanForlenges":true}
                ]
                """
            JSONObject(json).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            val forventet = listOf(Triple(1.mars(2025) til 31.mai(2025), setOf(a, b), 10))
            oppdatert.tiltakOgAntallDager() shouldBe forventet
            oppdatert.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(1), 1.mars(2025) til 31.mai(2025)))

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.periode shouldBe (1.mars(2025) til 31.mai(2025))
            forlengelsesvedtak.rammebehandling.tiltakOgAntallDager() shouldBe forventet
            forlengelsesvedtak.omgjørRammevedtak.rammevedtakIDer shouldBe listOf(vedtak.id)
            forlengelsesvedtak.omgjørRammevedtak.perioder shouldBe listOf(1.mars(2025) til 31.mars(2025))
        }
    }

    @Test
    fun `tiltaksdeltakelse som ikke lenger kan innvilges, kan ikke videreføres når en annen forlenges fra tidligere`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(tac)
            val (deltakelseA, deltakelseB) = deltakelser
            tac.oppdaterTiltaksdeltakelse(sak.fnr, deltakelseA.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell))
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        deltakelseA.internDeltakelseId to listOf(1.mars(2025) til 31.mars(2025)),
                        deltakelseB.internDeltakelseId to listOf(1.mars(2025) til 31.mai(2025)),
                    ),
                    antallDager = listOf((1.mars(2025) til 31.mai(2025)) to 10),
                ),
                forventet = feil(400),
            ).third.skalHaFeilkode("tiltaksdeltakelsen_kan_ikke_forlenges")
        }
    }

    @Test
    fun `forlengelse som bare forlenger en tiltaksdeltakelse innenfor vedtaket, kan iverksettes`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(tac)
            val a = deltakelser.first.internDeltakelseId
            val b = deltakelser.second.internDeltakelseId
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, oppdatert) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(a to listOf(1.mars(2025) til 31.mars(2025)), b to listOf(1.mars(2025) til 15.mars(2025))),
                    antallDager = listOf((1.mars(2025) til 31.mars(2025)) to 10),
                ),
            )

            val forventet = listOf(
                Triple(1.mars(2025) til 15.mars(2025), setOf(a, b), 10),
                Triple(16.mars(2025) til 31.mars(2025), setOf(a), 10),
            )
            oppdatert.tiltakOgAntallDager() shouldBe forventet
            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.periode shouldBe (1.mars(2025) til 31.mars(2025))
            forlengelsesvedtak.rammebehandling.tiltakOgAntallDager() shouldBe forventet
        }
    }

    @Test
    fun `tiltaksdeltakelse kan ikke forlenges inn i et opphold før den sist var innvilget i vedtaket`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelseA = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val deltakelseB = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelseA,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseA),
            )
            iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = deltakelseB,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseB),
            )
            // A er innvilget i januar og mars, så februar er et opphold før A sist var innvilget.
            val (_, vedtak) = iverksettRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                innvilgelsesperioder = innvilgelsesperioder(
                    innvilgelsesperiode(1.januar(2025) til 31.januar(2025), deltakelseA),
                    innvilgelsesperiode(1.februar(2025) til 28.februar(2025), deltakelseB),
                    innvilgelsesperiode(1.mars(2025) til 31.mars(2025), nonEmptyListOf(deltakelseA, deltakelseB)),
                ),
            )
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(deltakelseA.internDeltakelseId to listOf(1.februar(2025) til 31.mai(2025))),
                    antallDager = listOf((1.februar(2025) til 31.mai(2025)) to 10),
                ),
                forventet = feil(400),
            ).third.skalHaFeilkode("tiltaksdeltakelsen_må_forlenges_fra")
        }
    }

    @Test
    fun `tiltaksdeltakelse som ikke varer fra dagen etter at den sist var innvilget, kan ikke forlenges`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val (sak, _, vedtak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelse),
            )
            tac.oppdaterTiltaksdeltakelse(sak.fnr, deltakelse.copy(periode = 15.april(2025) til 30.juni(2025)))
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(deltakelse.internDeltakelseId to listOf(15.april(2025) til 31.mai(2025))),
                    antallDager = listOf((15.april(2025) til 31.mai(2025)) to 10),
                ),
                forventet = feil(400),
            ).third.skalHaFeilkode("tiltaksdeltakelsen_kan_ikke_forlenges")
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `barnetillegget videreføres fra vedtaket og faller bort for barn som fyller 16 år, som forklares i brevet`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, vedtak) = iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac)
            val forventetBarnSomFyller16 = BarnSomFyller16(antall = 1, antallBarnIVedtaket = 2, sisteDagMedBarnetillegg = 31.mai(2025))

            val forlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)

            forlengelse.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 30.april(2025)),
                PeriodeMedVerdi(AntallBarn(1), 1.mai(2025) til 31.mai(2025)),
            )
            barnSomFyller16IForhåndsvisning(tac, sak.id, forlengelse) shouldBe forventetBarnSomFyller16
            barnSomFyller16IJournalførtBrev(tac, sak.id, forlengelse) shouldBe forventetBarnSomFyller16
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `barnet som fyller 16 år faller ut av barnetillegget og brevet når forlengelsen forkortes til før 16-årsdagen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, vedtak) = iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac)
            val forlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)

            val (_, forkortet) = oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 30.april(2025))

            forkortet.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 30.april(2025)))
            barnSomFyller16IForhåndsvisning(tac, sak.id, forkortet, tilOgMed = 30.april(2025)) shouldBe null
            barnSomFyller16IJournalførtBrev(tac, sak.id, forkortet) shouldBe null
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `brevet forklarer ikke barn som fyller 16 år når saksbehandler har endret barnetillegget`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, vedtak) = iverksettVedtakDerEttAvToBarnFyller16IForlengelsen(tac)
            val valgtBarnetillegg = barnetillegg(periode = 1.april(2025) til 31.mai(2025), antallBarn = AntallBarn(1))

            val forlengelse = startOgOppdaterForlengelse(tac, sak, vedtak, barnetillegg = valgtBarnetillegg)

            barnSomFyller16IForhåndsvisning(tac, sak.id, forlengelse, barnetillegg = valgtBarnetillegg) shouldBe null
            barnSomFyller16IJournalførtBrev(tac, sak.id, forlengelse) shouldBe null
        }
    }

    @Test
    fun `barna i vedtaket videreføres med samme identitet og kilde til forlengelsesvedtaket`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(
                tac = tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)),
            )
            val barnIVedtaket = vedtak.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn
            barnIVedtaket.single().also {
                it.kilde.shouldBeInstanceOf<BarnMedBarnetillegg.Kilde.Søknad>()
                it.perioder.shouldBeNull()
            }

            val forlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)

            forlengelse.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe barnIVedtaket
            sendTilBeslutningOgTa(tac, sak.id, forlengelse)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe barnIVedtaket
        }
    }

    @Test
    fun `barnetillegget i eldre vedtak utledes fra søknaden for tiltakene som forlenges`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelseMedEttBarn = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val deltakelseMedToBarn = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelseMedEttBarn,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseMedEttBarn),
                barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)),
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
            )
            iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = deltakelseMedToBarn,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseMedToBarn),
                barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(2)),
                barnFraSøknad = barnFraSøknadDerEttFyller16,
            )
            val (_, vedtak) = iverksettRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                innvilgelsesperioder = innvilgelsesperioder(
                    innvilgelsesperiode(1.januar(2025) til 28.februar(2025), deltakelseMedToBarn),
                    innvilgelsesperiode(1.mars(2025) til 31.mars(2025), deltakelseMedEttBarn),
                ),
                barnetilleggRevurdering = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(2)),
            )
            tac.lagreBarnetilleggSomV1(vedtak.rammebehandling.id)
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            // Søknaden for deltakelsen med ett barn gir ikke de to barna i vedtaket, så barnetillegget kan ikke utledes.
            val (_, medEttBarn, ettBarnJson) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                tilOgMed = 31.mai(2025),
                tiltaksdeltakerId = deltakelseMedEttBarn.internDeltakelseId,
            )
            JSONObject(ettBarnJson).getJSONArray("tiltaksdeltakelserIVedtaket").let { ider -> (0 until ider.length()).map { ider.getJSONObject(it).getString("internDeltakelseId") } }.toSet() shouldBe
                setOf(deltakelseMedToBarn.internDeltakelseId.toString(), deltakelseMedEttBarn.internDeltakelseId.toString())
            JSONObject(ettBarnJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe true
            medEttBarn.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 31.mai(2025)))

            // Deltakelsen med to barn forlenges fra dagen etter at den sist var innvilget, så deltakelsen med ett barn videreføres i mars.
            // Da brukes den siste søknaden, som gir de to barna i vedtaket.
            val (_, medBegge, beggeJson) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        deltakelseMedToBarn.internDeltakelseId to listOf(1.mars(2025) til 31.mai(2025)),
                        deltakelseMedEttBarn.internDeltakelseId to listOf(1.mars(2025) til 31.mars(2025)),
                    ),
                    antallDager = listOf((1.mars(2025) til 31.mai(2025)) to 10),
                ),
            )
            JSONObject(beggeJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            medBegge.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.mars(2025) til 30.april(2025)),
                PeriodeMedVerdi(AntallBarn(1), 1.mai(2025) til 31.mai(2025)),
            )
        }
    }

    @Test
    fun `barnetillegget utledes på nytt hver gang forlengelsen lagres uten barnetillegg valgt av saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(
                tac = tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.mai(2009))),
                barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)),
            )
            val valgt = startOgOppdaterForlengelse(
                tac = tac,
                sak = sak,
                vedtak = vedtak,
                barnetillegg = barnetillegg(periode = 1.april(2025) til 31.mai(2025), antallBarn = AntallBarn(3)),
            )

            val (_, oppdatert, oppdatertJson) = oppdaterForlengelse(tac, sak.id, valgt.id, tilOgMed = 30.juni(2025))

            JSONObject(oppdatertJson).getBoolean("harEndretBarnetillegg") shouldBe false
            JSONObject(oppdatertJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            oppdatert.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.april(2025) til 30.april(2025)),
                PeriodeMedVerdi(AntallBarn(1), 1.mai(2025) til 30.juni(2025)),
            )
        }
    }

    @Test
    fun `barnetillegget i eldre vedtak videreføres uendret og må vurderes av saksbehandler når barna ikke kan utledes fra søknaden`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(
                tac = tac,
                barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)),
            )
            tac.lagreBarnetilleggSomV1(vedtak.rammebehandling.id)
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, oppdatert, oppdatertJson) = oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 31.mai(2025))

            oppdatert.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(1), 1.april(2025) til 31.mai(2025)),
            )
            JSONObject(oppdatertJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe true
            JSONObject(oppdatertJson).getBoolean("harEndretBarnetillegg") shouldBe true
            tac.behandlingContext.rammebehandlingRepo.hent(forlengelse.id).resultat
                .shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().kanIkkeUtledeBarnetillegg shouldBe true
        }
    }

    @Test
    fun `barnetillegget saksbehandler velger, fylles ut med 0 barn i resten av forlengelsen`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)

            val forlengelse = startOgOppdaterForlengelse(
                tac = tac,
                sak = sak,
                vedtak = vedtak,
                barnetillegg = barnetillegg(periode = 1.april(2025) til 30.april(2025), antallBarn = AntallBarn(1)),
            )
            forlengelse.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(1), 1.april(2025) til 30.april(2025)),
                PeriodeMedVerdi(AntallBarn.ZERO, 1.mai(2025) til 31.mai(2025)),
            )
            tac.behandlingContext.rammebehandlingRepo.hent(forlengelse.id).resultat
                .shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().harEndretBarnetillegg shouldBe true
        }
    }

    @Test
    fun `barn som fyller 16 år i delen av vedtaket som videreføres, videreføres med barnetillegget avkortet likt som i vedtaket, som ikke kan endres der`() {
        withTestApplicationContextAndPostgres { tac ->
            // Det eldste barnet fyller 16 år 15. mars 2025, i delen av vedtaket som videreføres.
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(
                tac = tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 15.mars(2009))),
                barnetillegg = barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)),
            )
            val a = deltakelser.first.internDeltakelseId
            val b = deltakelser.second.internDeltakelseId
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
            val innvilgelsesperioder = forlengelsesperioder(
                tiltak = listOf(a to listOf(1.mars(2025) til 31.mars(2025)), b to listOf(1.mars(2025) til 31.mai(2025))),
                antallDager = listOf((1.mars(2025) til 31.mars(2025)) to 8, (1.april(2025) til 31.mai(2025)) to 10),
            )

            // Vedtaket har allerede avkortet barnetillegget for barnet som fyller 16 år, så begge barna videreføres og avkortes likt.
            val (_, utledet, utledetJson) = oppdaterForlengelse(tac, sak.id, forlengelse.id, innvilgelsesperioder = innvilgelsesperioder)
            JSONObject(utledetJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            utledet.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.mars(2025) til 14.mars(2025)),
                PeriodeMedVerdi(AntallBarn(1), 15.mars(2025) til 31.mai(2025)),
            )

            // Antall dager kan endres i delen som videreføres, men ikke barnetillegget.
            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = innvilgelsesperioder,
                barnetillegg = antallBarn((1.mars(2025) til 31.mai(2025)) to 1),
                forventet = feil(400),
            ).third.skalHaFeilkode("forlengelse_må_videreføre_barnetillegget")
            val (_, valgt) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = innvilgelsesperioder,
                barnetillegg = antallBarn(
                    (1.mars(2025) til 14.mars(2025)) to 2,
                    (15.mars(2025) til 31.mars(2025)) to 1,
                    (1.april(2025) til 31.mai(2025)) to 0,
                ),
            )
            valgt.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(2), 1.mars(2025) til 14.mars(2025)),
                PeriodeMedVerdi(AntallBarn(1), 15.mars(2025) til 31.mars(2025)),
                PeriodeMedVerdi(AntallBarn.ZERO, 1.april(2025) til 31.mai(2025)),
            )
            valgt.tiltakOgAntallDager() shouldBe listOf(
                Triple(1.mars(2025) til 31.mars(2025), setOf(a, b), 8),
                Triple(1.april(2025) til 31.mai(2025), setOf(b), 10),
            )
        }
    }

    @Test
    fun `barnetillegget videreføres når eneste barn fyller 16 år i delen av vedtaket som videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            // Barnet fyller 16 år 15. mars 2025, så vedtaket har ikke barnetillegg på siste dag.
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(
                tac = tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 15.mars(2009))),
                barnetillegg = barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)),
            )
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, utledet, utledetJson) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(
                        deltakelser.first.internDeltakelseId to listOf(1.mars(2025) til 31.mars(2025)),
                        deltakelser.second.internDeltakelseId to listOf(1.mars(2025) til 31.mai(2025)),
                    ),
                    antallDager = listOf((1.mars(2025) til 31.mai(2025)) to 10),
                ),
            )
            JSONObject(utledetJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            utledet.barnetilleggsperioder() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(1), 1.mars(2025) til 14.mars(2025)),
                PeriodeMedVerdi(AntallBarn.ZERO, 15.mars(2025) til 31.mai(2025)),
            )
        }
    }

    /**
     * Søknaden for deltakelse B er avslått, og B er bare innvilget i vedtaket som forlenges, sammen med A.
     * Søknaden for A har ett barn, og [barnetillegg] lager barnetillegget i søknadsbehandlingen og vedtaket fra den.
     */
    private suspend fun ApplicationTestBuilder.iverksettVedtakDerBErInnvilgetEtterAvslag(
        tac: TestApplicationContext,
        barnetillegg: (Søknad) -> Barnetillegg,
    ): Triple<Sak, Rammevedtak, Pair<TiltaksdeltakerId, TiltaksdeltakerId>> {
        val deltakelseA = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val deltakelseB = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val (sak, søknadA) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelseA,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseA),
            barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
            barnetilleggForSøknad = barnetillegg,
        )
        iverksettSøknadsbehandling(
            tac = tac,
            sakId = sak.id,
            fnr = sak.fnr,
            resultat = SøknadsbehandlingsresultatType.AVSLAG,
            tiltaksdeltakelse = deltakelseB,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelseB),
        )
        val (_, vedtak) = iverksettRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiode(vedtaksperiode, nonEmptyListOf(deltakelseA, deltakelseB))),
            barnetilleggRevurdering = barnetillegg(søknadA),
        )
        return Triple(sak, vedtak, deltakelseA.internDeltakelseId to deltakelseB.internDeltakelseId)
    }

    @Test
    fun `barnetillegget i eldre vedtak må vurderes av saksbehandler når tiltaksdeltakelsen som forlenges, ikke har en innvilget søknad`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBErInnvilgetEtterAvslag(tac) { barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)) }
            val (a, b) = deltakelser
            tac.lagreBarnetilleggSomV1(vedtak.rammebehandling.id)
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, forlengetB, forlengetBJson) = oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 31.mai(2025), tiltaksdeltakerId = b)
            JSONObject(forlengetBJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe true
            forlengetB.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(1), 1.april(2025) til 31.mai(2025)))

            val (_, forlengetA, forlengetAJson) = oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 31.mai(2025), tiltaksdeltakerId = a)
            JSONObject(forlengetAJson).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            forlengetA.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(1), 1.april(2025) til 31.mai(2025)))
        }
    }

    @Test
    fun `barna i vedtaket videreføres når tiltaksdeltakelsen som forlenges, ikke har en innvilget søknad`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBErInnvilgetEtterAvslag(tac, barnetilleggForBarnISøknaden(nonEmptyListOf(vedtaksperiode)))
            val barnIVedtaket = vedtak.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, oppdatert, json) = oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 31.mai(2025), tiltaksdeltakerId = deltakelser.second)

            JSONObject(json).getBoolean("kanIkkeUtledeBarnetillegg") shouldBe false
            oppdatert.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe barnIVedtaket
            oppdatert.barnetilleggsperioder() shouldBe listOf(PeriodeMedVerdi(AntallBarn(1), 1.april(2025) til 31.mai(2025)))
        }
    }

    @Test
    fun `ugyldige perioder, tiltaksdeltakelse eller barnetillegg avvises`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)
            val (oppdatertSak, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!
            val tiltaksdeltakerId = oppdatertSak.tiltaksdeltakelsenSomForlenges(forlengelse.id)

            suspend fun oppdater(tilOgMed: LocalDate, barnetillegg: Barnetillegg? = null) =
                oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = tilOgMed, barnetillegg = barnetillegg, forventet = feil(400)).third

            suspend fun oppdaterMedPerioder(vararg perioder: Periode, erReversertOpphør: Boolean = false) =
                oppdaterForlengelse(
                    tac = tac,
                    sakId = sak.id,
                    behandlingId = forlengelse.id,
                    innvilgelsesperioder = forlengelsesperioder(
                        tiltak = listOf(tiltaksdeltakerId to perioder.toList()),
                        antallDager = perioder.map { it to 10 },
                        erReversertOpphør = erReversertOpphør,
                    ),
                    forventet = feil(400),
                ).third

            oppdaterMedPerioder(31.mars(2025) til 31.mai(2025)).skalHaFeilkode("forlengelse_må_starte_første_dag_som_forlenges")
            oppdaterMedPerioder(2.april(2025) til 31.mai(2025)).skalHaFeilkode("tiltaksdeltakelsen_må_forlenges_fra")
            oppdaterMedPerioder(1.april(2025) til 31.mai(2025), erReversertOpphør = true).skalHaFeilkode("forlengelse_kan_ikke_ha_reversert_opphør")
            oppdater(1.juli(2025)).skalHaFeilkode("tiltaksdeltakelsen_dekker_ikke_forlengelsen")
            oppdaterForlengelse(tac, sak.id, forlengelse.id, tilOgMed = 31.mai(2025), tiltaksdeltakerId = TiltaksdeltakerId.random(), forventet = feil(400))
                .third.skalHaFeilkode("tiltaksdeltakelsen_kan_ikke_forlenges")
            oppdater(30.april(2025), barnetillegg(periode = 1.april(2025) til 31.mai(2025)))
                .skalHaFeilkode("ugyldig_barnetillegg")
        }
    }

    @Test
    fun `forlengelser av et vedtak som allerede er forlenget, kan ikke oppdateres, sendes til beslutning eller iverksettes`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)
            val førsteForlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)
            val andreForlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)
            val tredjeForlengelse = startOgOppdaterForlengelse(tac, sak, vedtak)
            sendTilBeslutningOgTa(tac, sak.id, førsteForlengelse)
            sendTilBeslutningOgTa(tac, sak.id, andreForlengelse)

            iverksettForBehandlingId(tac, sak.id, førsteForlengelse.id).shouldNotBeNull()

            iverksettForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = andreForlengelse.id,
                forventet = feil(409),
                medJsonBody = { it.skalHaFeilkode("forlengelsesgrunnlaget_er_endret") },
            ).shouldBeNull()
            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, tredjeForlengelse.id, forventet = feil(409))
                .skalHaFeilkode("forlengelsesgrunnlaget_er_endret")
            oppdaterForlengelse(tac, sak.id, tredjeForlengelse.id, tilOgMed = 31.mai(2025), forventet = feil(409))
                .third.skalHaFeilkode("vedtaket_kan_ikke_lenger_forlenges")
        }
    }

    @Test
    fun `forlengelse kan ikke startes uten vedtaket som forlenges`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = iverksettVedtakSomKanForlenges(tac)

            startRevurderingForSakId(
                tac = tac,
                sakId = sak.id,
                type = RevurderingsresultatType.FORLENGELSE,
                rammevedtakIdSomForlenges = null,
                forventet = feil(400),
            ).shouldBeNull()
        }
    }

    @Test
    fun `forlengelse som overlapper et vedtak iverksatt etter at den ble lagret, kan ikke sendes til beslutning eller iverksettes`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak) = iverksettVedtakSomKanForlenges(tac)
            val tilBeslutning = startOgOppdaterForlengelse(tac, sak, vedtak)
            val underBehandling = startOgOppdaterForlengelse(tac, sak, vedtak)
            sendTilBeslutningOgTa(tac, sak.id, tilBeslutning)

            // Første dag i forlengelsen er fortsatt ledig, men mai dekkes nå av et annet vedtak.
            iverksettRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                innvilgelsesperioder = innvilgelsesperioder(1.mai(2025) til 31.mai(2025), vedtak.valgteTiltaksdeltakelser!!.verdier.single().single()),
            )

            oppdaterForlengelse(tac, sak.id, underBehandling.id, tilOgMed = 31.mai(2025), forventet = feil(400))
                .third.skalHaFeilkode("forlengelse_overlapper_andre_vedtak")
            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, underBehandling.id, forventet = feil(409))
                .skalHaFeilkode("forlengelsesgrunnlaget_er_endret")
            iverksettForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = tilBeslutning.id,
                forventet = feil(409),
                medJsonBody = { it.skalHaFeilkode("forlengelsesgrunnlaget_er_endret") },
            ).shouldBeNull()
        }
    }

    /**
     * Tiltak A er innvilget hele deltakelsen og stanset fra 1. mars.
     * Tiltak B er innvilget i april, inne i stansperioden, og forlenges over resten av stansen.
     */
    @Test
    fun `stans av ett tiltak hindrer ikke forlengelse av et annet tiltak`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelseA = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelseA,
                innvilgelsesperioder = innvilgelsesperioder(deltakelseA.lukketPeriode!!, deltakelseA),
            )
            val (_, stans) = iverksettRevurderingStans(tac, sak.id, stansFraOgMed = 1.mars(2025))
            val deltakelseB = tac.tiltaksdeltakelse(1.april(2025) til 31.juli(2025))
            val (sakMedB, _, vedtakB) = iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = deltakelseB,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 30.april(2025), deltakelseB),
            )

            sakMedB.rammevedtaksliste.forlengelseAv(vedtakB.id) shouldBe ForlengerRammevedtak(vedtakB.id, 1.mai(2025))

            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtakB.id)!!
            oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                tilOgMed = 31.juli(2025),
                begrunnelseVilkårsvurdering = "Tiltaket er forlenget",
                fritekstTilVedtaksbrev = "Vedtaket ditt er forlenget",
            ).second.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
                .omgjørRammevedtak.rammevedtakIDer shouldBe listOf(stans.id)
            sendTilBeslutningOgTa(tac, sak.id, forlengelse)
            iverksettForBehandlingId(tac, sak.id, forlengelse.id).shouldNotBeNull()

            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammevedtaksliste.innvilgetTidslinje.perioderMedVerdi.toList()
                .map { it.periode to it.verdi.rammebehandling.id } shouldBe listOf(
                (1.januar(2025) til 28.februar(2025)) to sak.rammevedtaksliste.first().rammebehandling.id,
                (1.april(2025) til 30.april(2025)) to vedtakB.rammebehandling.id,
                (1.mai(2025) til 31.juli(2025)) to forlengelse.id,
            )
        }
    }

    /**
     * Tiltak B sluttet i februar, så forlengelsen starter inne i vedtaket og viderefører resten av det.
     * Tiltak C er innvilget fra april og stanset, og forlengelsen omgjør både slutten av vedtaket og stansen.
     */
    @Test
    fun `forlengelse som viderefører vedtaket, kan også omgjøre stans av et annet tiltak`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, vedtak, deltakelser) = iverksettVedtakDerBSlutterIFebruar(tac)
            val a = deltakelser.first.internDeltakelseId
            val b = deltakelser.second.internDeltakelseId
            val deltakelseC = tac.tiltaksdeltakelse(1.april(2025) til 30.juni(2025))
            iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = deltakelseC,
                innvilgelsesperioder = innvilgelsesperioder(deltakelseC.lukketPeriode!!, deltakelseC),
            )
            val (_, stans) = iverksettRevurderingStans(tac, sak.id, stansFraOgMed = 1.april(2025))
            val (_, forlengelse) = startForlengelse(tac, sak.id, vedtak.id)!!

            val (_, oppdatert) = oppdaterForlengelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = forlengelse.id,
                innvilgelsesperioder = forlengelsesperioder(
                    tiltak = listOf(a to listOf(1.mars(2025) til 31.mai(2025)), b to listOf(1.mars(2025) til 31.mai(2025))),
                    antallDager = listOf((1.mars(2025) til 31.mai(2025)) to 10),
                ),
            )
            oppdatert.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
                .omgjørRammevedtak.rammevedtakIDer shouldBe listOf(vedtak.id, stans.id)

            sendTilBeslutningOgTa(tac, sak.id, oppdatert)
            val (_, forlengelsesvedtak) = iverksettForBehandlingId(tac, sak.id, forlengelse.id)!!
            forlengelsesvedtak.omgjørRammevedtak.perioder shouldBe listOf(1.mars(2025) til 31.mars(2025), 1.april(2025) til 31.mai(2025))
        }
    }

    /**
     * Tiltaket er innvilget hele deltakelsen, stanset fra 1. april og innvilget på nytt 1. til 15. april.
     * Stansen fra 16. april gjelder også tiltaket i vedtaket fra april, så det kan ikke forlenges over stansen.
     */
    @Test
    fun `stans av samme tiltak hindrer fortsatt forlengelse`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            iverksettRevurderingStans(tac, sak.id, stansFraOgMed = 1.april(2025))
            val (sakMedNyInnvilgelse, nyInnvilgelse) = iverksettRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 15.april(2025), deltakelse),
            )

            sakMedNyInnvilgelse.rammevedtaksliste.forlengelseAv(nyInnvilgelse.id).shouldBeNull()
            startForlengelse(tac, sak.id, nyInnvilgelse.id, forventet = feil(400)).shouldBeNull()
        }
    }
}

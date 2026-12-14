package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.IverksettRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.infra.route.RammevedtakDTOJson
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.vedtaksperiode
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOmgjøringInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendRevurderingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import no.nav.tiltakspenger.saksbehandling.vedtak.infra.routes.shouldBeEqualToRammevedtakDTO
import no.nav.tiltakspenger.saksbehandling.vedtak.infra.routes.shouldBeEqualToRammevedtakDTOinnvilgelse
import org.json.JSONObject
import org.junit.jupiter.api.Test

class IverksettRevurderingTest {

    // Kjøres mot postgres for å dekke at en åpen meldekortbehandling uten beregning oppdateres når rammevedtaket endrer kjedene.
    @Test
    fun `iverksatt stans oppdaterer åpen meldekortbehandling uten beregning`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, meldekortbehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
            )!!

            iverksettRevurderingStans(tac = tac, sakId = sak.id)

            val oppdatert = tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!
            oppdatert.beregning shouldBe null
            oppdatert.simulering shouldBe null
        }
    }

    @Test
    fun `kan iverksette revurdering stans`() {
        withTestApplicationContext { tac ->
            val (sak, _, rammevedtakSøknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(
                tac,
            )

            oppdaterRevurderingStans(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                begrunnelseVilkårsvurdering = null,
                fritekstTilVedtaksbrev = null,
                valgteHjemler = setOf(HjemmelForStans.Alder),
                stansFraOgMed = rammevedtakSøknadsbehandling.rammebehandling.vedtaksperiode!!.fraOgMed,
                harValgtStansFraFørsteDagSomGirRett = false,
            )

            sendRevurderingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                revurdering.id,
            )

            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter())
            iverksettForBehandlingId(tac, sak.id, revurdering.id)
        }
    }

    @Test
    fun `kan iverksette revurdering innvilgelsesperiode fremover`() {
        withTestApplicationContext { tac ->
            val søknadsbehandlingVedtaksperiode = 1.til(10.april(2025))
            val revurderingInnvilgelsesperiode = søknadsbehandlingVedtaksperiode.plusTilOgMed(14L)

            val tiltaksdeltakelse = tiltaksdeltakelse(søknadsbehandlingVedtaksperiode)
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse(
                tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioder(periode = søknadsbehandlingVedtaksperiode, valgtTiltaksdeltakelse = tiltaksdeltakelse),
                oppdatertTiltaksdeltakelse = tiltaksdeltakelse.medPeriode(fraOgMed = revurderingInnvilgelsesperiode.fraOgMed, tilOgMed = revurderingInnvilgelsesperiode.tilOgMed),
            )

            val barnetillegg = barnetillegg(
                begrunnelse = Begrunnelse.create("barnetillegg begrunnelse"),
                periode = revurderingInnvilgelsesperiode,
                antallBarn = AntallBarn(1),
            )

            oppdaterRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                fritekstTilVedtaksbrev = "ny brevtekst",
                begrunnelseVilkårsvurdering = "ny begrunnelse",
                innvilgelsesperioder = innvilgelsesperioder(revurderingInnvilgelsesperiode),
                barnetillegg = barnetillegg,
            )

            sendRevurderingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                revurdering.id,
            )
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter())
            iverksettForBehandlingId(tac, sak.id, revurdering.id)
        }
    }

    @Test
    fun `kan iverksette revurdering innvilgelsesperiode bakover`() {
        withTestApplicationContext { tac ->
            val søknadsbehandlingVedtaksperiode = 1.til(10.april(2025))
            val revurderingInnvilgelsesperiode = søknadsbehandlingVedtaksperiode.minusFraOgMed(14L)

            val tiltaksdeltakelse = tiltaksdeltakelse(søknadsbehandlingVedtaksperiode)
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse(
                tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioder(periode = søknadsbehandlingVedtaksperiode, valgtTiltaksdeltakelse = tiltaksdeltakelse),
                oppdatertTiltaksdeltakelse = tiltaksdeltakelse.medPeriode(fraOgMed = revurderingInnvilgelsesperiode.fraOgMed, tilOgMed = revurderingInnvilgelsesperiode.tilOgMed),
            )

            val barnetillegg = barnetillegg(
                begrunnelse = Begrunnelse.create("barnetillegg begrunnelse"),
                periode = revurderingInnvilgelsesperiode,
                antallBarn = AntallBarn(1),
            )

            oppdaterRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                fritekstTilVedtaksbrev = "ny brevtekst",
                begrunnelseVilkårsvurdering = "ny begrunnelse",
                innvilgelsesperioder = innvilgelsesperioder(revurderingInnvilgelsesperiode),
                barnetillegg = barnetillegg,
            )

            sendRevurderingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                revurdering.id,
            )
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter())
            iverksettForBehandlingId(tac, sak.id, revurdering.id)
        }
    }

    @Test
    fun `må være beslutter for å iverksette revurdering`() {
        withTestApplicationContext { tac ->
            val (sak, _, rammevedtakSøknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(
                tac,
            )

            oppdaterRevurderingStans(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                begrunnelseVilkårsvurdering = null,
                fritekstTilVedtaksbrev = null,
                valgteHjemler = setOf(HjemmelForStans.Alder),
                stansFraOgMed = rammevedtakSøknadsbehandling.rammebehandling.vedtaksperiode!!.fraOgMed,
                harValgtStansFraFørsteDagSomGirRett = false,
            )

            sendRevurderingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                revurdering.id,
            )
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter())
            iverksettForBehandlingId(
                tac,
                sak.id,
                revurdering.id,
                beslutter = ObjectMother.saksbehandler(),
                forventet = ForventetRespons(403, contentType = "application/json; charset=UTF-8"),
            )
        }
    }

    @Test
    fun `verifiser vedtak dto ved revurdering til innvilgelse`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            // Én deltakelse som dekker begge periodene, slik at revurderingen gjelder samme deltakelse som innvilgelsen.
            val tiltaksdeltakelse = tiltaksdeltakelse(1.til(11.april(2025)))
            val (sak, _, rammevedtakSøknadsbehandling, rammevedtakRevurdering) = iverksettSøknadsbehandlingOgRevurderingInnvilgelse(
                tac = tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioder(periode = 1.til(10.april(2025)), valgtTiltaksdeltakelse = tiltaksdeltakelse),
                revurderingInnvilgelsesperioder = innvilgelsesperioder(periode = 9.til(11.april(2025)), valgtTiltaksdeltakelse = tiltaksdeltakelse),
            )
            val søknadsbehandling = rammevedtakSøknadsbehandling.rammebehandling as Søknadsbehandling
            val revurdering = rammevedtakRevurdering.rammebehandling as Revurdering
            val sakDTOJson: JSONObject = hentSakForSaksnummer(tac, sak.saksnummer)!!
            val søknadsbehandlingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(0)
            val revurderingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(1)
            sak.rammevedtaksliste.size.shouldBe(2)
            søknadsbehandlingvedtakDTOJson.shouldBeEqualToRammevedtakDTOinnvilgelse(
                id = sak.rammevedtaksliste[0].id.toString(),
                behandlingId = søknadsbehandling.id.toString(),
                gjeldendeVedtaksperioder = listOf(1.til(8.april(2025))),
                gjeldendeInnvilgetPerioder = listOf(1.til(8.april(2025))),
                omgjortGrad = "DELVIS",
                opprettet = "2025-01-01T01:02:19.456789",
                opprinneligVedtaksperiode = 1.til(10.april(2025)),
                innvilgelsesperioder = """
                    {
                        "tiltak": [
                            {
                                "internDeltakelseId": "${tiltaksdeltakelse.internDeltakelseId}",
                                "erReversertOpphør": false,
                                "perioder": [
                                    {
                                        "periode": {"fraOgMed": "2025-04-01", "tilOgMed": "2025-04-10"},
                                        "ugyldigTiltaksdeltakelse": null
                                    }
                                ]
                            }
                        ],
                        "antallDagerPerMeldeperiode": [
                            {
                                "periode": {"fraOgMed": "2025-04-01", "tilOgMed": "2025-04-10"},
                                "antallDagerPerMeldeperiode": 10
                            }
                        ]
                    }
                """.trimIndent(),
                barnetillegg = """
                    {
                        "begrunnelse": {"verdi": null, "erSladdet": false},
                        "versjon": "V2",
                        "barn": [],
                        "perioder": [
                          {
                            "antallBarn": 0,
                            "periode": {
                              "fraOgMed": "2025-04-01",
                              "tilOgMed": "2025-04-10"
                            }
                          }
                        ]
                    }
                """.trimIndent(),
                gjeldendeBarnetilleggPerioder = """
                    [
                      {
                        "antallBarn": 0,
                        "periode": {
                          "fraOgMed": "2025-04-01",
                          "tilOgMed": "2025-04-08"
                        }
                      }
                    ]
                """.trimIndent(),
            )
            revurderingvedtakDTOJson.shouldBeEqualToRammevedtakDTOinnvilgelse(
                id = sak.rammevedtaksliste[1].id.toString(),
                behandlingId = revurdering.id.toString(),
                gjeldendeVedtaksperioder = listOf(9.til(11.april(2025))),
                gjeldendeInnvilgetPerioder = listOf(9.til(11.april(2025))),
                opprinneligVedtaksperiode = 9.til(11.april(2025)),
                opprinneligInnvilgetPerioder = listOf(9.til(11.april(2025))),
                opprettet = "2025-01-01T01:02:37.456789",
                resultat = "REVURDERING_INNVILGELSE",
                innvilgelsesperioder = """
                    {
                        "tiltak": [
                            {
                                "internDeltakelseId": "${tiltaksdeltakelse.internDeltakelseId}",
                                "erReversertOpphør": false,
                                "perioder": [
                                    {
                                        "periode": {"fraOgMed": "2025-04-09", "tilOgMed": "2025-04-11"},
                                        "ugyldigTiltaksdeltakelse": null
                                    }
                                ]
                            }
                        ],
                        "antallDagerPerMeldeperiode": [
                            {
                                "periode": {"fraOgMed": "2025-04-09", "tilOgMed": "2025-04-11"},
                                "antallDagerPerMeldeperiode": 10
                            }
                        ]
                    }
                """.trimIndent(),
                barnetillegg = """
                    {
                        "begrunnelse": {"verdi": null, "erSladdet": false},
                        "versjon": "V2",
                        "barn": [],
                        "perioder": [
                          {
                            "antallBarn": 0,
                            "periode": {
                              "fraOgMed": "2025-04-09",
                              "tilOgMed": "2025-04-11"
                            }
                          }
                        ]
                    }
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `verifiser vedtak dto ved revurdering til stans`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sak, _, rammevedtakSøknadsbehandling, rammevedtakRevurdering) = iverksettSøknadsbehandlingOgRevurderingStans(
                tac = tac,
                stansFraOgMed = 5.januar(2023),
            )
            val søknadsbehandling = rammevedtakSøknadsbehandling.rammebehandling as Søknadsbehandling
            val revurdering = rammevedtakRevurdering.rammebehandling as Revurdering
            val sakDTOJson: JSONObject = hentSakForSaksnummer(tac, sak.saksnummer)!!
            val søknadsbehandlingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(0)
            val revurderingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(1)
            sak.rammevedtaksliste.size.shouldBe(2)
            søknadsbehandlingvedtakDTOJson.shouldBeEqualToRammevedtakDTOinnvilgelse(
                id = rammevedtakSøknadsbehandling.id.toString(),
                behandlingId = søknadsbehandling.id.toString(),
                gjeldendeVedtaksperioder = listOf(1.til(4.januar(2023))),
                gjeldendeInnvilgetPerioder = listOf(1.til(4.januar(2023))),
                omgjortGrad = "DELVIS",
                internDeltakelseId = rammevedtakSøknadsbehandling.innvilgelsesperioder!!.valgteTiltaksdeltagelser.verdier.single().single().internDeltakelseId,
                opprettet = "2025-01-01T01:02:20.456789",
                gjeldendeBarnetilleggPerioder = """
                    [
                      {
                        "antallBarn": 0,
                        "periode": {
                          "fraOgMed": "2023-01-01",
                          "tilOgMed": "2023-01-04"
                        }
                      }
                    ]
                """.trimIndent(),
            )
            revurderingvedtakDTOJson.shouldBeEqualToRammevedtakDTO(
                id = rammevedtakRevurdering.id.toString(),
                behandlingId = revurdering.id.toString(),
                gjeldendeVedtaksperioder = listOf(5.januar(2023) til 31.mars(2023)),
                gjeldendeInnvilgetPerioder = emptyList(),
                opprinneligVedtaksperiode = 5.januar(2023) til 31.mars(2023),
                opprinneligInnvilgetPerioder = emptyList(),
                opprettet = "2025-01-01T01:02:45.456789",
                resultat = "STANS",
                barnetillegg = null,
                innvilgelsesperioder = null,
                saksbehandler = rammevedtakRevurdering.saksbehandler,
                beslutter = rammevedtakRevurdering.beslutter,
                erGjeldende = true,
                vedtaksdato = null,
                omgjortGrad = null,
                stanskommando = null,
                opphørskommando = null,
                omgjøringskommando = """
                    "OMGJØR": {
                      "perioderSomKanOmgjøres": [
                        {
                            "fraOgMed": "2023-01-05",
                            "tilOgMed": "2023-03-31"
                        }
                      ],
                      "type": "OMGJØR"
                    } 
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `verifiser vedtak dto ved revurdering til omgjøring`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sak, _, rammevedtakSøknadsbehandling, rammevedtakRevurdering, _) = iverksettSøknadsbehandlingOgOmgjøringInnvilgelse(
                tac,
            )!!
            val innvilgelsesperiode = vedtaksperiode()
            val søknadsbehandling = rammevedtakSøknadsbehandling.rammebehandling as Søknadsbehandling
            val revurdering = rammevedtakRevurdering.rammebehandling as Revurdering
            val sakDTOJson: JSONObject = hentSakForSaksnummer(tac, sak.saksnummer)!!
            val søknadsbehandlingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(0)
            val revurderingvedtakDTOJson: RammevedtakDTOJson =
                sakDTOJson.getJSONArray("alleRammevedtak").getJSONObject(1)
            sak.rammevedtaksliste.size.shouldBe(2)
            søknadsbehandlingvedtakDTOJson.shouldBeEqualToRammevedtakDTOinnvilgelse(
                id = sak.rammevedtaksliste[0].id.toString(),
                behandlingId = søknadsbehandling.id.toString(),
                gjeldendeVedtaksperioder = emptyList(),
                gjeldendeInnvilgetPerioder = emptyList(),
                erGjeldende = false,
                omgjortGrad = "HELT",
                internDeltakelseId = sak.rammevedtaksliste[0].innvilgelsesperioder!!.valgteTiltaksdeltagelser.verdier.single().single().internDeltakelseId,
                opprettet = "2025-01-01T01:02:20.456789",
                gjeldendeBarnetilleggPerioder = "[]",
            )
            revurderingvedtakDTOJson.shouldBeEqualToRammevedtakDTO(
                id = sak.rammevedtaksliste[1].id.toString(),
                behandlingId = revurdering.id.toString(),
                gjeldendeVedtaksperioder = listOf(innvilgelsesperiode),
                gjeldendeInnvilgetPerioder = listOf(innvilgelsesperiode),
                opprinneligVedtaksperiode = innvilgelsesperiode,
                opprinneligInnvilgetPerioder = listOf(innvilgelsesperiode),
                opprettet = "2025-01-01T01:02:45.456789",
                resultat = "OMGJØRING",
                saksbehandler = revurdering.saksbehandler!!,
                beslutter = revurdering.beslutter!!,
                erGjeldende = true,
                vedtaksdato = null,
                innvilgelsesperioder = """{
                    "tiltak": [
                        {
                            "internDeltakelseId": "${sak.rammevedtaksliste[1].innvilgelsesperioder!!.valgteTiltaksdeltagelser.verdier.single().single().internDeltakelseId}",
                            "erReversertOpphør": false,
                            "perioder": [
                                {
                                    "periode": {"fraOgMed": "2023-01-01", "tilOgMed": "2023-03-31"},
                                    "ugyldigTiltaksdeltakelse": null
                                }
                            ]
                        }
                    ],
                    "antallDagerPerMeldeperiode": [
                        {
                            "periode": {"fraOgMed": "2023-01-01", "tilOgMed": "2023-03-31"},
                            "antallDagerPerMeldeperiode": 10
                        }
                    ]
                }""",
                barnetillegg = """
                    {
                        "begrunnelse": {"verdi": null, "erSladdet": false},
                        "versjon": "V2",
                        "barn": [],
                        "perioder": [
                          {
                            "antallBarn": 0,
                            "periode": {
                            "fraOgMed": "2023-01-01",
                            "tilOgMed": "2023-03-31"
                            }
                          }
                        ]
                      }
                """.trimIndent(),
                omgjortGrad = null,
                omgjøringskommando = """
                    "OMGJØR":{
                      "perioderSomKanOmgjøres": [{
                        "fraOgMed": "2023-01-01",
                        "tilOgMed": "2023-03-31"
                      }],
                      "type": "OMGJØR"
                    }
                """.trimIndent(),
                stanskommando = """
                    "STANS": {
                        "tidligsteFraOgMedDato": "2023-01-01",
                        "type": "STANS",
                        "tvungenStansTilOgMedDato": "2023-03-31"
                    }
                """.trimIndent(),
                opphørskommando = """"OPPHØR": {
                      "innvilgelsesperioder": [
                        {
                          "fraOgMed": "2023-01-01",
                          "tilOgMed": "2023-03-31"
                        }
                      ],
                      "type": "OPPHØR"
                    }
                """.trimIndent(),
                forlengelseskommando = """"FORLENG": {
                      "forlengesFraOgMed": "2023-04-01",
                      "type": "FORLENG"
                    }
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `Kan ikke iverksette rammevedtak dersom det ikke er det nyeste på saken`() {
        val søknadsbehandlingPeriode = 1.til(10.april(2025))
        val revurderingPeriode = 1.til(10.juni(2025))
        withTestApplicationContext { tac ->
            val tiltaksdeltakelse = tiltaksdeltakelse(søknadsbehandlingPeriode)
            val (sak, _, rammevedtakSøknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse(
                tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioder(periode = søknadsbehandlingPeriode, valgtTiltaksdeltakelse = tiltaksdeltakelse),
                oppdatertTiltaksdeltakelse = tiltaksdeltakelse.medPeriode(fraOgMed = revurderingPeriode.fraOgMed, tilOgMed = revurderingPeriode.tilOgMed),
            )

            oppdaterRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                fritekstTilVedtaksbrev = "brevtekst",
                begrunnelseVilkårsvurdering = "begrunnelse",
                innvilgelsesperioder = innvilgelsesperioder(revurderingPeriode),
            )

            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, revurdering.id)
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter())

            // Klokke satt før søknadsbehandlingsvedtaket sitt opprettet-tidspunkt, slik at det nye revurderingsvedtaket ikke ville blitt det «siste» vedtaket dersom listen ble sortert på opprettet.
            val klokkeFørSøknadsbehandlingsvedtaket = fixedClockAt(1.april(2025))
            val søknadsvedtakOpprettet = rammevedtakSøknadsbehandling.opprettet
            require(nå(klokkeFørSøknadsbehandlingsvedtaket).isBefore(søknadsvedtakOpprettet)) {
                "Forutsetter at den tidligere klokken er før søknadsbehandlingsvedtaket sitt opprettet-tidspunkt"
            }

            val iverksettServiceMedTidligereKlokke = IverksettRammebehandlingService(
                rammebehandlingRepo = tac.behandlingContext.rammebehandlingRepo,
                rammevedtakRepo = tac.behandlingContext.rammevedtakRepo,
                meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo,
                brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo,
                meldeperiodeRepo = tac.meldekortContext.meldeperiodeRepo,
                sessionFactory = tac.sessionFactory,
                sakService = tac.sakContext.sakService,
                clock = klokkeFørSøknadsbehandlingsvedtaket,
                oppdaterBeregningOgSimuleringRammebehandlingService = tac.behandlingContext.oppdaterBeregningOgSimuleringRammebehandlingService,
                statistikkService = tac.statistikkContext.statistikkService,
            )

            // Vi når aldri guarden for VedtakErIkkeSisteVedtakPåSaken.
            // Attesteringer avviser en godkjenning som er før sendingen til beslutning.
            val exception = shouldThrow<IllegalArgumentException> {
                iverksettServiceMedTidligereKlokke.iverksettRammebehandling(
                    rammebehandlingId = revurdering.id,
                    beslutter = ObjectMother.beslutter(),
                    sakId = sak.id,
                    correlationId = CorrelationId.generate(),
                )
            }
            exception.message shouldContain "Den nye attesteringen kan ikke være før den siste attesteringen"
        }
    }

    @Test
    fun `revurdering sendt til beslutning skal ikke iverksettes dersom en annen behandling har blitt iverksett`() {
        withTestApplicationContext { tac ->
            val (sak, _, rammevedtakSøknadsbehandling, revurderingA) = iverksettSøknadsbehandlingOgStartRevurderingStans(
                tac,
            )
            val stansFraOgMed = rammevedtakSøknadsbehandling.rammebehandling.vedtaksperiode!!.fraOgMed

            oppdaterRevurderingStans(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurderingA.id,
                begrunnelseVilkårsvurdering = null,
                fritekstTilVedtaksbrev = null,
                valgteHjemler = setOf(HjemmelForStans.Alder),
                stansFraOgMed = stansFraOgMed,
                harValgtStansFraFørsteDagSomGirRett = false,
            )
            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, revurderingA.id)
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurderingA.id), saksbehandler = ObjectMother.beslutter())

            // Starter revurdering før første er iverksatt; den vil dermed være basert på en sak-tilstand som ikke inkluderer revurderingA sin omgjøring av søknadsbehandlingen.
            val (_, revurderingB) = startRevurderingInnvilgelse(tac, sak.id)
            oppdaterRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurderingB.id,
                begrunnelseVilkårsvurdering = null,
                fritekstTilVedtaksbrev = null,
            )
            sendRevurderingTilBeslutningForBehandlingId(tac, sak.id, revurderingB.id)
            taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurderingB.id), saksbehandler = ObjectMother.beslutter())

            // Iverksetting av A skal lykkes
            iverksettForBehandlingId(tac, sak.id, revurderingA.id)

            // Iverksetting av B skal nå feile fordi omgjøringsdataene er utdatert ift. den oppdaterte saken.
            iverksettForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurderingB.id,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it.harKode("omgjøringsgrunnlaget_er_endret") },
            )
        }
    }
}

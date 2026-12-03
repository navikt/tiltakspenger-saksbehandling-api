package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.oppdater

import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.toDTO
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Avslagsgrunnlag
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForOpphør
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SkalJournalføreNotat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.antallDagerForHeleForlengelsen
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.tiltaksdeltakelsenSomForlenges
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.tilOppdaterBarnetilleggDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.AntallDagerPerMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.ForlengetTiltaksdeltakelseDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperioderDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilHjemmelForOpphørDTO
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.medQuotes
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import org.intellij.lang.annotations.Language
import java.time.LocalDate

interface OppdaterRammebehandlingBuilder {

    suspend fun ApplicationTestBuilder.oppdaterSøknadsbehandlingInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        skalSendeVedtaksbrev: Boolean = true,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        barnetillegg: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        // Overstyrer barnetillegget med rå json, f.eks. for å teste ugyldig input.
        barnetilleggJson: String = serialize(barnetillegg.tilOppdaterBarnetilleggDTO()),
        prioriteringBegrunnelse: String? = null,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "INNVILGELSE",
              ${
            innvilgelseJson(
                innvilgelsesperioder.tilDTOMedDeltakelseFra(tac.behandlingContext.rammebehandlingRepo.hent(behandlingId)),
                barnetilleggJson,
                begrunnelseVilkårsvurdering,
                fritekstTilVedtaksbrev,
                skalSendeVedtaksbrev,
                prioriteringBegrunnelse,
                skalJournalføreNotat,
            )
        }
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterSøknadsbehandlingIkkeValgt(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "IKKE_VALGT",
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
              "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterSøknadsbehandlingAvslag(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        avslagsgrunner: Set<Avslagsgrunnlag> = setOf(Avslagsgrunnlag.DeltarIkkePåArbeidsmarkedstiltak),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "AVSLAG",
              "avslagsgrunner": [${avslagsgrunner.joinToString(",") { it.toString().medQuotes() }}],
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "skalSendeVedtaksbrev" : $skalSendeVedtaksbrev,
              "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
              "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterRevurderingInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        barnetillegg: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "REVURDERING_INNVILGELSE",
              ${
            innvilgelseJson(
                innvilgelsesperioder.tilDTOMedDeltakelseFra(tac.behandlingContext.rammebehandlingRepo.hent(behandlingId)),
                serialize(barnetillegg.tilOppdaterBarnetilleggDTO()),
                begrunnelseVilkårsvurdering,
                fritekstTilVedtaksbrev,
                skalSendeVedtaksbrev,
                prioriteringBegrunnelse,
                skalJournalføreNotat,
            )
        }
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterOmgjøringInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        vedtaksperiode: Periode,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
        barnetillegg: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "OMGJØRING",
              "vedtaksperiode": ${serialize(vedtaksperiode.toDTO())},
              ${
            innvilgelseJson(
                innvilgelsesperioder.tilDTOMedDeltakelseFra(tac.behandlingContext.rammebehandlingRepo.hent(behandlingId)),
                serialize(barnetillegg.tilOppdaterBarnetilleggDTO()),
                begrunnelseVilkårsvurdering,
                fritekstTilVedtaksbrev,
                skalSendeVedtaksbrev,
                prioriteringBegrunnelse,
                skalJournalføreNotat,
            )
        }
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterOmgjøringOpphør(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        vedtaksperiode: Periode,
        valgteHjemler: Set<HjemmelForOpphør> = setOf(HjemmelForOpphør.DeltarIkkePåArbeidsmarkedstiltak),
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "OMGJØRING_OPPHØR",
              "vedtaksperiode": ${serialize(vedtaksperiode.toDTO())},
              "valgteHjemler": [${valgteHjemler.joinToString(",") { it.tilHjemmelForOpphørDTO().toString().medQuotes() }}],
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "skalSendeVedtaksbrev" : $skalSendeVedtaksbrev,
              "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
              "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterOmgjøringIkkeValgt(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        prioriteringBegrunnelse: String? = null,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "resultat": "OMGJØRING_IKKE_VALGT",
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    /**
     * Forlenger enten én tiltaksdeltakelse til og med [tilOgMed], eller hver av [tiltaksdeltakelser] til og med sin egen dato.
     *
     * @param tiltaksdeltakerId Null betyr tiltaksdeltakelsen på siste innvilgede dag i vedtaket som forlenges.
     * @param barnetillegg Null betyr at barnetillegget utledes fra vedtaket som forlenges.
     * @param antallDagerPerMeldeperiode Null betyr antall dager på siste innvilgede dag i vedtaket som forlenges, for hele forlengelsen.
     */
    suspend fun ApplicationTestBuilder.oppdaterForlengelse(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        tilOgMed: LocalDate? = null,
        tiltaksdeltakerId: TiltaksdeltakerId? = null,
        tiltaksdeltakelser: List<Pair<TiltaksdeltakerId, LocalDate>>? = null,
        barnetillegg: Barnetillegg? = null,
        antallDagerPerMeldeperiode: List<PeriodeMedVerdi<AntallDagerForMeldeperiode>>? = null,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
    ): Triple<Sak, Rammebehandling, String> {
        require((tilOgMed == null) != (tiltaksdeltakelser == null)) { "Angi enten tilOgMed eller tiltaksdeltakelser" }
        val sak = tac.sakContext.sakRepo.hentForSakId(sakId)!!
        val forlengedeTiltaksdeltakelser = tiltaksdeltakelser?.map { (id, dato) -> ForlengetTiltaksdeltakelseDTO(id.toString(), dato) }
            ?: listOf(ForlengetTiltaksdeltakelseDTO((tiltaksdeltakerId ?: sak.tiltaksdeltakelsenSomForlenges(behandlingId)).toString(), tilOgMed!!))
        val antallDager = (antallDagerPerMeldeperiode ?: sak.antallDagerForHeleForlengelsen(behandlingId, forlengedeTiltaksdeltakelser.maxOf { it.tilOgMed }))
            .map { AntallDagerPerMeldeperiodeDTO(periode = it.periode.toDTO(), antallDagerPerMeldeperiode = it.verdi.value) }

        @Language("JSON")
        val body = """
            {
              "resultat": "FORLENGELSE",
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "tiltaksdeltakelser": ${serialize(forlengedeTiltaksdeltakelser)},
              "antallDagerPerMeldeperiode": ${serialize(antallDager)},
              "barnetillegg": ${barnetillegg?.let { serialize(it.tilOppdaterBarnetilleggDTO()) }},
              "skalSendeVedtaksbrev": true,
              "skalJournalføreNotat": ${serialize(SkalJournalføreNotat.INGEN.tilDTO())}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterRevurderingStans(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        stansFraOgMed: LocalDate? = null,
        harValgtStansFraFørsteDagSomGirRett: Boolean = stansFraOgMed == null,
        valgteHjemler: Set<HjemmelForStans> = setOf(HjemmelForStans.DeltarIkkePåArbeidsmarkedstiltak),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): Triple<Sak, Rammebehandling, String> {
        @Language("JSON")
        val body = """
            {
              "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
              "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
              "valgteHjemler": [${valgteHjemler.joinToString(",") { it.tilDTO().toString().medQuotes() }}],
              "harValgtStansFraFørsteDagSomGirRett": $harValgtStansFraFørsteDagSomGirRett,
              "stansFraOgMed": ${stansFraOgMed?.toString()?.medQuotes()},
              "resultat": "STANS",
              "skalSendeVedtaksbrev" : $skalSendeVedtaksbrev,
              "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
              "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())}
            }
        """.trimIndent()

        return oppdaterBehandling(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            body = body,
            forventet = forventet,
            saksbehandler = saksbehandler,
        )
    }

    suspend fun ApplicationTestBuilder.oppdaterBehandling(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        body: String,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
    ): Triple<Sak, Rammebehandling, String> {
        val jwt = tac.lagToken()
        tac.leggTilBruker(jwt, saksbehandler)
        defaultRequestWithAssertions(
            HttpMethod.POST,
            "/sak/$sakId/behandling/$behandlingId/oppdater",
            jwt = jwt,
            forventet = forventet,
            body = body,
        ).apply {
            val bodyAsText = this.body
            val sak = tac.sakContext.sakRepo.hentForSakId(sakId)!!
            val behandling = tac.behandlingContext.rammebehandlingRepo.hent(behandlingId)
            return Triple(sak, behandling, bodyAsText)
        }
    }

    /**
     * Bytter ut ukjente deltakelse-id-er i innvilgelsesperiodene med behandlingens faktiske.
     * Kallstedene uttrykker hvilke perioder som innvilges; deltakelsen eies av flyten og har unik id per test.
     * Jobber på DTO-nivå slik at serverens validering av periodene fortsatt nås av tester som tester den.
     * Perioder som er reversert opphør beholder deltakelsen sin, siden den ikke skal finnes i saksopplysningene.
     */
    private fun Innvilgelsesperioder.tilDTOMedDeltakelseFra(behandling: Rammebehandling): InnvilgelsesperioderDTO {
        val kjenteDeltakelser = behandling.saksopplysninger.tiltaksdeltakelser.value
        val dto = tilDTO(behandling.saksopplysninger.tiltaksdeltakelser)
        return dto.copy(
            tiltak = dto.tiltak.flatMap { dto ->
                if (dto.erReversertOpphør || kjenteDeltakelser.any { it.internDeltakelseId.toString() == dto.internDeltakelseId }) {
                    listOf(dto)
                } else {
                    dto.perioder.map { periode ->
                        val dekkende = kjenteDeltakelser.firstOrNull { deltakelse ->
                            deltakelse.lukketPeriode?.inneholderHele(periode.periode.toDomain()) == true
                        }
                        val erstatning = dekkende ?: kjenteDeltakelser.firstOrNull()
                        // Uten kjente deltakelser lar vi dto-en stå, slik at serveren svarer med sin egen feil.
                        dto.copy(
                            internDeltakelseId = erstatning?.internDeltakelseId?.toString() ?: dto.internDeltakelseId,
                            perioder = listOf(periode),
                        )
                    }
                }
            },
        )
    }

    private fun innvilgelseJson(
        innvilgelsesperioder: InnvilgelsesperioderDTO,
        barnetilleggJson: String,
        begrunnelseVilkårsvurdering: String? = null,
        fritekstTilVedtaksbrev: String? = null,
        skalSendeVedtaksbrev: Boolean = true,
        prioriteringBegrunnelse: String? = null,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    ): String {
        return """            
            "begrunnelseVilkårsvurdering": ${begrunnelseVilkårsvurdering?.medQuotes()},
            "fritekstTilVedtaksbrev": ${fritekstTilVedtaksbrev?.medQuotes()},
            "innvilgelsesperioder": ${serialize(innvilgelsesperioder)},
            "barnetillegg": $barnetilleggJson,
        "skalSendeVedtaksbrev": $skalSendeVedtaksbrev,
        "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
        "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())}
        """.trimIndent()
    }
}

private fun String?.tilPrioriteringJson(): String? = this?.let { "{\"begrunnelse\": ${it.medQuotes()}}" }

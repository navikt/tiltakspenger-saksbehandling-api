package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.oppdater

import arrow.core.Tuple5
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.DEFAULT_DAGER_MED_TILTAKSPENGER_FOR_PERIODE
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.felles.erHelg
import no.nav.tiltakspenger.saksbehandling.infra.route.MeldekortbehandlingDTOJson
import no.nav.tiltakspenger.saksbehandling.infra.route.MeldeperiodeKjedeDTOJson
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.DELTATT_UTEN_LØNN_I_TILTAKET
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.IKKE_TILTAKSDAG
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdaterMeldekortdagDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdatertMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.tilMeldekortDagStatusDTO
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import org.json.JSONObject
import java.time.LocalDate

/**
 * Route: [no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.oppdaterMeldekortbehandlingRoute]
 * Dto: [no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.MeldeperiodeKjedeDTO]
 */
interface OppdaterMeldekortbehandlingBuilder {

    /**
     * 1. Oppretter sak, søknad og iverksetter en innvilget søknadsbehandling.
     * 2. Oppretter meldekortbehandling for sakens første meldeperiode. `(UNDER_BEHANDLING)`
     * 3. Oppdaterer meldekortbehandlingen. `(UNDER_BEHANDLING)`
     */
    suspend fun ApplicationTestBuilder.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
        tac: TestApplicationContext,
        fnr: Fnr = ObjectMother.gyldigFnr(),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        begrunnelse: String? = null,
        tekstTilVedtaksbrev: String? = null,
        meldeperioder: List<OppdatertMeldeperiodeDTO>? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioriteringBegrunnelse: String? = null,
        vedtaksperiode: Periode = 1.til(10.april(2025)),
        tiltaksdeltakelse: TiltaksdeltakelseIntern = ObjectMother.tiltaksdeltakelseTac(
            fom = vedtaksperiode.fraOgMed,
            tom = vedtaksperiode.tilOgMed,
        ),
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(
            periode = vedtaksperiode,
            valgtTiltaksdeltakelse = tiltaksdeltakelse,
            antallDagerPerMeldeperiode = AntallDagerForMeldeperiode(DEFAULT_DAGER_MED_TILTAKSPENGER_FOR_PERIODE),
        ),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        medJsonBody: ((String) -> Unit)? = null,
    ): Tuple5<Sak, Søknad, Rammevedtak, MeldekortUnderBehandling, MeldeperiodeKjedeDTOJson>? {
        val (sak, søknad, rammevedtakSøknadsbehandling, meldekortUnderBehandling, _) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(
            tac = tac,
            fnr = fnr,
            saksbehandler = saksbehandler,
            vedtaksperiode = vedtaksperiode,
            tiltaksdeltakelse = tiltaksdeltakelse,
            innvilgelsesperioder = innvilgelsesperioder,
        ) ?: return null

        val (oppdatertSak, oppdatertMeldekortbehandling, json) = oppdaterMeldekortbehandling(
            tac = tac,
            sakId = sak.id,
            meldekortId = meldekortUnderBehandling.id,
            saksbehandler = saksbehandler,
            begrunnelse = begrunnelse,
            tekstTilVedtaksbrev = tekstTilVedtaksbrev,
            meldeperioder = meldeperioder,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            prioriteringBegrunnelse = prioriteringBegrunnelse,
            forventet = forventet,
            medJsonBody = medJsonBody,
        ) ?: return null

        return Tuple5(
            oppdatertSak,
            søknad,
            rammevedtakSøknadsbehandling,
            oppdatertMeldekortbehandling,
            json,
        )
    }

    /**
     * Forventer at meldekortbehandlingen er i status UNDER_BEHANDLING.
     * @param meldeperioder Dersom null, bygges en standard meldeperiode basert på sakens meldeperioder.
     */
    suspend fun ApplicationTestBuilder.opprettOgOppdaterMeldekortbehandling(
        tac: TestApplicationContext,
        sakId: SakId,
        kjedeId: MeldeperiodeKjedeId = tac.sakContext.sakRepo.hentForSakId(sakId)!!.meldeperiodeKjeder.sisteMeldeperiodePerKjede.first().kjedeId,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        begrunnelse: String? = null,
        tekstTilVedtaksbrev: String? = null,
        meldeperioder: List<OppdatertMeldeperiodeDTO>? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioriteringBegrunnelse: String? = null,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        medJsonBody: ((String) -> Unit)? = null,
    ): Triple<Sak, MeldekortUnderBehandling, MeldeperiodeKjedeDTOJson>? {
        val (_, opprettetMeldekortbehandling, _) = opprettMeldekortbehandlingForSakId(
            tac = tac,
            sakId = sakId,
            kjedeId = kjedeId,
            saksbehandler = saksbehandler,
        ) ?: return null

        return oppdaterMeldekortbehandling(
            tac = tac,
            sakId = sakId,
            meldekortId = opprettetMeldekortbehandling.id,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            prioriteringBegrunnelse = prioriteringBegrunnelse,
            saksbehandler = saksbehandler,
            meldeperioder = meldeperioder,
            begrunnelse = begrunnelse,
            tekstTilVedtaksbrev = tekstTilVedtaksbrev,
            forventet = forventet,
            medJsonBody = medJsonBody,
        )
    }

    /**
     * Forventer at meldekortbehandlingen er i status UNDER_BEHANDLING.
     * @param meldeperioder Dersom null, fylles dager basert på sakens meldeperioden.
     */
    suspend fun ApplicationTestBuilder.oppdaterMeldekortbehandling(
        tac: TestApplicationContext,
        sakId: SakId,
        meldekortId: MeldekortId,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        begrunnelse: String? = null,
        tekstTilVedtaksbrev: String? = null,
        meldeperioder: List<OppdatertMeldeperiodeDTO>? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioriteringBegrunnelse: String? = null,
        sistEndret: String? = null,
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
        medJsonBody: ((String) -> Unit)? = null,
    ): Triple<Sak, MeldekortUnderBehandling, MeldeperiodeKjedeDTOJson>? {
        val jwt = tac.lagToken()
        tac.leggTilBruker(jwt, saksbehandler)
        val meldeperioderIBody = buildMeldeperioderBody(
            tac = tac,
            sakId = sakId,
            meldekortId = meldekortId,
            meldeperioder = meldeperioder,
        )
        val response = defaultRequestWithAssertions(
            HttpMethod.POST,
            "/sak/$sakId/meldekort/$meldekortId/oppdater",
            jwt = jwt,
            forventet = forventet,
            body = """
                {
                "begrunnelse":${if (begrunnelse != null) "\"$begrunnelse\"" else null},
                "tekstTilVedtaksbrev":${if (tekstTilVedtaksbrev != null) "\"$tekstTilVedtaksbrev\"" else null},
                "meldeperioder":$meldeperioderIBody,
                "skalJournalføreVedtaksbrev":$skalJournalføreVedtaksbrev,
                "skalDistribuereVedtaksbrev":$skalDistribuereVedtaksbrev,
                "skalJournalføreNotat":$skalJournalføreNotat,
                "prioritering":${prioriteringBegrunnelse?.let { "{\"begrunnelse\":\"$it\"}" }},
                "sistEndret":${sistEndret?.let { "\"$it\"" }}
                }
            """.trimIndent(),
        )
        val bodyAsText = response.body
        if (medJsonBody != null) {
            medJsonBody(bodyAsText)
        }
        if (response.statusCode != 200) {
            return null
        }

        val jsonObject: MeldekortbehandlingDTOJson = JSONObject(bodyAsText)
        val oppdatertSak = tac.sakContext.sakRepo.hentForSakId(sakId)!!

        return Triple(
            oppdatertSak,
            oppdatertSak.hentMeldekortbehandling(meldekortId) as MeldekortUnderBehandling,
            jsonObject,
        )
    }

    fun buildMeldeperioderBody(
        tac: TestApplicationContext,
        sakId: SakId,
        meldekortId: MeldekortId,
        meldeperioder: List<OppdatertMeldeperiodeDTO>?,
    ): String {
        val perioder = meldeperioder ?: defaultMeldeperioderBasertPåMeldekort(tac, sakId, meldekortId)
        return perioder.joinToString(prefix = "[", postfix = "]", separator = ",") { mp ->
            val dagerJson = mp.dager.joinToString(prefix = "[", postfix = "]", separator = ",") { dag ->
                """
                    {
                        "dato":"${dag.dato}",
                        "status":"${dag.status}"
                    }
                """.trimIndent()
            }
            """
                {
                    "kjedeId":"${mp.kjedeId}",
                    "dager":$dagerJson
                }
            """.trimIndent()
        }
    }

    /**
     * Bygger standard [OppdatertMeldeperiodeDTO]-er for hele meldekortbehandlingen.
     */
    fun defaultMeldeperioderBasertPåMeldekort(
        tac: TestApplicationContext,
        sakId: SakId,
        meldekortId: MeldekortId,
    ): List<OppdatertMeldeperiodeDTO> {
        val sak = tac.sakContext.sakRepo.hentForSakId(sakId)!!
        val meldekortbehandling = sak.hentMeldekortbehandling(meldekortId) as MeldekortUnderBehandling
        return meldekortbehandling.meldeperioder!!.map { meldeperiodebehandling ->
            OppdatertMeldeperiodeDTO(
                kjedeId = meldeperiodebehandling.kjedeId.verdi,
                dager = defaultDagerBasertPåMeldeperiode(meldeperiodebehandling).map { (dato, status) ->
                    OppdaterMeldekortdagDTO(
                        dato = dato,
                        status = status.tilMeldekortDagStatusDTO(),
                    )
                },
            )
        }
    }

    private fun defaultDagerBasertPåMeldeperiode(
        meldeperiodebehandling: Meldeperiodebehandling,
    ): List<Pair<LocalDate, MeldekortDagStatus>> {
        val meldeperiode = meldeperiodebehandling.meldeperiode
        val antallDager = meldeperiode.maksAntallDagerForMeldeperiode
        val dager = meldeperiodebehandling.dager

        // Resten av dagene er IKKE_RETT_TIL_TILTAKSPENGER og kan aldri overstyres.
        val tilgjengeligeDager = dager.filter { it.status == MeldekortDagStatus.IKKE_BESVART }

        val (uke1, uke2) = tilgjengeligeDager.partition { it.dato < meldeperiode.periode.fraOgMed.plusDays(7) }

        val (uke1Ukedager, uke1Helgedager) = uke1.partition { !it.dato.erHelg() }
        val (uke2Ukedager, uke2Helgedager) = uke2.partition { !it.dato.erHelg() }

        val dagerPerUke = antallDager / 2
        val restDager = antallDager % 2

        val uke1Deltakelse = (uke1Ukedager + uke1Helgedager).take(dagerPerUke + restDager)
        val uke2Deltakelse = (uke2Ukedager + uke2Helgedager).take(dagerPerUke)

        val dagerMedDeltakelse = (uke1Deltakelse + uke2Deltakelse).map { it.dato }.toSet()

        return dager.map { dag ->
            when {
                dag.status == IKKE_RETT_TIL_TILTAKSPENGER -> dag.dato to IKKE_RETT_TIL_TILTAKSPENGER
                dag.dato in dagerMedDeltakelse -> dag.dato to DELTATT_UTEN_LØNN_I_TILTAKET
                else -> dag.dato to IKKE_TILTAKSDAG
            }
        }
    }
}

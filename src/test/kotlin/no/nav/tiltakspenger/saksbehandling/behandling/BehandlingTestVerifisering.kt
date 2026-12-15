package no.nav.tiltakspenger.saksbehandling.behandling

import io.kotest.assertions.json.shouldEqualJson
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SkalJournalføreNotat
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.RammebehandlingResultatTypeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilDTO
import no.nav.tiltakspenger.saksbehandling.infra.route.ikkeSladdetTekst
import no.nav.tiltakspenger.saksbehandling.infra.route.shouldEqualJsonIgnoringTimestamps
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import org.json.JSONObject

fun String.shouldBeRevurderingDTO(
    ignorerTidspunkt: Boolean = true,
    sakId: SakId,
    saksnummer: Saksnummer,
    behandlingId: RammebehandlingId,
    klagebehandlingId: KlagebehandlingId? = null,
    omgjørVedtak: VedtakId? = null,
    rammevedtakId: VedtakId?,
    avbrutt: String? = null,
    saksbehandler: String = "saksbehandlerKlagebehandling",
    attesteringer: List<String> = listOf(
        """{
              "tekst": {"verdi": null, "erSladdet": false},
              "utførtAv": "$saksbehandler",
              "tidspunkt": "2025-01-01T01:03:04.456789",
              "status": "SENDT_TIL_BESLUTNING"
            }""",
        """{
              "tekst": {"verdi": null, "erSladdet": false},
              "utførtAv": "B12345",
              "tidspunkt": "2025-01-01T01:03:04.456789",
              "status": "GODKJENT"
            }""",
    ),
    utbetalingskontroll: String? = null,
    barnetilleggBegrunnelse: String? = null,
    antallBarn: Int = 0,
    barnetillegg: Boolean = true,
    // Barna i barnetillegget som JSON, der null betyr V1 uten barn.
    barnetilleggBarn: String? = "[]",
    iverksattTidspunkt: String? = "2025-01-01T01:03:05.456789",
    vedtaksperiode: String? = """{"fraOgMed": "2023-01-01","tilOgMed": "2023-03-31"}""",
    fritekstTilVedtaksbrev: String? = null,
    resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.OMGJØRING,
    manueltBehandlesGrunner: List<String> = emptyList(),
    beslutter: String? = "B12345",
    begrunnelseVilkårsvurdering: String? = null,
    tilbakekrevingId: String? = null,
    utbetaling: String? = null,
    ventestatus: List<String> = emptyList(),
    venterTil: String? = null,
    internDeltakelseId: String,
    innvilgelsesperiode: Boolean = true,
    antallDagerPerMeldeperiode: Int = 10,
    sistEndret: String = "2025-01-01T01:03:05.456789",
    status: String = "VEDTATT",
    skalSendeVedtaksbrev: Boolean = true,
    skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    prioriteringBegrunnelse: String? = null,
    gyldigeKommandoer: List<String> = emptyList(),
    // JSON for feltet.
    // Null betyr at feltet ikke sammenlignes.
    tidslinjeFørOgEtter: String? = null,
    tiltakshistorikk: String = """{"innslag": [], "harEndringEtterSistEndret": false}""",
    // JSON for barna det kan gis barnetillegg for.
    barnetilleggKandidater: String = "[]",
    periodeFraOgMed: String = "2023-01-01",
    periodeTilOgMed: String = "2023-03-31",
    eksternDeltagelseId: String,
    eksternTiltaksgjennomføringsId: String = "358f6fe9-ebbe-4f7d-820f-2c0f04055c23",
    tiltakTypeNavn: String = "Arbeidsmarkedsoppfølging gruppe",
    deltakelseProsent: String = "100",
    antallDagerPerUke: String = "5",
    valgtHjemmelHarIkkeRettighet: List<String>? = null,
    harValgtStansFraFørsteDagSomGirRett: Boolean? = null,
) {
    val skjulPeriodebaserteFelter = resultat == RammebehandlingResultatTypeDTO.OMGJØRING_IKKE_VALGT ||
        resultat == RammebehandlingResultatTypeDTO.STANS
    val visBarnetilleggField = !skjulPeriodebaserteFelter
    val visInnvilgelsesperioderField = !skjulPeriodebaserteFelter
    val valgtHjemmelJson = valgtHjemmelHarIkkeRettighet
        ?.let { """"valgtHjemmelHarIkkeRettighet": [${it.joinToString(",") { v -> "\"$v\"" }}],""" }
        ?: ""
    val harValgtStansJson = harValgtStansFraFørsteDagSomGirRett
        ?.let { """"harValgtStansFraFørsteDagSomGirRett": $it,""" }
        ?: ""

    val expected = """
        {
          "id": "$behandlingId",
          "sakId": "$sakId",
          "saksnummer": "$saksnummer",
          "klagebehandlingId": ${klagebehandlingId?.let { "\"$it\"" }},
          "avbrutt": $avbrutt,
          "attesteringer": $attesteringer,
          "saksbehandler": "$saksbehandler",
          "utbetalingskontroll": ${utbetalingskontroll?.let { "\"$it\"" } ?: "null"},
          ${
        if (visBarnetilleggField) {
            """
                  "barnetillegg": ${
                if (barnetillegg) {
                    """{
                "begrunnelse": ${ikkeSladdetTekst(barnetilleggBegrunnelse)},
                "versjon": "${if (barnetilleggBarn == null) "V1" else "V2"}",
                "barn": $barnetilleggBarn,
                "perioder": [
                    {
                        "antallBarn": $antallBarn,
                        "periode": {
                            "fraOgMed": "$periodeFraOgMed",
                            "tilOgMed": "$periodeTilOgMed"
                        }
                    }
                ]
            }"""
                } else {
                    null
                }
            },
            """.trimIndent()
        } else {
            ""
        }
    }
          "iverksattTidspunkt": ${iverksattTidspunkt?.let { "\"$it\"" }},
          "vedtaksperiode": $vedtaksperiode,
          "fritekstTilVedtaksbrev": ${ikkeSladdetTekst(fritekstTilVedtaksbrev)},
          "resultat": "$resultat",
          "automatiskOpprettedeGrunner": [],
          "perioderForReversertOpphør": [],
          "manueltBehandlesGrunner": [${manueltBehandlesGrunner.joinToString(",") { "\"$it\"" }}],
          "type": "REVURDERING",
          "beslutter": ${beslutter?.let { "\"$it\"" }},
          "begrunnelseVilkårsvurdering": ${ikkeSladdetTekst(begrunnelseVilkårsvurdering)},
          "tilbakekrevingId": ${tilbakekrevingId?.let { "\"$it\"" }},
          "utbetaling": ${utbetaling?.let { "\"$it\"" }},
          "ventestatus": ${ventestatus.let { "[${it.joinToString(",")}]" }},
          "venterTil": ${venterTil?.let { "\"$it\"" }},
          $valgtHjemmelJson
          $harValgtStansJson
          ${
        if (visInnvilgelsesperioderField) {
            """"innvilgelsesperioder": ${
                if (innvilgelsesperiode) {
                    """
                {
            "tiltak": [
                {
                    "internDeltakelseId": "$internDeltakelseId",
                    "erReversertOpphør": false,
                    "perioder": [
                        {
                            "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"},
                            "ugyldigTiltaksdeltakelse": null
                        }
                    ]
                }
            ],
            "antallDagerPerMeldeperiode": [
                {
                    "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"},
                    "antallDagerPerMeldeperiode": $antallDagerPerMeldeperiode
                }
            ]
        }
                    """.trimIndent()
                } else {
                    null
                }

            },"""
        } else {
            ""
        }
    }
          ${
        if (resultat == RammebehandlingResultatTypeDTO.OMGJØRING || resultat == RammebehandlingResultatTypeDTO.OMGJØRING_IKKE_VALGT) {
            """
              "omgjørVedtak": "$omgjørVedtak",
              "omgjørRammevedtak": [
                {
                  "vedtakId": "$omgjørVedtak",
                  "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"},
                  "omgjøringsgrad": "HELT"
                }
              ],
            """.trimIndent()
        } else {
            ""
        }
    }
          "saksopplysninger": {
            "oppslagstidspunkt": "2025-01-01T01:02:52.456789",
            "tiltaksdeltagelse": [
              {
                "gjennomforingsprosent": null,
                "eksternDeltagelseId": "$eksternDeltagelseId",
                "gjennomføringId": "$eksternTiltaksgjennomføringsId",
                "antallDagerPerUke": $antallDagerPerUke,
                "deltakelseStatus": "Deltar",
                "typeNavn": "$tiltakTypeNavn",
                "periode": {
                  "fraOgMed": "$periodeFraOgMed",
                  "tilOgMed": "$periodeTilOgMed"
                },
                "kilde": "Komet",
                "internDeltakelseId": "$internDeltakelseId",
                "deltakelseProsent": $deltakelseProsent,
                "kanInnvilges": true
              }
            ],
            "tiltaksdeltakelserSomFratarRett": [],
            "fødselsdato": ${ikkeSladdetTekst("2001-01-01")},
            "ytelser": [],
            "tiltakspengevedtakFraArena": [],
            "dagpenger": [],
            "dagpengesøknader": [],
            "periode": {
              "fraOgMed": "$periodeFraOgMed",
              "tilOgMed": "$periodeTilOgMed"
            }
          },
          "rammevedtakId": ${rammevedtakId?.let { "\"$it\"" }},
          "opprettet": "TIMESTAMP",
          "sistEndret": "$sistEndret",
          "status": "$status",
          "skalSendeVedtaksbrev": $skalSendeVedtaksbrev,
          "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
          "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())},
          "beslutterEndringer": {"skalJournalføreNotat": null},
          "tiltakshistorikk": $tiltakshistorikk,
          "barnetilleggKandidater": $barnetilleggKandidater,
          "innvilgbarePerioder": [
            {
              "internDeltakelseId": "$internDeltakelseId",
              "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"}
            }
          ],
          "gyldigeKommandoer": ${gyldigeKommandoer.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }}${tidslinjeFørOgEtter.tilValgfrittJsonFelt()}
        }
    """

    val actual = this.utenTidslinjeFørOgEtterDersomIkkeForventet(tidslinjeFørOgEtter).utenAttesteringsIder()
    if (ignorerTidspunkt) {
        actual.shouldEqualJsonIgnoringTimestamps(expected)
    } else {
        actual.shouldEqualJson(expected)
    }
}

fun String.shouldBeSøknadsbehandlingDTO(
    ignorerTidspunkt: Boolean = true,
    sakId: SakId,
    saksnummer: Saksnummer,
    behandlingId: RammebehandlingId,
    klagebehandlingId: KlagebehandlingId? = null,
    rammevedtakId: VedtakId? = null,
    søknadId: SøknadId,
    vedtaksperiode: String? = """{"fraOgMed": "2023-01-01","tilOgMed": "2023-03-31"}""",
    iverksattTidspunkt: String? = "2025-01-01T01:03:06.456789",
    attesteringer: List<String> = emptyList(),
    saksbehandler: String = "saksbehandlerKlagebehandling",
    utbetalingskontroll: String? = null,
    barnetilleggBegrunnelse: String? = null,
    antallBarn: Int = 0,
    barnetillegg: Boolean = true,
    // Barna i barnetillegget som JSON, der null betyr V1 uten barn.
    barnetilleggBarn: String? = "[]",
    fritekstTilVedtaksbrev: String? = null,
    resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.INNVILGELSE,
    beslutter: String? = "B12345",
    begrunnelseVilkårsvurdering: String? = null,
    tilbakekrevingId: String? = null,
    utbetaling: String? = null,
    ventestatus: List<String> = emptyList(),
    venterTil: String? = null,
    internDeltakelseId: String,
    innvilgelsesperiode: Boolean = true,
    antallDagerPerMeldeperiode: Int = 10,
    sistEndret: String = "2025-01-01T01:03:06.456789",
    status: String = "VEDTATT",
    skalSendeVedtaksbrev: Boolean = true,
    prioriteringBegrunnelse: String? = null,
    skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
    gyldigeKommandoer: List<String> = emptyList(),
    // JSON for feltet.
    // Null betyr at feltet ikke sammenlignes.
    tidslinjeFørOgEtter: String? = null,
    tiltakshistorikk: String = """{"innslag": [], "harEndringEtterSistEndret": false}""",
    // JSON for barna det kan gis barnetillegg for.
    barnetilleggKandidater: String = "[]",
    automatiskSaksbehandlet: Boolean = false,
    kanInnvilges: Boolean = true,
    manueltBehandlesGrunner: List<String> = emptyList(),
    eksternDeltagelseId: String,
    søknadTiltakId: String,
    søknadInternDeltakelseId: String = internDeltakelseId,
    avbrutt: String? = null,
    periodeFraOgMed: String = "2023-01-01",
    periodeTilOgMed: String = "2023-03-31",
    journalpostId: String = "123456789",
    eksternTiltaksgjennomføringsId: String = "358f6fe9-ebbe-4f7d-820f-2c0f04055c23",
    tiltakTypeNavn: String = "Arbeidsmarkedsoppfølging gruppe",
    søknadTiltakTypeNavn: String = tiltakTypeNavn,
    deltakelseProsent: String = "100",
    antallDagerPerUke: String = "5",
    avslagsgrunner: List<String>? = null,
    søknadHendelserJson: String = "[]",
) {
    val avslagsgrunnerJson = avslagsgrunner
        ?.let { """"avslagsgrunner": [${it.joinToString(",") { v -> "\"$v\"" }}],""" }
        ?: ""
    val visBarnetillegg = barnetillegg && avslagsgrunner == null
    val visInnvilgelsesperiode = innvilgelsesperiode && avslagsgrunner == null

    val expected = """
        {
          "attesteringer": [
            ${attesteringer.joinToString(",") { """{"tekst": {"verdi": null, "erSladdet": false}, "utførtAv": "$saksbehandler", "tidspunkt": "2025-01-01T01:03:04.456789", "status": "SENDT_TIL_BESLUTNING"}, {"tekst": {"verdi": null, "erSladdet": false}, "utførtAv": "B12345", "tidspunkt": "2025-01-01T01:03:04.456789", "status": "GODKJENT"}""" }}
          ],
          "saksnummer": "$saksnummer",
          "utbetalingskontroll": ${utbetalingskontroll?.let { "\"$it\"" }},
          "iverksattTidspunkt": ${iverksattTidspunkt?.let { "\"$it\"" }},
          "vedtaksperiode": $vedtaksperiode,
          "type": "SØKNADSBEHANDLING",
          "utbetaling": ${utbetaling?.let { "\"$it\"" }},
          "manueltBehandlesGrunner": $manueltBehandlesGrunner,
          "saksopplysninger": {
            "oppslagstidspunkt": "2025-01-01T01:02:52.456789",
            "tiltaksdeltagelse": [
              {
                "gjennomforingsprosent": null,
                "eksternDeltagelseId": "$eksternDeltagelseId",
                "gjennomføringId": "$eksternTiltaksgjennomføringsId",
                "antallDagerPerUke": $antallDagerPerUke,
                "deltakelseStatus": "Deltar",
                "typeNavn": "$tiltakTypeNavn",
                "periode": {
                  "fraOgMed": "$periodeFraOgMed",
                  "tilOgMed": "$periodeTilOgMed"
                },
                "kilde": "Komet",
                "internDeltakelseId": "$internDeltakelseId",
                "deltakelseProsent": $deltakelseProsent,
                "kanInnvilges": true
              }
            ],
            "tiltaksdeltakelserSomFratarRett": [],
            "fødselsdato": ${ikkeSladdetTekst("2001-01-01")},
            "ytelser": [],
            "tiltakspengevedtakFraArena": [],
            "dagpenger": [],
            "dagpengesøknader": [],
            "periode": {
                "fraOgMed": "$periodeFraOgMed",
                "tilOgMed": "$periodeTilOgMed"
            }
          },
          "sakId": "$sakId",
          "id": "$behandlingId",
          "avbrutt": $avbrutt,
          "saksbehandler": "$saksbehandler",
          ${
        if (visBarnetillegg) {
            """
            "barnetillegg": {
                "begrunnelse": ${ikkeSladdetTekst(barnetilleggBegrunnelse)},
                "versjon": "${if (barnetilleggBarn == null) "V1" else "V2"}",
                "barn": $barnetilleggBarn,
                "perioder": [
                    {
                        "antallBarn": $antallBarn,
                        "periode": {
                            "fraOgMed": "$periodeFraOgMed",
                            "tilOgMed": "$periodeTilOgMed"
                        }
                    }
                ]
            },
            """.trimIndent()
        } else {
            ""
        }
    }
          "fritekstTilVedtaksbrev": ${ikkeSladdetTekst(fritekstTilVedtaksbrev)},
          "resultat": "$resultat",
          "beslutter": ${beslutter?.let { "\"$it\"" }},
          "begrunnelseVilkårsvurdering": ${ikkeSladdetTekst(begrunnelseVilkårsvurdering)},
          "klagebehandlingId": ${klagebehandlingId?.let { "\"$it\"" }},
          "tilbakekrevingId": ${tilbakekrevingId?.let { "\"$it\"" }},
          "kanInnvilges": $kanInnvilges,
          "ventestatus": ${ventestatus.let { "[${it.joinToString(",")}]" }},
          "venterTil": ${venterTil?.let { "\"$it\"" }},
          $avslagsgrunnerJson
          ${
        if (visInnvilgelsesperiode) {
            """"innvilgelsesperioder": {
            "tiltak": [
                {
                    "internDeltakelseId": "$internDeltakelseId",
                    "erReversertOpphør": false,
                    "perioder": [
                        {
                            "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"},
                            "ugyldigTiltaksdeltakelse": null
                        }
                    ]
                }
            ],
            "antallDagerPerMeldeperiode": [
                {
                    "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"},
                    "antallDagerPerMeldeperiode": $antallDagerPerMeldeperiode
                }
            ]
        },"""
        } else {
            ""
        }
    }
        "rammevedtakId": ${rammevedtakId?.let { "\"$it\"" }},
        "opprettet": "TIMESTAMP",
        "sistEndret": "$sistEndret",
        "automatiskSaksbehandlet": $automatiskSaksbehandlet,
        "søknad": {
        "avbrutt": $søknadHendelserJson,
            "svar": {
            "harSøktPåTiltak": { "svar": "JA" },
            "kvp": { "svar": "NEI", "periode": null },
            "gjenlevendepensjon": { "svar": "NEI", "periode": null },
            "harSøktOmBarnetillegg": { "svar": "NEI" },
            "sykepenger": { "svar": "NEI", "periode": null },
            "etterlønn": { "svar": "NEI" },
            "institusjon": { "svar": "NEI", "periode": null },
            "trygdOgPensjon": { "svar": "NEI", "periode": null },
            "intro": { "svar": "NEI", "periode": null },
            "supplerendeStønadAlder": { "svar": "NEI", "periode": null },
            "jobbsjansen": { "svar": "NEI", "periode": null },
            "alderspensjon": { "svar": "NEI", "fraOgMed": null },
            "supplerendeStønadFlyktning": { "svar": "NEI", "periode": null }
        },
            "tiltaksdeltakelseperiodeDetErSøktOm": {
            "fraOgMed": "$periodeFraOgMed",
            "tilOgMed": "$periodeTilOgMed"
        },
            "barnetillegg": [],
            "opprettet": "2023-01-01T00:00:00",
            "antallVedlegg": 0,
            "tiltak": {
            "fraOgMed": "$periodeFraOgMed",
            "tilOgMed": "$periodeTilOgMed",
            "typeNavn": "$søknadTiltakTypeNavn",
            "id": "$søknadTiltakId",
            "internDeltakelseId": "$søknadInternDeltakelseId"
        },
            "manueltSattTiltak": null,
            "søknadstype": "DIGITAL",
            "behandlingsarsak": null,
            "kanInnvilges": true,
            "mottatt": "2023-01-01T00:00:00",
            "id": "$søknadId",
            "journalpostId": "$journalpostId"
        },
        "status": "$status",
        "skalSendeVedtaksbrev": $skalSendeVedtaksbrev,
        "prioritering": ${prioriteringBegrunnelse.tilPrioriteringJson()},
        "skalJournalføreNotat": ${serialize(skalJournalføreNotat.tilDTO())},
        "beslutterEndringer": {"skalJournalføreNotat": null},
        "tiltakshistorikk": $tiltakshistorikk,
        "barnetilleggKandidater": $barnetilleggKandidater,
        "innvilgbarePerioder": [
          {
            "internDeltakelseId": "$internDeltakelseId",
            "periode": {"fraOgMed": "$periodeFraOgMed", "tilOgMed": "$periodeTilOgMed"}
          }
        ],
        "gyldigeKommandoer": ${gyldigeKommandoer.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }}${tidslinjeFørOgEtter.tilValgfrittJsonFelt()}
    }
    """
    val actual = this.utenTidslinjeFørOgEtterDersomIkkeForventet(tidslinjeFørOgEtter).utenAttesteringsIder()
    if (ignorerTidspunkt) {
        actual.shouldEqualJsonIgnoringTimestamps(expected)
    } else {
        actual.shouldEqualJson(expected)
    }
}

private fun String?.tilValgfrittJsonFelt(): String = this?.let { """, "tidslinjeFørOgEtter": $it""" } ?: ""

private fun String.utenTidslinjeFørOgEtterDersomIkkeForventet(tidslinjeFørOgEtter: String?): String {
    if (tidslinjeFørOgEtter != null) return this
    return JSONObject(this).apply { remove("tidslinjeFørOgEtter") }.toString()
}

private fun String.utenAttesteringsIder(): String {
    val json = JSONObject(this)
    val attesteringer = json.getJSONArray("attesteringer")
    for (i in 0 until attesteringer.length()) {
        attesteringer.getJSONObject(i).remove("id")
    }
    return json.toString()
}

private fun String?.tilPrioriteringJson(): String? =
    this?.let { "{\"begrunnelse\": {\"verdi\": \"$it\", \"erSladdet\": false}}" }

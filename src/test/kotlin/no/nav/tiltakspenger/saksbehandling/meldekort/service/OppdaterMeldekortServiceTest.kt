package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.NonEmptyList
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.toNonEmptyListOrNull
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt.AvbrytMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.KanIkkeOppdatereMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode.OppdatertDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.Status.IKKE_RETT_TIL_TILTAKSPENGER
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.nyOpprettetMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.oppdatertMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.meldekortbehandlingOpprettet
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilOppdaterMeldekortKommando
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilSendMeldekortTilBeslutterKommando
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import org.junit.jupiter.api.Test
import java.time.LocalDate

class OppdaterMeldekortServiceTest {

    @Test
    fun `En meldeperiode kan ikke være 1 dag`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet()
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val dager = OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                    dager = nonEmptyListOf(
                        OppdatertDag(
                            dag = ikkeUtfyltMeldekort.fraOgMed!!,
                            status = IKKE_RETT_TIL_TILTAKSPENGER,
                        ),
                    ),
                    kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                )
                shouldThrow<IllegalArgumentException> {
                    tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        OppdaterMeldekortbehandlingKommando(
                            sakId = sak.id,
                            meldekortId = ikkeUtfyltMeldekort.id,
                            saksbehandler = ObjectMother.saksbehandler(),
                            correlationId = correlationId,
                            meldeperioder = nonEmptyListOf(dager),
                            begrunnelse = null,
                            fritekstTilVedtaksbrev = null,
                            skalJournalføreVedtaksbrev = true,
                            skalDistribuereVedtaksbrev = false,
                            skalJournalføreNotat = false,
                            prioritering = null,
                            sistEndret = null,
                        ),
                        clock,
                    )
                }.message shouldBe "Et meldekort må være 14 dager, men var 1"
            }
        }
    }

    @Test
    fun `innsendingsperioden kan ikke være før meldeperioden`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet(
                    innvilgelsesperiode = Periode(3.januar(2023), 31.januar(2023)),
                )
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val førsteDag = ikkeUtfyltMeldekort.fraOgMed!!.minusDays(1)
                val dager = OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                    dager = dager(
                        førsteDag,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        IKKE_TILTAKSDAG,
                    ),
                    kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                )
                shouldThrow<IllegalArgumentException> {
                    tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        OppdaterMeldekortbehandlingKommando(
                            sakId = sak.id,
                            meldekortId = ikkeUtfyltMeldekort.id,
                            saksbehandler = ObjectMother.saksbehandler(),
                            correlationId = correlationId,
                            meldeperioder = nonEmptyListOf(dager),
                            begrunnelse = null,
                            fritekstTilVedtaksbrev = null,
                            skalJournalføreVedtaksbrev = true,
                            skalDistribuereVedtaksbrev = false,
                            skalJournalføreNotat = false,
                            prioritering = null,
                            sistEndret = null,
                        ),
                        clock,
                    )
                }.message shouldBe "Meldekortet må starte på en mandag"
            }
        }
    }

    @Test
    fun `innsendingsperioden kan ikke være etter meldeperioden`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet(
                    innvilgelsesperiode = Periode(3.januar(2023), 31.januar(2023)),
                )
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val førsteDag = ikkeUtfyltMeldekort.fraOgMed!!
                val dager = OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                    dager = dager(
                        førsteDag,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                    ),
                    kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                )
                shouldThrow<IllegalArgumentException> {
                    tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        OppdaterMeldekortbehandlingKommando(
                            sakId = sak.id,
                            meldekortId = ikkeUtfyltMeldekort.id,
                            saksbehandler = ObjectMother.saksbehandler(),
                            correlationId = correlationId,
                            meldeperioder = nonEmptyListOf(dager),
                            begrunnelse = null,
                            fritekstTilVedtaksbrev = null,
                            skalJournalføreVedtaksbrev = true,
                            skalDistribuereVedtaksbrev = false,
                            skalJournalføreNotat = false,
                            prioritering = null,
                            sistEndret = null,
                        ),
                        clock,
                    )
                }.message shouldBe "Et meldekort må være 14 dager, men var 15"
            }
        }
    }

    @Test
    fun `Kan ikke sende IKKE_RETT_TIL_TILTAKSPENGER på en innvilget dag`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet(
                    innvilgelsesperiode = Periode(3.januar(2023), 31.januar(2023)),
                )
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val førsteDag = ikkeUtfyltMeldekort.fraOgMed!!
                val dager = OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                    dager = dager(
                        førsteDag,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                        IKKE_RETT_TIL_TILTAKSPENGER,
                    ),
                    kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                )
                shouldThrow<IllegalArgumentException> {
                    tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        OppdaterMeldekortbehandlingKommando(
                            sakId = sak.id,
                            meldekortId = ikkeUtfyltMeldekort.id,
                            saksbehandler = ObjectMother.saksbehandler(),
                            correlationId = correlationId,
                            meldeperioder = nonEmptyListOf(dager),
                            begrunnelse = null,
                            fritekstTilVedtaksbrev = null,
                            skalJournalføreVedtaksbrev = true,
                            skalDistribuereVedtaksbrev = false,
                            skalJournalføreNotat = false,
                            prioritering = null,
                            sistEndret = null,
                        ),
                        clock,
                    )
                }.message shouldContain "Kan ikke endre dag til IKKE_RETT_TIL_TILTAKSPENGER"
            }
        }
    }

    @Test
    fun `Må sende IKKE_RETT_TIL_TILTAKSPENGER på en ikke-innvilget dag`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet(
                    innvilgelsesperiode = Periode(3.januar(2023), 31.januar(2023)),
                )
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val førsteDag = ikkeUtfyltMeldekort.fraOgMed!!
                val dager = OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                    dager = dager(
                        førsteDag,
                        // Denne linjen skal gi oss feil
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        DELTATT_UTEN_LØNN_I_TILTAKET,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                        IKKE_TILTAKSDAG,
                    ),
                    kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                )
                shouldThrow<IllegalArgumentException> {
                    tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        OppdaterMeldekortbehandlingKommando(
                            sakId = sak.id,
                            meldekortId = ikkeUtfyltMeldekort.id,
                            saksbehandler = ObjectMother.saksbehandler(),
                            correlationId = correlationId,
                            meldeperioder = nonEmptyListOf(dager),
                            begrunnelse = null,
                            fritekstTilVedtaksbrev = null,
                            skalJournalføreVedtaksbrev = true,
                            skalDistribuereVedtaksbrev = false,
                            skalJournalføreNotat = false,
                            prioritering = null,
                            sistEndret = null,
                        ),
                        clock,
                    )
                }.message.shouldContain("Kan ikke endre dag fra IKKE_RETT_TIL_TILTAKSPENGER.")
            }
        }
    }

    @Test
    fun `IKKE_RETT_TIL_TILTAKSPENGER matcher 1 - 1`() {
        val clock = TikkendeKlokke()
        val correlationId = CorrelationId.generate()
        runTest {
            withTestApplicationContext { tac ->
                val sak = tac.meldekortbehandlingOpprettet(
                    innvilgelsesperiode = Periode(3.januar(2023), 31.januar(2023)),
                )
                val ikkeUtfyltMeldekort = sak.meldekortbehandlinger.meldekortbehandlingerUnderBehandling.single()
                val førsteDag = ikkeUtfyltMeldekort.fraOgMed!!
                tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                    OppdaterMeldekortbehandlingKommando(
                        sakId = sak.id,
                        meldekortId = ikkeUtfyltMeldekort.id,
                        saksbehandler = ObjectMother.saksbehandler(),
                        correlationId = correlationId,
                        meldeperioder = nonEmptyListOf(
                            OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode(
                                dager = dager(
                                    førsteDag,
                                    IKKE_RETT_TIL_TILTAKSPENGER,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    IKKE_TILTAKSDAG,
                                    IKKE_TILTAKSDAG,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    DELTATT_UTEN_LØNN_I_TILTAKET,
                                    IKKE_TILTAKSDAG,
                                    IKKE_TILTAKSDAG,
                                ),
                                kjedeId = ikkeUtfyltMeldekort.meldeperioder!!.first().kjedeId,
                            ),
                        ),
                        begrunnelse = null,
                        fritekstTilVedtaksbrev = null,
                        skalJournalføreVedtaksbrev = true,
                        skalDistribuereVedtaksbrev = false,
                        skalJournalføreNotat = false,
                        prioritering = null,
                        sistEndret = null,
                    ),
                    clock,
                ).getOrFail()
            }
        }
    }

    @Test
    fun `Kan ikke oppdatere en behandling med en kjede som har en annen åpen behandling`() {
        val clock = TikkendeKlokke()
        runTest {
            withTestApplicationContext { tac ->
                val (sak) = iverksettSøknadsbehandling(
                    tac = tac,
                    innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
                        Periode(6.januar(2025), 2.februar(2025)),
                    ),
                )

                val (_, behandlingPåFørsteKjede) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                )
                val (_, behandlingPåAndreKjede) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder[1].kjedeId,
                )

                val førsteKjedeId = behandlingPåFørsteKjede.kjedeIder.single()

                tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                    kommando = ObjectMother.oppdaterMeldekortKommando(
                        sakId = sak.id,
                        meldekortId = behandlingPåAndreKjede.id,
                        saksbehandler = ObjectMother.saksbehandler(),
                        meldeperioder = behandlingPåFørsteKjede
                            .tilOppdaterMeldekortKommando(ObjectMother.saksbehandler())
                            .meldeperioder,
                    ),
                    clock = clock,
                ) shouldBe KanIkkeOppdatereMeldekortbehandling.KjedeErUnderBehandling(setOf(førsteKjedeId)).left()
            }
        }
    }

    @Test
    fun `Kan ikke utvide en behandling med en kjede som en annen behandling tar under simuleringen`() {
        val clock = TikkendeKlokke(fixedClockAt(3.mars(2025)))
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val (sak) = iverksettSøknadsbehandling(
                    tac = tac,
                    innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
                        Periode(6.januar(2025), 2.februar(2025)),
                    ),
                )
                val førsteKjedeId = sak.meldeperiodeKjeder.first().kjedeId

                // En behandling av første kjede gir utfylte dager å utvide med, og avbrytes så kjeden blir ledig.
                val (_, avbrutt) = tac.nyOpprettetMeldekortbehandling(sakId = sak.id, kjedeId = førsteKjedeId)
                tac.meldekortContext.avbrytMeldekortbehandlingService.avbryt(
                    AvbrytMeldekortbehandlingKommando(
                        sakId = sak.id,
                        meldekortId = avbrutt.id,
                        begrunnelse = "Behandles ikke".toNonBlankString(),
                        markerMeldekortSomBehandlet = true,
                        saksbehandler = ObjectMother.saksbehandler(),
                        correlationId = CorrelationId.generate(),
                    ),
                ).getOrFail()

                val (_, behandlingPåAndreKjede) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder[1].kjedeId,
                )

                // En annen saksbehandler tar første kjede mens utvidelsen simuleres.
                tac.utbetalingFakeKlient.underSimulering = {
                    tac.nyOpprettetMeldekortbehandling(sakId = sak.id, kjedeId = førsteKjedeId)
                }

                val saksbehandler = ObjectMother.saksbehandler()
                tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                    kommando = ObjectMother.oppdaterMeldekortKommando(
                        sakId = sak.id,
                        meldekortId = behandlingPåAndreKjede.id,
                        saksbehandler = saksbehandler,
                        meldeperioder = avbrutt.tilOppdaterMeldekortKommando(saksbehandler).meldeperioder +
                            behandlingPåAndreKjede.tilOppdaterMeldekortKommando(saksbehandler).meldeperioder,
                    ),
                    clock = clock,
                ) shouldBe KanIkkeOppdatereMeldekortbehandling.KjedeBleTattSamtidig(setOf(førsteKjedeId)).left()

                tac.meldekortContext.meldekortbehandlingRepo.hent(behandlingPåAndreKjede.id)!!
                    .kjedeIder shouldBe behandlingPåAndreKjede.kjedeIder
            }
        }
    }

    /**
     * Saksbehandler kan for eksempel lagre den samme behandlingen fra en annen fane mens oppdateringen simuleres.
     * Den siste oppdateringen bygger da på en utdatert behandling og skal ikke overskrive den første.
     */
    @Test
    fun `Kan ikke lagre en oppdatering når behandlingen endres under simuleringen`() {
        val clock = TikkendeKlokke(fixedClockAt(3.mars(2025)))
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val (sak) = iverksettSøknadsbehandling(
                    tac = tac,
                    innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
                        Periode(6.januar(2025), 2.februar(2025)),
                    ),
                )
                val saksbehandler = ObjectMother.saksbehandler()
                val (_, behandling) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    saksbehandler = saksbehandler,
                )

                lateinit var lagretFraAnnenFane: MeldekortUnderBehandling
                tac.utbetalingFakeKlient.underSimulering = {
                    lagretFraAnnenFane = tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                        kommando = behandling.tilOppdaterMeldekortKommando(saksbehandler),
                        clock = clock,
                    ).getOrFail().second
                }

                tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                    kommando = behandling.tilOppdaterMeldekortKommando(saksbehandler),
                    clock = clock,
                ) shouldBe KanIkkeOppdatereMeldekortbehandling.BehandlingenErEndretSamtidig.left()

                tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id) shouldBe lagretFraAnnenFane
            }
        }
    }

    /**
     * Saksbehandler sender behandlingen til beslutning fra en annen fane, og lagrer så fra fanen med den gamle behandlingen.
     * Behandlingen er ikke lenger under behandling, men det skal gi samme svar som andre samtidige endringer.
     */
    @Test
    fun `Kan ikke lagre en oppdatering når behandlingen er sendt til beslutning fra en annen fane`() {
        val clock = TikkendeKlokke(fixedClockAt(3.mars(2025)))
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val (sak) = iverksettSøknadsbehandling(
                    tac = tac,
                    innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
                        Periode(6.januar(2025), 2.februar(2025)),
                    ),
                )
                val saksbehandler = ObjectMother.saksbehandler()
                val (_, behandling) = tac.oppdatertMeldekortbehandling(
                    sakId = sak.id,
                    saksbehandler = saksbehandler,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                )
                val (_, sendtTilBeslutning) = tac.meldekortContext.sendMeldekortbehandlingTilBeslutterService.sendMeldekortTilBeslutter(
                    behandling.tilSendMeldekortTilBeslutterKommando(saksbehandler),
                    clock,
                ).getOrFail()

                tac.meldekortContext.oppdaterMeldekortbehandlingService.oppdaterMeldekort(
                    kommando = ObjectMother.oppdaterMeldekortKommando(
                        sakId = sak.id,
                        meldekortId = behandling.id,
                        saksbehandler = saksbehandler,
                        meldeperioder = behandling.tilOppdaterMeldekortKommando(saksbehandler).meldeperioder,
                        sistEndret = behandling.sistEndret,
                    ),
                    clock = clock,
                ) shouldBe KanIkkeOppdatereMeldekortbehandling.BehandlingenErEndretSamtidig.left()

                tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id) shouldBe sendtTilBeslutning
            }
        }
    }

    private fun dager(
        førsteDag: LocalDate,
        vararg statuser: OppdaterMeldekortbehandlingKommando.Status,
    ): NonEmptyList<OppdatertDag> {
        return dager(førsteDag, statuser.toList())
    }

    private fun dager(
        førsteDag: LocalDate,
        statuser: List<OppdaterMeldekortbehandlingKommando.Status>,
    ): NonEmptyList<OppdatertDag> {
        return statuser.mapIndexed { index, status ->
            OppdatertDag(
                dag = førsteDag.plusDays(index.toLong()),
                status = status,
            )
        }.toNonEmptyListOrNull()!!
    }
}

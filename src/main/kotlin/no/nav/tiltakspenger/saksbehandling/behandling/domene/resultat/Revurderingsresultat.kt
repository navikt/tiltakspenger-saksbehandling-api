package no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat

import arrow.core.Either
import arrow.core.NonEmptySet
import arrow.core.right
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.BarnSomFyller16
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengerRammevedtak
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.barnSomFyller16
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KunneIkkeOppdatereSaksopplysninger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak

sealed interface Revurderingsresultat : Rammebehandlingsresultat {

    override fun oppdaterSaksopplysninger(oppdaterteSaksopplysninger: Saksopplysninger): Either<KunneIkkeOppdatereSaksopplysninger, Revurderingsresultat>

    /**
     * Når man oppretter en revurdering til stans, lagres det før saksbehandler tar stilling til disse feltene.
     * Alle bør være satt når behandlingen er til beslutning.
     *
     * [vedtaksperiode] og [stansperiode] vil være 1-1 ved denne revurderingstypen. [innvilgelsesperioder] vil alltid være null.
     *
     * @param harValgtStansFraFørsteDagSomGirRett Dersom saksbehandler har valgt at det skal stanses fra første dag som gir rett.
     * Vil være null når man oppretter stansen.
     */
    data class Stans(
        val valgtHjemmel: NonEmptySet<HjemmelForStans>?,
        val harValgtStansFraFørsteDagSomGirRett: Boolean?,
        val stansperiode: Periode?,
        override val omgjørRammevedtak: OmgjørRammevedtak,
    ) : Revurderingsresultat {

        override val vedtaksperiode = stansperiode
        override val innvilgelsesperioder = null
        override val barnetillegg = null
        override val valgteTiltaksdeltakelser = null
        override val antallDagerPerMeldeperiode = null

        /**
         * True dersom [valgtHjemmel] ikke er tom og [stansperiode] ikke er null.
         * Bruker ikke saksopplysninger her, da vi må kunne stanse selv om det ikke er noen tiltaksdeltakelser.
         */
        override fun erFerdigutfylt(saksopplysninger: Saksopplysninger): Boolean {
            return !valgtHjemmel.isNullOrEmpty() && stansperiode != null
        }

        /** En stans er ikke avhengig av saksopplysningene */
        override fun oppdaterSaksopplysninger(oppdaterteSaksopplysninger: Saksopplysninger): Either<KunneIkkeOppdatereSaksopplysninger, Stans> =
            this.right()

        companion object {
            val empty: Stans = Stans(
                valgtHjemmel = null,
                harValgtStansFraFørsteDagSomGirRett = null,
                stansperiode = null,
                omgjørRammevedtak = OmgjørRammevedtak.empty,
            )
        }
    }

    /**
     * Når man oppretter en revurdering og velger innvilgelse, har man ikke tatt stilling til disse feltene ennå.
     * Alle bør være satt når behandlingen er til beslutning.
     *
     * Vedtaksperioden og innvilgelsesperioden vil være 1-1 ved denne revurderingstypen.
     */
    data class Innvilgelse(
        override val innvilgelsesperioder: Innvilgelsesperioder?,
        override val barnetillegg: Barnetillegg?,
        override val omgjørRammevedtak: OmgjørRammevedtak,
    ) : Rammebehandlingsresultat.Innvilgelse,
        Revurderingsresultat {
        override val vedtaksperiode = innvilgelsesperioder?.totalPeriode
        override val valgteTiltaksdeltakelser = innvilgelsesperioder?.valgteTiltaksdeltagelser
        override val antallDagerPerMeldeperiode = innvilgelsesperioder?.antallDagerPerMeldeperiode

        init {
            require(innvilgelsesperioder?.harReversertOpphør != true) { "Reversert opphør kan bare innvilges ved omgjøring" }
        }

        /**
         * Innvilgelsen nullstilles ikke dersom tiltaksdeltakelsene er endret.
         * Se [Innvilgelsesperioder.medOppdaterteTiltaksdeltakelser].
         */
        override fun oppdaterSaksopplysninger(oppdaterteSaksopplysninger: Saksopplysninger): Either<KunneIkkeOppdatereSaksopplysninger, Innvilgelse> {
            return this.copy(
                innvilgelsesperioder = innvilgelsesperioder?.medOppdaterteTiltaksdeltakelser(oppdaterteSaksopplysninger.tiltaksdeltakelser),
            ).right()
        }

        companion object {
            val empty = Innvilgelse(
                barnetillegg = null,
                innvilgelsesperioder = null,
                omgjørRammevedtak = OmgjørRammevedtak.empty,
            )
        }
    }

    /**
     * Forlenger et gjeldende, innvilget rammevedtak.
     * Saksbehandler velger periodene for hver tiltaksdeltakelse og antall dager per meldeperiode, og kan eventuelt endre barnetillegget.
     *
     * Vedtaksperioden og innvilgelsesperioden vil være 1-1.
     * Hver tiltaksdeltakelse kan forlenges fra dagen etter at den sist var innvilget i vedtaket, så forlengelsen kan starte før [ForlengerRammevedtak.forlengesFraOgMed].
     * Da omgjør den slutten av vedtaket som forlenges, og ingen andre vedtak.
     * Når man oppretter forlengelsen, har man ikke tatt stilling til periodene ennå, og [innvilgelsesperioder] og [barnetillegg] er null.
     *
     * @param harEndretBarnetillegg Om saksbehandler har valgt barnetillegget selv.
     * Er det false, er barnetillegget utledet fra vedtaket som forlenges, og utledes på nytt ved neste oppdatering.
     * @param kanIkkeUtledeBarnetillegg Om barnetillegget ikke kunne utledes fra vedtaket som forlenges ved siste oppdatering.
     * Da er antall barn i vedtaket videreført uendret, og saksbehandler må vurdere barnetillegget selv, så [harEndretBarnetillegg] er alltid true.
     * @param omgjørRammevedtak Delen av vedtaket som forlenges, som forlengelsen overlapper.
     * Er tom når forlengelsen starter dagen etter vedtaket.
     */
    data class Forlengelse(
        val forlenger: ForlengerRammevedtak,
        override val innvilgelsesperioder: Innvilgelsesperioder?,
        override val barnetillegg: Barnetillegg?,
        val harEndretBarnetillegg: Boolean,
        val kanIkkeUtledeBarnetillegg: Boolean,
        override val omgjørRammevedtak: OmgjørRammevedtak,
    ) : Rammebehandlingsresultat.Innvilgelse,
        Revurderingsresultat {
        override val vedtaksperiode = innvilgelsesperioder?.totalPeriode
        override val valgteTiltaksdeltakelser = innvilgelsesperioder?.valgteTiltaksdeltagelser
        override val antallDagerPerMeldeperiode = innvilgelsesperioder?.antallDagerPerMeldeperiode

        init {
            if (innvilgelsesperioder != null) {
                require(!innvilgelsesperioder.harReversertOpphør) { "Reversert opphør kan bare innvilges ved omgjøring" }
                require(innvilgelsesperioder.fraOgMed <= forlenger.forlengesFraOgMed) {
                    "Forlengelsen må starte senest ${forlenger.forlengesFraOgMed}, men starter ${innvilgelsesperioder.fraOgMed}"
                }
            } else {
                require(omgjørRammevedtak.isEmpty()) { "Forlengelsen kan ikke omgjøre vedtak før den har innvilgelsesperioder" }
            }
            require(omgjørRammevedtak.rammevedtakIDer.all { it == forlenger.rammevedtakId }) {
                "Forlengelsen kan bare omgjøre vedtaket den forlenger, ${forlenger.rammevedtakId}, men omgjør ${omgjørRammevedtak.rammevedtakIDer}"
            }
            if (harEndretBarnetillegg) {
                require(barnetillegg != null) { "Forlengelsen har valgt barnetillegg, men mangler barnetillegg" }
            }
            if (kanIkkeUtledeBarnetillegg) {
                require(harEndretBarnetillegg) { "Barnetillegget kan ikke utledes, så saksbehandler må ha valgt det" }
            }
        }

        /**
         * Barn som fyller 16 år i forlengelsen av [forlengetVedtak], til bruk i vedtaksbrevet.
         * Er null når saksbehandler har endret barnetillegget, eller forlengelsen ikke har fått en periode ennå.
         */
        fun barnSomFyller16(forlengetVedtak: Rammevedtak): BarnSomFyller16? = when {
            harEndretBarnetillegg -> null
            else -> barnetilleggsperioder?.let { forlenger.barnSomFyller16(forlengetVedtak, it) }
        }

        /**
         * Forlengelsen nullstilles ikke dersom tiltaksdeltakelsene er endret.
         * Se [Innvilgelsesperioder.medOppdaterteTiltaksdeltakelser].
         */
        override fun oppdaterSaksopplysninger(oppdaterteSaksopplysninger: Saksopplysninger): Either<KunneIkkeOppdatereSaksopplysninger, Forlengelse> {
            return this.copy(
                innvilgelsesperioder = innvilgelsesperioder?.medOppdaterteTiltaksdeltakelser(oppdaterteSaksopplysninger.tiltaksdeltakelser),
            ).right()
        }

        companion object {
            fun opprett(forlenger: ForlengerRammevedtak) = Forlengelse(
                forlenger = forlenger,
                innvilgelsesperioder = null,
                barnetillegg = null,
                harEndretBarnetillegg = false,
                kanIkkeUtledeBarnetillegg = false,
                omgjørRammevedtak = OmgjørRammevedtak.empty,
            )
        }
    }

    /**
     * En revurdering opprettet av systemet uten at det kunne utlede hvilken type revurdering endringen krever.
     * Saksbehandler må konvertere den til en annen type før den kan behandles, eller avbryte den.
     * Kan derfor aldri lagres med et utfylt resultat, sendes til beslutning eller vedtas.
     */
    data object Ubestemt : Revurderingsresultat, Rammebehandlingsresultat.IkkeValgt {
        override val vedtaksperiode = null
        override val innvilgelsesperioder = null
        override val barnetillegg = null
        override val valgteTiltaksdeltakelser = null
        override val antallDagerPerMeldeperiode = null
        override val omgjørRammevedtak = OmgjørRammevedtak.empty

        override fun erFerdigutfylt(saksopplysninger: Saksopplysninger): Boolean = false

        override fun oppdaterSaksopplysninger(oppdaterteSaksopplysninger: Saksopplysninger): Either<KunneIkkeOppdatereSaksopplysninger, Ubestemt> =
            this.right()

        override fun vedtakError(): Nothing {
            throw IllegalStateException("En ubestemt revurdering kan ikke vedtas")
        }
    }
}

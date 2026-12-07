package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http

import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Arenastatus
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Kildestatus
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Kometstatus
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TeamTiltakstatus
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelser
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakshistorikk
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.felles.lukketEllerÅpenPeriode
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Avbrutt
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Deltar
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Feilregistrert
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Fullført
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.HarSluttet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.IkkeAktuell
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.PåbegyntRegistrering
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.SøktInn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Venteliste
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.VenterPåOppstart
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus.Vurderes
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseMedArrangørnavn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseSomFratarRett
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.Tiltakskilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltaksdeltakelseRelevant
import java.time.Clock
import java.time.LocalDate

/**
 * Filtrerer til deltakelser som kan gi rett til tiltakspenger, pluss deltakelser som fratar rett.
 * Deltakelser det er søkt tiltakspenger for skal ikke filtreres bort.
 *
 * Utvalgs- og statusreglene for tiltakstyper som gir rett ([Tiltaksdeltakelser.girRett]) viderefører semantikken fra den tidligere integrasjonen:
 * kun deltakelser som er søkt for, har datoer, eller venter på oppstart.
 * Deltakelser som fratar rett ([Tiltaksdeltakelser.fratarRett]), i første omgang lønnstilskudd, skal vises til saksbehandler.
 * De tas med uavhengig av datoer, siden det er saksbehandler som må vurdere tvilstilfellene.
 * Tiltakstyper som verken gir eller fratar rett ([Tiltaksdeltakelse.GirIkkeRett]) utelates.
 * Resultatet inneholder derfor kun [Tiltaksdeltakelse.GirRett] og [Tiltaksdeltakelse.FratarRett] med kjent kildestatus, og [tiltakDeltakerstatus] kan tolkes for alle.
 *
 * Et bevisst avvik fra tidligere oppførsel: en tiltakskode vi ikke kjenner felte før hele oppslaget ([IllegalStateException] i mappingen).
 * Nå blir slike rader [Tiltaksdeltakelse.UkjentTiltakstype] i libs-domenet og utelates — de varsles av klienten i stedet for å krasje.
 * Det samme gjelder rader med ukjent kildestatus: de kan ikke tolkes til [TiltakDeltakerstatus] og utelates fra uttrekket.
 */
fun Tiltakshistorikk.tilRelevanteTiltaksdeltakelser(
    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
    clock: Clock,
): Tiltaksdeltakelser {
    val søktFor = tiltaksdeltakelserDetErSøktTiltakspengerFor.eksterneIder.toSet()
    return Tiltaksdeltakelser(
        deltakelser.deltakelser.filter { it.erIUttrekket(søktFor, clock) },
    )
}

/**
 * Slår opp nå-tilstanden for én deltakelse på ekstern id, uten mapping eller utvalgsregler.
 * Brukes når en endring på deltakeren skal trigge et ferskt oppslag mot kilden — tolkningen gjøres av kalleren med [tilTiltaksdeltakelseRelevant].
 * Gir null dersom deltakelsen ikke finnes i historikken.
 */
fun Tiltakshistorikk.finnDeltakelse(eksternDeltakerId: String): Tiltaksdeltakelse? {
    return deltakelser.deltakelser.find { it.id.verdi == eksternDeltakerId }
}

/**
 * Nå-tilstanden dersom den kan tolkes av oss.
 * Det gjelder deltakelser som gir rett, og deltakelser som fratar retten til tiltakspenger.
 * Gir null for andre deltakelser, eller deltakelser med ukjent kildestatus — disse kan ikke tolkes (varsles av klienten).
 * Statusen tolkes her, slik at et kontraktsbrudd (Komet `KLADD`) feiler høylytt allerede ved oppslaget.
 */
fun Tiltaksdeltakelse.tilTiltaksdeltakelseRelevant(clock: Clock): TiltaksdeltakelseRelevant? {
    val nåtilstand = when (this) {
        is Tiltaksdeltakelse.GirRett -> TiltaksdeltakelseRelevant.GirRett(this)

        is Tiltaksdeltakelse.FratarRett -> TiltaksdeltakelseRelevant.FratarRett(this)

        is Tiltaksdeltakelse.GirIkkeRett,
        is Tiltaksdeltakelse.UkjentTiltakstype,
        is Tiltaksdeltakelse.Ugyldig,
        -> return null
    }
    kildestatus.tilTiltakDeltakerstatus(fraOgMed, clock) ?: return null
    return nåtilstand
}

/**
 * Kildens status tolket til vår egen statusmodell.
 * Kaster dersom kildestatusen er ukjent; uttrekkene ([tilRelevanteTiltaksdeltakelser] og [tilTiltaksdeltakelseRelevant]) slipper aldri slike gjennom.
 */
fun Tiltaksdeltakelse.tiltakDeltakerstatus(clock: Clock): TiltakDeltakerstatus =
    checkNotNull(kildestatus.tilTiltakDeltakerstatus(fraOgMed, clock)) {
        "Kan ikke tolke ukjent kildestatus ${kildestatus.kodeIKontrakten} fra ${kildestatus.kilde} for deltakelse ${id.verdi}"
    }

fun Tiltaksdeltakelse.GirRett.tilTiltaksdeltakelseIntern(
    internDeltakelseId: TiltaksdeltakerId,
    clock: Clock,
): TiltaksdeltakelseIntern =
    TiltaksdeltakelseIntern(
        eksternDeltakelseId = id.verdi,
        gjennomføringId = gjennomføringId?.verdi,
        typeNavn = tiltakstypenavn,
        tiltakstype = tiltakstype,
        rettPåTiltakspenger = true,
        periode = periode,
        deltakelseStatus = tiltakDeltakerstatus(clock),
        deltakelseProsent = omfang.deltakelsesprosent,
        antallDagerPerUke = omfang.dagerPerUke,
        kilde = kildestatus.kilde.tilLokalKilde(),
        deltidsprosentGjennomforing = omfang.deltidsprosentPåGjennomføring?.toDouble(),
        internDeltakelseId = internDeltakelseId,
    )

fun Tiltaksdeltakelse.FratarRett.tilTiltaksdeltakelseSomFratarRett(clock: Clock): TiltaksdeltakelseSomFratarRett =
    TiltaksdeltakelseSomFratarRett(
        eksternDeltakelseId = id.verdi,
        typeNavn = tiltakstypenavn,
        tiltakskodeFraKilden = tiltakskodeFraKilden,
        periode = periode,
        deltakelseStatus = tiltakDeltakerstatus(clock),
        deltakelseProsent = omfang.deltakelsesprosent,
        antallDagerPerUke = omfang.dagerPerUke,
        kilde = kildestatus.kilde.tilLokalKilde(),
    )

/**
 * Samme utvalg som [tilRelevanteTiltaksdeltakelser], men med visningsnavn i stedet for full saksopplysning.
 * Deltakelser som fratar rett er med, men har ingen [TiltaksdeltakelseMedArrangørnavn.tiltakstype], siden de ikke kan velges.
 * Visningsnavnet faller tilbake på tiltakstypenavnet når det ikke finnes noen tittel å vise.
 */
fun Tiltakshistorikk.tilTiltaksdeltakelserMedArrangørnavn(
    harAdressebeskyttelse: Boolean,
    clock: Clock,
): List<TiltaksdeltakelseMedArrangørnavn> {
    return deltakelser.deltakelser.mapNotNull { deltakelse ->
        if (!deltakelse.erIUttrekket(emptySet(), clock)) return@mapNotNull null
        TiltaksdeltakelseMedArrangørnavn(
            eksternDeltakelseId = deltakelse.id.verdi,
            typeNavn = deltakelse.tiltakstypenavn,
            tiltakstype = (deltakelse as? Tiltaksdeltakelse.GirRett)?.tiltakstype,
            tiltakskodeFraKilden = deltakelse.tiltakskodeFraKilden,
            periode = lukketEllerÅpenPeriode(deltakelse.fraOgMed, deltakelse.tilOgMed),
            visningsnavn = deltakelse.synligTittel(harAdressebeskyttelse) ?: deltakelse.tiltakstypenavn,
            status = deltakelse.tiltakDeltakerstatus(clock),
        )
    }
}

/**
 * Hele tiltaksnavnet fra kilden ([Tiltaksdeltakelse.tittel]), typisk på formen "Tiltakstype hos Arrangør".
 * Tittelen inneholder arrangøren, og er derfor stedsinformasjon — ved adressebeskyttelse tas den ikke med.
 * Den lagres ikke, men slås opp i kilden ved behov.
 */
fun Tiltaksdeltakelse.synligTittel(harAdressebeskyttelse: Boolean): String? =
    if (harAdressebeskyttelse) null else tittel?.verdi

/**
 * Navnet på gjennomføringen fra kilden ([Tiltaksdeltakelse.gjennomføringsnavn]), fritekst som kan peke ut hvor personen deltar.
 * Ved adressebeskyttelse tas det derfor ikke med, på samme måte som tittelen.
 * Det lagres ikke, men slås opp i kilden ved behov.
 */
fun Tiltaksdeltakelse.synligGjennomføringsnavn(harAdressebeskyttelse: Boolean): String? =
    if (harAdressebeskyttelse) null else gjennomføringsnavn?.verdi

/**
 * Felles utvalgsregel for uttrekkene.
 * Deltakelser med ukjent kildestatus kan ikke tolkes og er aldri med.
 * Tiltakstyper som gir rett følger [erRelevant], de som fratar rett er alltid med, og alt annet utelates.
 */
private fun Tiltaksdeltakelse.erIUttrekket(
    søktFor: Set<String>,
    clock: Clock,
): Boolean {
    val status = kildestatus.tilTiltakDeltakerstatus(fraOgMed, clock) ?: return false
    return when (this) {
        is Tiltaksdeltakelse.GirRett -> erRelevant(this, status, søktFor)
        is Tiltaksdeltakelse.FratarRett -> true
        is Tiltaksdeltakelse.GirIkkeRett -> false
        is Tiltaksdeltakelse.UkjentTiltakstype -> false
        is Tiltaksdeltakelse.Ugyldig -> false
    }
}

/**
 * Deltakelser det er søkt for skal alltid være med.
 * Ellers kreves minst én dato, eller statusen [VenterPåOppstart] — den eneste statusen der datoer kan mangle og som kan være relevant ift tiltakspenger.
 */
private fun erRelevant(
    deltakelse: Tiltaksdeltakelse.GirRett,
    status: TiltakDeltakerstatus,
    søktFor: Set<String>,
): Boolean {
    if (deltakelse.id.verdi in søktFor) return true
    if (deltakelse.fraOgMed != null || deltakelse.tilOgMed != null) return true
    return status == VenterPåOppstart
}

/**
 * Kildens status oversatt til vår egen statusmodell.
 * Returnerer `null` for [Kildestatus.Ukjent] — en status vi ikke kjenner kan ikke tolkes, og deltakelsen utelates fra uttrekket (varsles av klienten).
 *
 * Tabellen viderefører den tidligere statusmappingen én til én, inkludert Arena `IKKE_MOTT` → [Avbrutt].
 * Det er et bevisst avvik fra libs sin egen [no.nav.tiltakspenger.libs.tiltaksdeltakelse.Deltakerstatus], der fag har avklart at «ikke møtt» ikke er deltakelse — den overstyringen er et eget løft, og skal ikke gjøres i denne mappingen.
 */
fun Kildestatus.tilTiltakDeltakerstatus(
    fraOgMed: LocalDate?,
    clock: Clock,
): TiltakDeltakerstatus? =
    when (this) {
        is Arenastatus.Kjent -> type.tilTiltakDeltakerstatus(fraOgMed, clock)
        is Kometstatus.Kjent -> type.tilTiltakDeltakerstatus()
        is TeamTiltakstatus.Kjent -> type.tilTiltakDeltakerstatus()
        is Kildestatus.Ukjent -> null
    }

private fun Arenastatus.Type.tilTiltakDeltakerstatus(
    fraOgMed: LocalDate?,
    clock: Clock,
): TiltakDeltakerstatus {
    // Arena skiller ikke mellom «tildelt plass» og «deltar»; startdatoen er det eneste skillet vi har.
    val startdatoErFremITid = fraOgMed == null || fraOgMed.isAfter(LocalDate.now(clock))
    return when (this) {
        Arenastatus.Type.DELTAKELSE_AVBRUTT -> Avbrutt
        Arenastatus.Type.FULLFORT -> Fullført
        Arenastatus.Type.GJENNOMFORES -> if (startdatoErFremITid) VenterPåOppstart else Deltar
        Arenastatus.Type.GJENNOMFORING_AVBRUTT -> Avbrutt
        Arenastatus.Type.IKKE_MOTT -> Avbrutt
        Arenastatus.Type.TAKKET_JA_TIL_TILBUD -> Deltar
        Arenastatus.Type.TILBUD -> VenterPåOppstart
        Arenastatus.Type.AKTUELL -> SøktInn
        Arenastatus.Type.AVSLAG -> IkkeAktuell
        Arenastatus.Type.GJENNOMFORING_AVLYST -> IkkeAktuell
        Arenastatus.Type.IKKE_AKTUELL -> IkkeAktuell
        Arenastatus.Type.INFORMASJONSMOTE -> Venteliste
        Arenastatus.Type.TAKKET_NEI_TIL_TILBUD -> IkkeAktuell
        Arenastatus.Type.VENTELISTE -> Venteliste
        Arenastatus.Type.FEILREGISTRERT -> Feilregistrert
    }
}

private fun Kometstatus.Type.tilTiltakDeltakerstatus(): TiltakDeltakerstatus =
    when (this) {
        Kometstatus.Type.UTKAST_TIL_PAMELDING,
        Kometstatus.Type.PABEGYNT_REGISTRERING,
        -> PåbegyntRegistrering

        Kometstatus.Type.AVBRUTT_UTKAST,
        Kometstatus.Type.IKKE_AKTUELL,
        -> IkkeAktuell

        Kometstatus.Type.VENTER_PA_OPPSTART -> VenterPåOppstart

        Kometstatus.Type.DELTAR -> Deltar

        Kometstatus.Type.HAR_SLUTTET -> HarSluttet

        Kometstatus.Type.FEILREGISTRERT -> Feilregistrert

        Kometstatus.Type.SOKT_INN -> SøktInn

        Kometstatus.Type.VURDERES -> Vurderes

        Kometstatus.Type.VENTELISTE -> Venteliste

        Kometstatus.Type.AVBRUTT -> Avbrutt

        Kometstatus.Type.FULLFORT -> Fullført

        // Paritet med tidligere integrasjon: en kladd er ikke delt hos kilden og skal aldri nå oss — om den likevel gjør det, er kontrakten brutt og oppslaget skal feile høylytt.
        Kometstatus.Type.KLADD -> throw IllegalStateException("Kan ikke mappe kladd til intern status")
    }

private fun TeamTiltakstatus.Type.tilTiltakDeltakerstatus(): TiltakDeltakerstatus =
    when (this) {
        TeamTiltakstatus.Type.PAABEGYNT -> PåbegyntRegistrering
        TeamTiltakstatus.Type.MANGLER_GODKJENNING -> SøktInn
        TeamTiltakstatus.Type.KLAR_FOR_OPPSTART -> VenterPåOppstart
        TeamTiltakstatus.Type.GJENNOMFORES -> Deltar
        TeamTiltakstatus.Type.AVSLUTTET -> HarSluttet
        TeamTiltakstatus.Type.AVBRUTT -> Avbrutt
        TeamTiltakstatus.Type.ANNULLERT -> IkkeAktuell
    }

fun no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakskilde.tilLokalKilde(): Tiltakskilde =
    when (this) {
        no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakskilde.Arena -> Tiltakskilde.Arena
        no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakskilde.Komet -> Tiltakskilde.Komet
        no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakskilde.TeamTiltak -> Tiltakskilde.TeamTiltak
    }

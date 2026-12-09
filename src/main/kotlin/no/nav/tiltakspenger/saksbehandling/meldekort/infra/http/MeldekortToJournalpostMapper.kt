package no.nav.tiltakspenger.saksbehandling.meldekort.infra.http

import no.nav.tiltakspenger.libs.json.objectMapper
import no.nav.tiltakspenger.saksbehandling.dokument.PdfOgJson
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.DokarkivRequest
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.DokarkivRequest.JournalpostDokument.DokumentVariant.ArkivPDF
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.DokarkivRequest.JournalpostDokument.DokumentVariant.OriginalJson
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields

/** Denne ligger nærmere meldekort enn journalføring strukturmessig */
fun Meldekortvedtak.toJournalpostRequest(
    pdfOgJson: PdfOgJson,
): String {
    val tittel = lagMeldekortTittel()

    return DokarkivRequest(
        tittel = tittel,
        journalpostType = DokarkivRequest.JournalPostType.UTGAAENDE,
        kanal = if (this.skalDistribuereVedtaksbrev) {
            DokarkivRequest.DistribusjonskanalUtgående.NAV_NO
        } else {
            DokarkivRequest.DistribusjonskanalUtgående.INGEN_DISTRIBUSJON
        },
        avsenderMottaker = DokarkivRequest.AvsenderMottaker(this.fnr.verdi),
        bruker = DokarkivRequest.Bruker(this.fnr.verdi),
        sak = DokarkivRequest.DokarkivSak.Fagsak(this.saksnummer.toString()),
        dokumenter = listOf(
            DokarkivRequest.JournalpostDokument(
                tittel = tittel,
                brevkode = "MELDEKORT-TILTAKSPENGER",
                dokumentvarianter = listOf(
                    ArkivPDF(
                        fysiskDokument = pdfOgJson.pdfAsBase64(),
                        tittel = tittel,
                    ),
                    OriginalJson(
                        fysiskDokument = pdfOgJson.jsonAsBase64(),
                        tittel = tittel,
                    ),
                ),
            ),
        ),
        eksternReferanseId = this.id.toString(),
    ).let { objectMapper.writeValueAsString(it) }
}

private fun Meldekortvedtak.lagMeldekortTittel(): String {
    // Utbetalingsvedtak for uke 5 - 6 (29.01.2024 - 11.02.2024)
    val prefix = when {
        erAutomatiskBehandlet && harKorrigering -> "Automatisk korrigert utbetalingsvedtak"
        erAutomatiskBehandlet -> "Automatisk utbetalingsvedtak"
        harKorrigering -> "Manuelt Korrigert utbetalingsvedtak"
        else -> "Manuelt Utbetalingsvedtak"
    }
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    return "$prefix for uke ${periode.fraOgMed.get(WeekFields.ISO.weekOfWeekBasedYear())}" +
        " - ${periode.tilOgMed.get(WeekFields.ISO.weekOfWeekBasedYear())}" +
        " (${periode.fraOgMed.format(formatter)} - ${periode.tilOgMed.format(formatter)})"
}

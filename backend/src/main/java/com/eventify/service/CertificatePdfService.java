package com.eventify.service;

import com.eventify.entity.Certificate;
import com.eventify.entity.Event;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import com.eventify.util.QrCodeGenerator;
import com.lowagie.text.Document;
import com.lowagie.text.BadElementException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Renders a certificate PDF on demand with OpenPDF (PRD §6.6, §7.3).
 */
@Service
public class CertificatePdfService {

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(DISPLAY_ZONE);
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(DISPLAY_ZONE);

    private final CertificateSignatureService certificateSignatureService;
    private final String frontendBaseUrl;

    public CertificatePdfService(
            CertificateSignatureService certificateSignatureService,
            @Value("${FRONTEND_BASE_URL:http://localhost:4200}") String frontendBaseUrl) {
        this.certificateSignatureService = certificateSignatureService;
        this.frontendBaseUrl = frontendBaseUrl.trim().replaceAll("/+$", "");
    }

    /**
     * Public verification URL embedded in the certificate QR code. Package
     * visibility keeps the exact QR content testable without decoding the PDF.
     */
    String verificationUrl(Certificate certificate) {
        return frontendBaseUrl + "/verify/"
                + certificate.getCertificateCode()
                + "?sig=" + certificateSignatureService.sign(certificate);
    }

    public byte[] render(Certificate certificate) {
        Event event = certificate.getEvent();
        User holder = certificate.getUser();
        Venue venue = event.getVenue();

        String verificationUrl = verificationUrl(certificate);

        ByteArrayOutputStream out = new ByteArrayOutputStream();

        Document document = new Document(PageSize.A4.rotate(), 40, 40, 45, 55);
        PdfWriter writer = PdfWriter.getInstance(document, out);

        Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
        writer.setPageEvent(new PdfPageEventHelper() {
            @Override
            public void onEndPage(PdfWriter pageWriter, Document pageDocument) {
                PdfContentByte canvas = pageWriter.getDirectContent();
                Phrase footer = new Phrase(
                        "Verify at " + frontendBaseUrl + "/verify", footerFont);
                ColumnText.showTextAligned(
                        canvas,
                        Element.ALIGN_CENTER,
                        footer,
                        (pageDocument.left() + pageDocument.right()) / 2,
                        pageDocument.bottom() - 20,
                        0);
            }
        });

        document.open();

        Paragraph title = new Paragraph(
                "Certificate of Participation",
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 30, Font.NORMAL, new Color(25, 55, 110)));
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(18);
        document.add(title);

        Paragraph subtitle = new Paragraph(
                "This is to certify that",
                FontFactory.getFont(FontFactory.HELVETICA, 14, Font.NORMAL, Color.DARK_GRAY));
        subtitle.setAlignment(Element.ALIGN_CENTER);
        subtitle.setSpacingAfter(10);
        document.add(subtitle);

        Paragraph holderName = new Paragraph(
                holder.getName(),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 26, Font.NORMAL, Color.BLACK));
        holderName.setAlignment(Element.ALIGN_CENTER);
        holderName.setSpacingAfter(4);
        document.add(holderName);

        Paragraph rollNumber = new Paragraph(
                "Roll number: " + safe(holder.getRollNumber()),
                FontFactory.getFont(FontFactory.HELVETICA, 12, Font.NORMAL, Color.DARK_GRAY));
        rollNumber.setAlignment(Element.ALIGN_CENTER);
        rollNumber.setSpacingAfter(14);
        document.add(rollNumber);

        Paragraph participation = new Paragraph(
                "has participated in",
                FontFactory.getFont(FontFactory.HELVETICA, 14, Font.NORMAL, Color.DARK_GRAY));
        participation.setAlignment(Element.ALIGN_CENTER);
        participation.setSpacingAfter(8);
        document.add(participation);

        Paragraph eventTitle = new Paragraph(
                event.getTitle(),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, Font.NORMAL, new Color(25, 55, 110)));
        eventTitle.setAlignment(Element.ALIGN_CENTER);
        eventTitle.setSpacingAfter(6);
        document.add(eventTitle);

        Paragraph clubName = new Paragraph(
                "Organised by " + event.getClub().getName(),
                FontFactory.getFont(FontFactory.HELVETICA, 12, Font.NORMAL, Color.DARK_GRAY));
        clubName.setAlignment(Element.ALIGN_CENTER);
        clubName.setSpacingAfter(16);
        document.add(clubName);

        String venueText = venue.getName()
                + (venue.getBuilding() == null || venue.getBuilding().isBlank()
                        ? ""
                        : ", " + venue.getBuilding());

        Paragraph details = new Paragraph(
                "Event date: " + DATE_TIME_FORMAT.format(event.getStartTime())
                        + "    |    Venue: " + venueText,
                FontFactory.getFont(FontFactory.HELVETICA, 11, Font.NORMAL, Color.DARK_GRAY));
        details.setAlignment(Element.ALIGN_CENTER);
        details.setSpacingAfter(4);
        document.add(details);

        Paragraph issued = new Paragraph(
                "Issued on: " + DATE_FORMAT.format(certificate.getIssuedAt()),
                FontFactory.getFont(FontFactory.HELVETICA, 11, Font.NORMAL, Color.DARK_GRAY));
        issued.setAlignment(Element.ALIGN_CENTER);
        issued.setSpacingAfter(10);
        document.add(issued);

        Paragraph code = new Paragraph(
                "Certificate code: " + certificate.getCertificateCode(),
                FontFactory.getFont(FontFactory.COURIER, 10, Font.NORMAL, Color.BLACK));
        code.setAlignment(Element.ALIGN_CENTER);
        code.setSpacingAfter(10);
        document.add(code);

        Image qrImage;
        try {
            qrImage = Image.getInstance(QrCodeGenerator.pngBytes(verificationUrl));
        } catch (IOException | BadElementException ex) {
            throw new IllegalStateException("Failed to add the verification QR to the certificate", ex);
        }
        qrImage.scaleToFit(105, 105);
        qrImage.setAlignment(Element.ALIGN_CENTER);
        document.add(qrImage);

        document.close();
        return out.toByteArray();
    }

    private String safe(String value) {
        return value == null ? "-" : value;
    }
}

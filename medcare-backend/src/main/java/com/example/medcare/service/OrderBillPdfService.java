package com.example.medcare.service;

import com.example.medcare.dto.AddressDtos;
import com.example.medcare.dto.OrderDtos;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Generates downloadable PDF order bills using saved OrderItem unit prices.
 * Bills are strictly marked UNPAID (never marked as paid).
 */
@Service
public class OrderBillPdfService {

    private static final Color TEAL = new Color(15, 118, 110);
    private static final Color LIGHT_BG = new Color(241, 245, 249);
    private static final Color WARN_BG = new Color(254, 243, 199);
    private static final Color WARN_TEXT = new Color(146, 64, 14);
    private static final Color BORDER = new Color(203, 213, 225);
    private static final Color MUTED = new Color(100, 116, 139);

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    public byte[] generateBillPdf(OrderDtos.OrderResponse order) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 40, 40);
            PdfWriter.getInstance(doc, out);

            doc.addTitle("Med-Care Pharmacy AI - Order Bill #" + order.id());
            doc.addAuthor("Med-Care Pharmacy AI");
            doc.addSubject("Unpaid Order Bill #" + order.id());
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, TEAL);
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 10, MUTED);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.DARK_GRAY);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.DARK_GRAY);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font smallMuted = FontFactory.getFont(FontFactory.HELVETICA, 8, MUTED);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font totalFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, TEAL);
            Font unpaidFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, WARN_TEXT);

            // Header bar
            PdfPTable header = new PdfPTable(2);
            header.setWidthPercentage(100);
            header.setWidths(new float[] { 65, 35 });

            PdfPCell brandCell = new PdfPCell();
            brandCell.setBorder(Rectangle.NO_BORDER);
            brandCell.addElement(new Paragraph("Med-Care Pharmacy AI", titleFont));
            brandCell.addElement(new Paragraph("Order Bill (Not a Payment Receipt)", subtitleFont));
            header.addCell(brandCell);

            PdfPCell billMeta = new PdfPCell();
            billMeta.setBorder(Rectangle.NO_BORDER);
            billMeta.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Paragraph pId = new Paragraph("BILL / ORDER #" + order.id(), sectionFont);
            pId.setAlignment(Element.ALIGN_RIGHT);
            Paragraph pDate = new Paragraph("Order Date: " + formatInstant(order.createdAt()), smallMuted);
            pDate.setAlignment(Element.ALIGN_RIGHT);
            Paragraph pStatus = new Paragraph("Order Status: " + safe(order.status() != null ? order.status().name() : null), smallMuted);
            pStatus.setAlignment(Element.ALIGN_RIGHT);
            billMeta.addElement(pId);
            billMeta.addElement(pDate);
            billMeta.addElement(pStatus);
            header.addCell(billMeta);

            doc.add(header);
            doc.add(spacer(10));

            // Prominent UNPAID banner — never mark as paid
            PdfPTable unpaidBanner = new PdfPTable(1);
            unpaidBanner.setWidthPercentage(100);
            PdfPCell unpaidCell = new PdfPCell(new Phrase(
                    "PAYMENT STATUS: UNPAID (NOT PAID)   |   Payment Method: "
                            + safe(order.paymentMethod())
                            + "   |   Amount Due: " + formatInr(order.totalAmount()),
                    unpaidFont
            ));
            unpaidCell.setBackgroundColor(WARN_BG);
            unpaidCell.setBorderColor(new Color(245, 158, 11));
            unpaidCell.setBorderWidth(1f);
            unpaidCell.setPadding(8);
            unpaidCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            unpaidBanner.addCell(unpaidCell);
            doc.add(unpaidBanner);
            doc.add(spacer(14));

            // Customer & Delivery Info
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setWidths(new float[] { 55, 45 });

            PdfPCell billToCell = createBoxCell(LIGHT_BG);
            billToCell.addElement(new Paragraph("BILLED / DELIVERED TO", sectionFont));
            AddressDtos.AddressResponse addr = order.address();
            if (addr != null) {
                billToCell.addElement(new Paragraph(safe(addr.fullName()), labelFont));
                billToCell.addElement(new Paragraph("Phone: " + safe(addr.phone()), bodyFont));
                billToCell.addElement(new Paragraph(safe(addr.street()), bodyFont));
                billToCell.addElement(new Paragraph(
                        safe(addr.city()) + ", " + safe(addr.state()) + " - " + safe(addr.pincode()),
                        bodyFont
                ));
            } else {
                billToCell.addElement(new Paragraph("—", bodyFont));
            }
            if (order.userEmail() != null && !order.userEmail().isBlank()) {
                billToCell.addElement(new Paragraph("Account: " + order.userEmail(), smallMuted));
            }
            infoTable.addCell(billToCell);

            PdfPCell orderInfoCell = createBoxCell(Color.WHITE);
            orderInfoCell.addElement(new Paragraph("ORDER DETAILS", sectionFont));
            orderInfoCell.addElement(new Paragraph("Customer: " + safe(order.userName()), bodyFont));
            orderInfoCell.addElement(new Paragraph("Payment Status: UNPAID (Not Paid)", labelFont));
            orderInfoCell.addElement(new Paragraph("Payment Method: " + safe(order.paymentMethod()), bodyFont));
            orderInfoCell.addElement(new Paragraph("Order Status: " + safe(order.status() != null ? order.status().name() : null), bodyFont));
            if (order.prescriptionId() != null) {
                String rxState = Boolean.TRUE.equals(order.prescriptionApproved())
                        ? "Approved"
                        : "Pending / Not Approved";
                orderInfoCell.addElement(new Paragraph(
                        "Prescription Ref: #" + order.prescriptionId() + " (" + rxState + ")",
                        bodyFont
                ));
            }
            infoTable.addCell(orderInfoCell);

            doc.add(infoTable);
            doc.add(spacer(16));

            // Line items table (uses LOCKED unitPrice saved at order placement)
            Paragraph itemsTitle = new Paragraph("Order Items (Unit Prices Locked at Order Placement)", sectionFont);
            itemsTitle.setSpacingAfter(6);
            doc.add(itemsTitle);

            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 6, 30, 26, 8, 15, 15 });

            String[] headers = { "#", "Medicine", "Active Salt", "Qty", "Unit Price", "Line Total" };
            for (int i = 0; i < headers.length; i++) {
                PdfPCell hCell = new PdfPCell(new Phrase(headers[i], headerFont));
                hCell.setBackgroundColor(TEAL);
                hCell.setBorderColor(TEAL);
                hCell.setPadding(6);
                if (i == 3) {
                    hCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                } else if (i >= 4) {
                    hCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                }
                table.addCell(hCell);
            }

            int idx = 1;
            if (order.items() != null) {
                for (OrderDtos.OrderItemResponse item : order.items()) {
                    Color rowBg = (idx % 2 == 0) ? LIGHT_BG : Color.WHITE;

                    table.addCell(bodyCell(String.valueOf(idx), bodyFont, rowBg, Element.ALIGN_CENTER));

                    StringBuilder medLabel = new StringBuilder(safe(item.medicineName()));
                    if (item.rxRequired()) {
                        medLabel.append(" [Rx]");
                    }
                    if (item.substitutedFromMedicineName() != null && !item.substitutedFromMedicineName().isBlank()) {
                        medLabel.append("\nSubstituted from: ").append(item.substitutedFromMedicineName());
                    }
                    table.addCell(bodyCell(medLabel.toString(), bodyFont, rowBg, Element.ALIGN_LEFT));
                    table.addCell(bodyCell(safe(item.activeSalt()), smallMuted, rowBg, Element.ALIGN_LEFT));
                    table.addCell(bodyCell(String.valueOf(item.quantity()), bodyFont, rowBg, Element.ALIGN_CENTER));
                    table.addCell(bodyCell(formatInr(item.unitPrice()), bodyFont, rowBg, Element.ALIGN_RIGHT));
                    table.addCell(bodyCell(formatInr(item.lineTotal()), labelFont, rowBg, Element.ALIGN_RIGHT));
                    idx++;
                }
            }

            doc.add(table);
            doc.add(spacer(10));

            // Totals summary
            PdfPTable totals = new PdfPTable(2);
            totals.setWidthPercentage(42);
            totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totals.setWidths(new float[] { 55, 45 });

            totals.addCell(totalRowCell("Order Total", totalFont, LIGHT_BG, Element.ALIGN_LEFT));
            totals.addCell(totalRowCell(formatInr(order.totalAmount()), totalFont, LIGHT_BG, Element.ALIGN_RIGHT));
            totals.addCell(totalRowCell("Payment Status", labelFont, WARN_BG, Element.ALIGN_LEFT));
            totals.addCell(totalRowCell("UNPAID", unpaidFont, WARN_BG, Element.ALIGN_RIGHT));
            doc.add(totals);

            doc.add(spacer(18));

            // Notes & disclaimers
            PdfPTable notesBox = new PdfPTable(1);
            notesBox.setWidthPercentage(100);
            PdfPCell noteCell = createBoxCell(LIGHT_BG);
            noteCell.addElement(new Paragraph("IMPORTANT BILL NOTES", sectionFont));
            noteCell.addElement(new Paragraph(
                    "• Unit prices above were locked when Order #" + order.id()
                            + " was placed. Future catalog price changes do not affect this bill.",
                    smallMuted
            ));
            noteCell.addElement(new Paragraph(
                    "• This document is NOT marked as paid and does NOT serve as proof of payment.",
                    smallMuted
            ));
            if (order.requiresRxApproval() && !Boolean.TRUE.equals(order.prescriptionApproved())) {
                noteCell.addElement(new Paragraph(
                        "• Prescription approval is pending/not completed. Rx items require licensed pharmacist verification before dispatch.",
                        smallMuted
                ));
            }
            if (order.requiresSubstitutionApproval()) {
                noteCell.addElement(new Paragraph(
                        "• Substitution review required: "
                                + (order.substitutionApproved() ? "Approved by pharmacist." : "Pending or rejected."),
                        smallMuted
                ));
            }
            if (order.requiresInteractionReview()) {
                noteCell.addElement(new Paragraph(
                        "• Ingredient interaction review flagged: "
                                + (order.interactionApproved() ? "Reviewed and approved by pharmacist." : "Pending or rejected."),
                        smallMuted
                ));
            }
            notesBox.addCell(noteCell);
            doc.add(notesBox);

            doc.close();
            return out.toByteArray();
        } catch (DocumentException | java.io.IOException e) {
            throw new IllegalStateException("Failed to generate PDF bill for order #" + order.id(), e);
        }
    }

    private PdfPCell createBoxCell(Color bg) {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER);
        cell.setBorderWidth(0.75f);
        cell.setPadding(8);
        return cell;
    }

    private PdfPCell bodyCell(String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER);
        cell.setBorderWidth(0.5f);
        cell.setPadding(6);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    private PdfPCell totalRowCell(String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER);
        cell.setBorderWidth(0.75f);
        cell.setPadding(7);
        cell.setHorizontalAlignment(align);
        return cell;
    }

    private Paragraph spacer(float pts) {
        Paragraph p = new Paragraph(" ");
        p.setLeading(pts);
        return p;
    }

    private String formatInr(BigDecimal amount) {
        BigDecimal safeAmount = amount != null ? amount : BigDecimal.ZERO;
        return "Rs. " + safeAmount.setScale(2, RoundingMode.HALF_UP);
    }

    private String formatInstant(Instant instant) {
        return instant == null ? "—" : DATE_FMT.format(instant);
    }

    private String safe(String val) {
        return (val == null || val.isBlank()) ? "—" : val;
    }
}

package com.marvin.onboarding.service.document;

import com.marvin.onboarding.model.ExtractedImage;
import com.marvin.onboarding.model.ParsedDocument;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * High-performance parser that extracts plain text and embedded raw images from files,
 * using transient coordinate markers ([IMG_LOC_ID:uuid]) to enable 100% deterministic
 * chunk-to-image association without altering semantic vectorization or prompt content.
 */
@Service
@Slf4j
public class ImageExtractionParserService {

    public ParsedDocument parse(InputStream inputStream, String filename) throws IOException {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf")) {
            byte[] fileBytes = inputStream.readAllBytes();
            return parsePdf(fileBytes);
        } else if (lower.endsWith(".docx")) {
            byte[] fileBytes = inputStream.readAllBytes();
            return parseDocx(fileBytes);
        } else {
            // Standard plain text/Markdown has no embedded visuals
            byte[] fileBytes = inputStream.readAllBytes();
            String plainText = new String(fileBytes, java.nio.charset.StandardCharsets.UTF_8);
            return new ParsedDocument(plainText, List.of());
        }
    }

    private ParsedDocument parsePdf(byte[] bytes) throws IOException {
        StringBuilder textBuilder = new StringBuilder();
        List<ExtractedImage> images = new ArrayList<>();

        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            int totalPages = document.getNumberOfPages();
            int globalImageIndex = 1;

            for (int pageNum = 1; pageNum <= totalPages; pageNum++) {
                stripper.setStartPage(pageNum);
                stripper.setEndPage(pageNum);
                String pageText = stripper.getText(document);
                textBuilder.append(pageText);

                PDPage page = document.getPage(pageNum - 1);
                PDResources resources = page.getResources();
                if (resources != null) {
                    for (COSName name : resources.getXObjectNames()) {
                        PDXObject xobject = resources.getXObject(name);
                        if (xobject instanceof PDImageXObject pdImage) {
                            try {
                                BufferedImage bufferedImage = pdImage.getImage();
                                if (bufferedImage != null) {
                                    byte[] imageBytes = convertToBytes(bufferedImage, "png");
                                    UUID imageId = UUID.randomUUID();

                                    // Append a clean, transient coordinate marker inline to the text flow
                                    textBuilder.append(" [IMG_LOC_ID:")
                                            .append(imageId.toString())
                                            .append("] ");

                                    images.add(new ExtractedImage(
                                            imageId,
                                            imageBytes,
                                            "image/png",
                                            pageNum,
                                            globalImageIndex++,
                                            "[IMG_LOC_ID:" + imageId.toString() + "]"
                                    ));
                                }
                            } catch (Exception e) {
                                log.error("Failed to extract PDF image on page {}", pageNum, e);
                            }
                        }
                    }
                }
            }
        }
        return new ParsedDocument(textBuilder.toString(), images);
    }

    private ParsedDocument parseDocx(byte[] bytes) throws IOException {
        StringBuilder textBuilder = new StringBuilder();
        List<ExtractedImage> images = new ArrayList<>();

        try (ByteArrayInputStream bis = new ByteArrayInputStream(bytes);
             XWPFDocument doc = new XWPFDocument(bis)) {

            int imageIndex = 1;
            for (IBodyElement element : doc.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    textBuilder.append(paragraph.getText()).append("\n");

                    for (XWPFRun run : paragraph.getRuns()) {
                        for (XWPFPicture picture : run.getEmbeddedPictures()) {
                            try {
                                XWPFPictureData picData = picture.getPictureData();
                                byte[] picBytes = picData.getData();
                                String ext = picData.suggestFileExtension();
                                String mimeType = getMimeTypeFromExtension(ext);
                                UUID imageId = UUID.randomUUID();

                                // Append a clean, transient coordinate marker inline to the text flow
                                textBuilder.append(" [IMG_LOC_ID:")
                                        .append(imageId.toString())
                                        .append("] ");

                                images.add(new ExtractedImage(
                                        imageId,
                                        picBytes,
                                        mimeType,
                                        -1,
                                        imageIndex++,
                                        "[IMG_LOC_ID:" + imageId.toString() + "]"
                                ));
                            } catch (Exception e) {
                                log.error("Failed to extract DOCX image", e);
                            }
                        }
                    }
                } else if (element instanceof XWPFTable table) {
                    for (XWPFTableRow row : table.getRows()) {
                        for (XWPFTableCell cell : row.getTableCells()) {
                            textBuilder.append(cell.getText()).append("\t");
                        }
                        textBuilder.append("\n");
                    }
                }
            }
        }
        return new ParsedDocument(textBuilder.toString(), images);
    }

    private String getMimeTypeFromExtension(String ext) {
        if (ext == null) return "image/png";
        return switch (ext.toLowerCase()) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> "image/png";
        };
    }

    private byte[] convertToBytes(BufferedImage image, String format) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, format, baos);
            return baos.toByteArray();
        }
    }
}

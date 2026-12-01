package br.com.rendeprato.api.plan;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Gerador leve de documento PDF 1.4 em Java puro para exportacao do Plano Semanal.
 */
@Component
public class WeeklyPlanPdfGenerator {

    private static final int MAX_CHARS_PER_LINE = 86;
    private static final int LINES_PER_PAGE = 46;
    private static final int START_Y = 790;
    private static final int LINE_HEIGHT = 15;

    public byte[] generate(List<String> rawLines) {
        List<String> wrappedLines = wrapAll(rawLines);
        List<List<String>> pages = paginate(wrappedLines);

        List<String> objects = new ArrayList<>();
        // 1: Catalog, 2: Pages (placeholder, filled after knowing page ids), 3: Font
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");
        objects.add("");
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");

        List<Integer> pageObjectIds = new ArrayList<>();
        for (List<String> pageLines : pages) {
            int contentObjId = objects.size() + 1;
            int pageObjId = objects.size() + 2;

            String streamContent = buildPageStream(pageLines);
            byte[] streamBytes = streamContent.getBytes(StandardCharsets.ISO_8859_1);
            objects.add("<< /Length " + streamBytes.length + " >>\nstream\n"
                    + new String(streamBytes, StandardCharsets.ISO_8859_1) + "\nendstream");

            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> "
                    + "/Contents " + contentObjId + " 0 R >>");
            pageObjectIds.add(pageObjId);
        }

        StringBuilder kids = new StringBuilder();
        for (Integer id : pageObjectIds) {
            kids.append(id).append(" 0 R ");
        }
        objects.set(1, "<< /Type /Pages /Kids [ " + kids.toString().trim() + " ] /Count " + pageObjectIds.size() + " >>");

        return serializePdf(objects);
    }

    private List<String> wrapAll(List<String> rawLines) {
        List<String> result = new ArrayList<>();
        for (String raw : rawLines) {
            String asciiSafe = toAsciiSafe(raw == null ? "" : raw);
            if (asciiSafe.isEmpty()) {
                result.add("");
                continue;
            }
            int idx = 0;
            while (idx < asciiSafe.length()) {
                int end = Math.min(idx + MAX_CHARS_PER_LINE, asciiSafe.length());
                if (end < asciiSafe.length()) {
                    int space = asciiSafe.lastIndexOf(' ', end);
                    if (space > idx) {
                        end = space;
                    }
                }
                result.add(asciiSafe.substring(idx, end).trim());
                idx = (end < asciiSafe.length() && asciiSafe.charAt(end) == ' ') ? end + 1 : end;
            }
        }
        return result;
    }

    private List<List<String>> paginate(List<String> lines) {
        List<List<String>> pages = new ArrayList<>();
        if (lines.isEmpty()) {
            pages.add(List.of(""));
            return pages;
        }
        for (int i = 0; i < lines.size(); i += LINES_PER_PAGE) {
            pages.add(lines.subList(i, Math.min(i + LINES_PER_PAGE, lines.size())));
        }
        return pages;
    }

    private String buildPageStream(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        sb.append("BT\n/F1 10 Tf\n");
        int y = START_Y;
        for (String line : lines) {
            sb.append("1 0 0 1 42 ").append(y).append(" Tm (").append(escapePdfText(line)).append(") Tj\n");
            y -= LINE_HEIGHT;
        }
        sb.append("ET");
        return sb.toString();
    }

    private byte[] serializePdf(List<String> objects) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] header = "%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1);
        out.writeBytes(header);

        List<Integer> offsets = new ArrayList<>(objects.size());
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            String obj = (i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n";
            out.writeBytes(obj.getBytes(StandardCharsets.ISO_8859_1));
        }

        int xrefStart = out.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(objects.size() + 1).append('\n');
        xref.append("0000000000 65535 f \n");
        for (Integer offset : offsets) {
            xref.append(String.format("%010d 00000 n \n", offset));
        }
        xref.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefStart).append("\n%%EOF\n");
        out.writeBytes(xref.toString().getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private String escapePdfText(String text) {
        return text.replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)");
    }

    private String toAsciiSafe(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized.replaceAll("[^\\x20-\\x7E]", " ");
    }
}

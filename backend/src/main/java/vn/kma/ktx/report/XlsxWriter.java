package vn.kma.ktx.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Tao tep xlsx mot trang tinh, khong can thu vien ngoai. O so ghi dang so; o chu ghi dang chuoi trong o (inlineStr)
 * nen khong bao gio bi hieu la cong thuc.
 */
final class XlsxWriter {
    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private static final String MAIN_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PACKAGE_NS = "http://schemas.openxmlformats.org/package/2006/";

    private XlsxWriter() {
    }

    static byte[] write(List<String> header, List<List<Object>> rows) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
                part(zip, "[Content_Types].xml", "<Types xmlns=\"" + PACKAGE_NS + "content-types\">"
                        + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                        + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                        + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                        + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                        + "</Types>");
                part(zip, "_rels/.rels", relationship("officeDocument", "xl/workbook.xml"));
                part(zip, "xl/workbook.xml", "<workbook xmlns=\"" + MAIN_NS + "\" xmlns:r=\"" + REL_NS + "\">"
                        + "<sheets><sheet name=\"BaoCao\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
                part(zip, "xl/_rels/workbook.xml.rels", relationship("worksheet", "worksheets/sheet1.xml"));
                part(zip, "xl/worksheets/sheet1.xml", sheet(header, rows));
            }
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String relationship(String type, String target) {
        return "<Relationships xmlns=\"" + PACKAGE_NS + "relationships\"><Relationship Id=\"rId1\" Type=\""
                + REL_NS + "/" + type + "\" Target=\"" + target + "\"/></Relationships>";
    }

    private static String sheet(List<String> header, List<List<Object>> rows) {
        StringBuilder xml = new StringBuilder("<worksheet xmlns=\"").append(MAIN_NS).append("\"><sheetData>");
        row(xml, List.copyOf(header));
        rows.forEach(values -> row(xml, values));
        return xml.append("</sheetData></worksheet>").toString();
    }

    private static void row(StringBuilder xml, List<?> values) {
        xml.append("<row>");
        for (Object value : values) {
            if (value instanceof Number number) {
                xml.append("<c><v>").append(number).append("</v></c>");
            } else {
                xml.append("<c t=\"inlineStr\"><is><t>").append(escape(String.valueOf(value))).append("</t></is></c>");
            }
        }
        xml.append("</row>");
    }

    private static String escape(String text) {
        return text.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "")
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void part(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write((XML + content).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

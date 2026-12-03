package vn.kma.ktx.report;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;

class XlsxWriterTest {
    private static Map<String, String> parts(byte[] file) throws IOException {
        Map<String, String> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                parts.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return parts;
    }

    @Test
    void should_write_well_formed_parts() throws Exception {
        Map<String, String> parts = parts(XlsxWriter.write(List.of("Tên"), List.of(List.of("a<b&c", 5))));

        for (String xml : parts.values()) {
            DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        }
        assertTrue(parts.containsKey("xl/worksheets/sheet1.xml"));
    }

    @Test
    void should_store_formula_like_text_as_plain_text_and_numbers_as_numbers() throws Exception {
        String sheet = parts(XlsxWriter.write(List.of("h"), List.of(List.of("=1+1", 5000))))
                .get("xl/worksheets/sheet1.xml");

        assertTrue(sheet.contains("<c t=\"inlineStr\"><is><t>=1+1</t></is></c><c><v>5000</v></c>"));
    }
}

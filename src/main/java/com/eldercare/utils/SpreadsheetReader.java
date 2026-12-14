package com.eldercare.utils;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads the rows of a small CSV file or of the first sheet of an .xlsx workbook as text cells, without extra
 * libraries. Numbers in .xlsx come back as written in the file (a date cell is an Excel serial number such as 46365.5).
 */
public final class SpreadsheetReader {
    private static final int MAX_XML_BYTES = 8 * 1024 * 1024;

    private SpreadsheetReader() {}

    /** Rows of the file; the format is chosen by the file name (.csv or .xlsx). */
    public static List<List<String>> read(String fileName, byte[] content) throws IOException {
        String name = fileName.toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".csv")) {
            return csv(new String(content, StandardCharsets.UTF_8));
        }
        if (name.endsWith(".xlsx")) {
            return xlsx(content);
        }
        throw new IOException("Unsupported file type");
    }

    /** CSV with comma or semicolon separators (Excel in Vietnamese uses semicolons) and quoted fields. */
    static List<List<String>> csv(String text) {
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        int firstLine = text.indexOf('\n') < 0 ? text.length() : text.indexOf('\n');
        String header = text.substring(0, firstLine);
        char separator = header.chars().filter(c -> c == ';').count() > header.chars().filter(c -> c == ',').count() ? ';' : ',';
        var rows = new ArrayList<List<String>>();
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index);
            if (quoted) {
                if (c == '"' && index + 1 < text.length() && text.charAt(index + 1) == '"') {
                    cell.append('"');
                    index++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == separator) {
                row.add(cell.toString().strip());
                cell.setLength(0);
            } else if (c == '\n') {
                row.add(cell.toString().strip());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else if (c != '\r') {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString().strip());
            rows.add(row);
        }
        return rows;
    }

    /** The first worksheet of an .xlsx file. Empty cells between filled ones are kept as empty strings. */
    static List<List<String>> xlsx(byte[] content) throws IOException {
        var parts = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.equals("xl/sharedStrings.xml") || name.equals("xl/worksheets/sheet1.xml")) {
                    byte[] bytes = zip.readNBytes(MAX_XML_BYTES + 1);
                    if (bytes.length > MAX_XML_BYTES) {
                        throw new IOException("Worksheet too large");
                    }
                    parts.put(name, bytes);
                }
            }
        }
        if (!parts.containsKey("xl/worksheets/sheet1.xml")) {
            throw new IOException("No worksheet");
        }
        var shared = new ArrayList<String>();
        if (parts.containsKey("xl/sharedStrings.xml")) {
            var items = parse(parts.get("xl/sharedStrings.xml")).getElementsByTagName("si");
            for (int index = 0; index < items.getLength(); index++) {
                shared.add(items.item(index).getTextContent());
            }
        }
        var rows = new ArrayList<List<String>>();
        var rowNodes = parse(parts.get("xl/worksheets/sheet1.xml")).getElementsByTagName("row");
        for (int r = 0; r < rowNodes.getLength(); r++) {
            var cells = new ArrayList<String>();
            for (Node node = rowNodes.item(r).getFirstChild(); node != null; node = node.getNextSibling()) {
                if (!(node instanceof Element cell) || !"c".equals(cell.getLocalName() == null ? cell.getTagName() : cell.getLocalName())) {
                    continue;
                }
                int column = column(cell.getAttribute("r"));
                while (cells.size() < column) {
                    cells.add("");
                }
                cells.add(value(cell, shared));
            }
            int number = rowNodes.item(r) instanceof Element element && !element.getAttribute("r").isEmpty()
                    ? Integer.parseInt(element.getAttribute("r")) : rows.size() + 1;
            while (rows.size() < number - 1) {
                rows.add(new ArrayList<>());
            }
            rows.add(cells);
        }
        return rows;
    }

    private static String value(Element cell, List<String> shared) {
        String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            return cell.getTextContent().strip();
        }
        var values = cell.getElementsByTagName("v");
        if (values.getLength() == 0) {
            return "";
        }
        String raw = values.item(0).getTextContent().strip();
        if ("s".equals(type)) {
            int index = Integer.parseInt(raw);
            return index < shared.size() ? shared.get(index).strip() : "";
        }
        return raw;
    }

    /** Zero-based column of a cell reference such as "C7"; -1 when it is missing. */
    private static int column(String reference) {
        int column = 0;
        int index = 0;
        while (index < reference.length() && Character.isLetter(reference.charAt(index))) {
            column = column * 26 + (Character.toUpperCase(reference.charAt(index)) - 'A' + 1);
            index++;
        }
        return column - 1;
    }

    private static org.w3c.dom.Document parse(byte[] xml) throws IOException {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException exception) {
            throw new IOException("Invalid worksheet", exception);
        }
    }
}

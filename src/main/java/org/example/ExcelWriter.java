package org.example;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.FileOutputStream;
import java.util.List;

public class ExcelWriter {

    public record Row(String element, String strategy, String xpath, int matches,
                      String recommended, String suggestedName, String reason) {}

    public static void write(List<Row> rows, String path) throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("XPaths");

            CellStyle bold = wb.createCellStyle();
            Font f = wb.createFont();
            f.setBold(true);
            bold.setFont(f);

            CellStyle green = wb.createCellStyle();
            green.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            green.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            String[] headers = {"Element", "Strategy", "XPath", "Matches on page",
                    "Recommended", "Suggested name", "Reason"};
            org.apache.poi.ss.usermodel.Row h = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell c = h.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(bold);
            }

            int r = 1;
            for (Row row : rows) {
                org.apache.poi.ss.usermodel.Row x = sheet.createRow(r++);
                x.createCell(0).setCellValue(row.element());
                x.createCell(1).setCellValue(row.strategy());
                x.createCell(2).setCellValue(row.xpath());
                x.createCell(3).setCellValue(row.matches());
                x.createCell(4).setCellValue(row.recommended());
                x.createCell(5).setCellValue(row.suggestedName());
                x.createCell(6).setCellValue(row.reason());
                if ("BEST".equals(row.recommended()))
                    for (int i = 0; i < headers.length; i++) x.getCell(i).setCellStyle(green);
            }

            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            sheet.setAutoFilter(new CellRangeAddress(0, r - 1, 0, headers.length - 1));

            try (FileOutputStream out = new FileOutputStream(path)) {
                wb.write(out);
            }
        }
    }
}
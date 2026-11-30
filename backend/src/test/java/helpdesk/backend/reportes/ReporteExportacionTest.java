package helpdesk.backend.reportes;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import helpdesk.backend.dtos.MovimientoResponse;
import helpdesk.backend.services.ReporteService.*;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Exportacion del reporte de inventario a Excel y PDF. */
class ReporteExportacionTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 30, 10, 0);

    /** Guarda una muestra junto a los resultados de las pruebas (el CI la publica como artefacto). */
    private static void guardarMuestra(String nombre, byte[] contenido) throws Exception {
        Path carpeta = Path.of("target", "surefire-reports", "muestras");
        Files.createDirectories(carpeta);
        Files.write(carpeta.resolve(nombre), contenido);
    }

    private static Exportacion datos(boolean vacio) {
        Map<String, Long> inv = new LinkedHashMap<>();
        inv.put("total", vacio ? 0L : 3L);
        inv.put("asignados", vacio ? 0L : 1L);
        inv.put("disponibles", vacio ? 0L : 1L);
        inv.put("mantenimiento", vacio ? 0L : 1L);
        inv.put("paraDonarOBaja", 0L);
        inv.put("deBaja", 0L);
        inv.put("registradosEnPeriodo", vacio ? 0L : 2L);
        Map<String, Long> tickets = new LinkedHashMap<>();
        tickets.put("Abierto", vacio ? 0L : 2L);
        tickets.put("Cerrado", vacio ? 0L : 1L);
        List<Conteo> categorias = vacio ? List.of() : List.of(new Conteo("Laptop", 2), new Conteo("Monitor", 1));
        List<Conteo> estados = vacio ? List.of() : List.of(new Conteo("En uso", 1), new Conteo("Por asignar", 1),
                new Conteo("En mantenimiento", 1));
        List<Kpi> kpis = List.of(new Kpi("Tiempo promedio de emisión de acta (TPEA)", "1.4 s", "≤ 3 min", true, "3 actas"),
                new Kpi("Cumplimiento de SLA", "—", "≥ 90 %", true, "Sin tickets finalizados"));
        Resumen r = new Resumen("Todas", 30, AHORA.minusDays(30), inv, categorias, estados, categorias, tickets, kpis, List.of());

        List<FilaActivo> activos = vacio ? List.of() : List.of(
                new FilaActivo("PAT-0001", "Laptop", "Lenovo", "ThinkPad E14", "SN1", "En uso", "San Isidro",
                        "Terpel Perú S.A.C.", "Ana Pérez", AHORA.minusDays(3)),
                new FilaActivo("PAT-0002", "Laptop", "HP", "ProBook 440", "SN2", "Por asignar", "San Isidro",
                        null, null, AHORA.minusDays(2)),
                new FilaActivo("PAT-0003", "Monitor", "LG", "24MK430", "SN3", "En mantenimiento", "Callao",
                        null, null, null));
        List<MovimientoResponse> movimientos = vacio ? List.of() : List.of(new MovimientoResponse(1, "asignacion",
                AHORA.minusDays(1), 1, "PAT-0001", 5, null, "Ana Pérez", "Por asignar", "En uso", "Admin",
                null, null, List.of(new MovimientoResponse.ActaResumen(10, "ACT-000010", "entrega", "/x"))));
        List<FilaTicket> filasTickets = vacio ? List.of() : List.of(new FilaTicket(5, AHORA.minusDays(1),
                "Laptop nueva", "Hardware", "Media", "Cerrado", "Ana Pérez", "Soporte", AHORA));
        return new Exportacion(r, activos, movimientos, filasTickets, AHORA);
    }

    @Test
    @DisplayName("Excel: hojas Resumen, Activos, Movimientos y Tickets, con 2 graficos nativos y autofiltro")
    void excel() throws Exception {
        byte[] xlsx = new ReporteExcelGenerator().generar(datos(false));
        guardarMuestra("reporte-inventario-muestra.xlsx", xlsx);

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(libro.getNumberOfSheets()).isEqualTo(4);
            assertThat(libro.getSheetName(0)).isEqualTo("Resumen");
            XSSFSheet resumen = libro.getSheet("Resumen");
            assertThat(resumen.getDrawingPatriarch().getCharts()).hasSize(2);

            XSSFSheet activos = libro.getSheet("Activos");
            assertThat(activos.getLastRowNum()).isEqualTo(3);                  // encabezado + 3 activos
            assertThat(activos.getRow(1).getCell(0).getStringCellValue()).isEqualTo("PAT-0001");
            assertThat(activos.getCTWorksheet().isSetAutoFilter()).isTrue();

            assertThat(libro.getSheet("Movimientos").getRow(1).getCell(1).getStringCellValue()).isEqualTo("Asignación");
            assertThat(libro.getSheet("Movimientos").getRow(1).getCell(9).getStringCellValue()).isEqualTo("ACT-000010");
            assertThat(libro.getSheet("Tickets").getRow(1).getCell(2).getStringCellValue()).isEqualTo("Laptop nueva");
        }
    }

    @Test
    @DisplayName("Excel sin datos: se genera sin graficos y sin errores")
    void excelVacio() throws Exception {
        byte[] xlsx = new ReporteExcelGenerator().generar(datos(true));

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(libro.getNumberOfSheets()).isEqualTo(4);
            assertThat(libro.getSheet("Activos").getLastRowNum()).isZero();
        }
    }

    @Test
    @DisplayName("PDF: indicadores y graficos en la primera pagina, listado de activos en la siguiente")
    void pdf() throws Exception {
        byte[] pdf = new ReportePdfGenerator().generar(datos(false));
        guardarMuestra("reporte-inventario-muestra.pdf", pdf);

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        PdfReader lector = new PdfReader(pdf);
        try {
            assertThat(lector.getNumberOfPages()).isGreaterThanOrEqualTo(2);
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            assertThat(extractor.getTextFromPage(1)).contains("Reporte de inventario y KPI", "Indicadores clave", "<= 3 min", "Cumple");
            assertThat(extractor.getTextFromPage(2)).contains("PAT-0001", "ThinkPad E14");
        } finally {
            lector.close();
        }
    }

    @Test
    @DisplayName("PDF sin datos: se genera igual y marca los KPI sin datos")
    void pdfVacio() throws Exception {
        byte[] pdf = new ReportePdfGenerator().generar(datos(true));

        PdfReader lector = new PdfReader(pdf);
        try {
            assertThat(new PdfTextExtractor(lector).getTextFromPage(1)).contains("Sin datos");
        } finally {
            lector.close();
        }
    }
}

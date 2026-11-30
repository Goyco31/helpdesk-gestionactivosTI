package helpdesk.backend.controllers;

import helpdesk.backend.reportes.ReporteExcelGenerator;
import helpdesk.backend.reportes.ReportePdfGenerator;
import helpdesk.backend.services.ReporteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Reportes de inventario e indicadores KPI/SLA (solo ADMIN, ver SecurityConfig). */
@RestController
@RequestMapping("/api/reportes")
@RequiredArgsConstructor
public class ReporteController {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReporteService reporteService;
    private final ReporteExcelGenerator excelGenerator;
    private final ReportePdfGenerator pdfGenerator;

    // ?sede=San Isidro&dias=30
    @GetMapping("/resumen")
    public ResponseEntity<ReporteService.Resumen> resumen(@RequestParam(required = false) String sede,
                                                          @RequestParam(defaultValue = "30") int dias) {
        return ResponseEntity.ok(reporteService.resumen(sede, dias));
    }

    /** Excel con resumen, KPI, graficos y listados de activos, movimientos y tickets. */
    @GetMapping("/exportar/excel")
    public ResponseEntity<byte[]> excel(@RequestParam(required = false) String sede,
                                        @RequestParam(defaultValue = "30") int dias) {
        byte[] archivo = excelGenerator.generar(reporteService.exportacion(sede, dias));
        return descarga(archivo, XLSX, "xlsx");
    }

    /** PDF con indicadores, graficos estadisticos, KPI y listado de activos. */
    @GetMapping("/exportar/pdf")
    public ResponseEntity<byte[]> pdf(@RequestParam(required = false) String sede,
                                      @RequestParam(defaultValue = "30") int dias) {
        byte[] archivo = pdfGenerator.generar(reporteService.exportacion(sede, dias));
        return descarga(archivo, MediaType.APPLICATION_PDF, "pdf");
    }

    private static ResponseEntity<byte[]> descarga(byte[] archivo, MediaType tipo, String extension) {
        String nombre = "reporte-inventario-" + LocalDate.now() + "." + extension;
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
                .body(archivo);
    }
}

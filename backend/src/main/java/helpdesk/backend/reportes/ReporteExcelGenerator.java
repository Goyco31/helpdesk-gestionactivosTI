package helpdesk.backend.reportes;

import helpdesk.backend.dtos.MovimientoResponse;
import helpdesk.backend.services.ReporteService.Conteo;
import helpdesk.backend.services.ReporteService.Exportacion;
import helpdesk.backend.services.ReporteService.FilaActivo;
import helpdesk.backend.services.ReporteService.FilaTicket;
import helpdesk.backend.services.ReporteService.Kpi;
import helpdesk.backend.services.ReporteService.Resumen;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.chart.*;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Exporta el reporte de inventario a Excel (.xlsx) con Apache POI.
 *
 * Hojas: Resumen (inventario, KPI y graficos nativos de Excel por categoria y
 * por estado), Activos, Movimientos y Tickets del periodo. Cada listado tiene
 * encabezado fijo y autofiltro para buscar y ordenar en Excel.
 */
@Component
public class ReporteExcelGenerator {

    static final Map<String, String> ETIQUETAS_INVENTARIO = Map.of(
            "total", "Activos vigentes",
            "asignados", "Asignados (en uso o préstamo)",
            "disponibles", "Disponibles (por asignar)",
            "mantenimiento", "En mantenimiento",
            "paraDonarOBaja", "Para donar o dar de baja",
            "deBaja", "Dados de baja",
            "registradosEnPeriodo", "Registrados en el periodo");

    static final Map<String, String> TIPOS_MOVIMIENTO = Map.of(
            "asignacion", "Asignación", "prestamo", "Préstamo", "devolucion", "Devolución",
            "reasignacion", "Reasignación", "cambio_estado", "Cambio de estado");

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Estilos del libro, creados una sola vez (Excel limita la cantidad de estilos). */
    private record Estilos(CellStyle titulo, CellStyle subtitulo, CellStyle encabezado, CellStyle texto,
                           CellStyle numero, CellStyle fecha, CellStyle seccion, CellStyle cumple, CellStyle noCumple) {}

    public byte[] generar(Exportacion e) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos est = estilos(libro);
            hojaResumen(libro, est, e);
            hojaActivos(libro, est, e.activos());
            hojaMovimientos(libro, est, e.movimientos());
            hojaTickets(libro, est, e.tickets());
            libro.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel del reporte", ex);
        }
    }

    // ------------------------------------------------------------------ Resumen

    private void hojaResumen(XSSFWorkbook libro, Estilos est, Exportacion e) {
        Resumen r = e.resumen();
        XSSFSheet hoja = libro.createSheet("Resumen");
        hoja.setColumnWidth(0, 42 * 256);
        hoja.setColumnWidth(1, 16 * 256);
        hoja.setColumnWidth(2, 12 * 256);
        hoja.setColumnWidth(3, 13 * 256);
        hoja.setColumnWidth(4, 60 * 256);

        int f = 0;
        celda(hoja, f++, 0, "Reporte de inventario y KPI – Sistema Helpdesk y Gestión de Activos de TI", est.titulo());
        celda(hoja, f++, 0, "Sede: " + r.sede() + "   ·   Periodo: últimos " + r.dias() + " días (desde "
                + r.desde().format(FECHA_HORA) + ")   ·   Generado: " + e.generado().format(FECHA_HORA), est.subtitulo());
        f++;

        // Inventario
        celda(hoja, f++, 0, "Inventario actual", est.seccion());
        encabezado(hoja, f++, est, "Indicador", "Cantidad");
        for (var it : r.inventario().entrySet()) {
            Row fila = hoja.createRow(f++);
            texto(fila, 0, ETIQUETAS_INVENTARIO.getOrDefault(it.getKey(), it.getKey()), est);
            numero(fila, 1, it.getValue(), est);
        }
        f++;

        // KPI
        celda(hoja, f++, 0, "Indicadores clave (KPI) y SLA", est.seccion());
        encabezado(hoja, f++, est, "Indicador", "Valor", "Meta", "Estado", "Cálculo");
        for (Kpi k : r.kpis()) {
            Row fila = hoja.createRow(f++);
            texto(fila, 0, k.nombre(), est);
            texto(fila, 1, k.valor(), est);
            texto(fila, 2, k.meta(), est);
            Cell c = fila.createCell(3);
            boolean sinDatos = "—".equals(k.valor());
            c.setCellValue(sinDatos ? "Sin datos" : k.cumple() ? "Cumple" : "No cumple");
            c.setCellStyle(sinDatos ? est.texto() : k.cumple() ? est.cumple() : est.noCumple());
            texto(fila, 4, k.calculo(), est);
        }
        f++;

        // Tickets por estado
        celda(hoja, f++, 0, "Tickets del periodo por estado", est.seccion());
        encabezado(hoja, f++, est, "Estado", "Cantidad");
        for (var it : r.tickets().entrySet()) {
            Row fila = hoja.createRow(f++);
            texto(fila, 0, it.getKey(), est);
            numero(fila, 1, it.getValue(), est);
        }
        f++;

        // Tablas de datos de los graficos (los graficos leen estas celdas)
        int inicioGraficos = f;
        f = tablaConteo(hoja, est, f, "Activos vigentes por categoría", "Categoría", r.porCategoria());
        int finCategoria = f;
        f++;
        f = tablaConteo(hoja, est, f, "Activos por estado", "Estado", r.porEstado());
        int finEstado = f;
        f++;
        tablaConteo(hoja, est, f, "Activos vigentes por sede", "Sede", r.porSede());

        // Graficos nativos de Excel, a la derecha de las tablas
        if (!r.porCategoria().isEmpty()) {
            int desde = inicioGraficos + 2, hasta = finCategoria - 1;
            graficoBarras(hoja, "Activos vigentes por categoría", desde, hasta, inicioGraficos, 3, 10);
        }
        if (!r.porEstado().isEmpty()) {
            int desde = finCategoria + 3, hasta = finEstado - 1;
            graficoTorta(hoja, "Activos por estado", desde, hasta, inicioGraficos + 18, 3, 10);
        }
    }

    /** Escribe "titulo / encabezado / filas" y devuelve la fila siguiente a la ultima escrita. */
    private int tablaConteo(XSSFSheet hoja, Estilos est, int f, String titulo, String columna, List<Conteo> datos) {
        celda(hoja, f++, 0, titulo, est.seccion());
        encabezado(hoja, f++, est, columna, "Cantidad");
        for (Conteo c : datos) {
            Row fila = hoja.createRow(f++);
            texto(fila, 0, c.nombre(), est);
            numero(fila, 1, c.cantidad(), est);
        }
        return f;
    }

    private void graficoBarras(XSSFSheet hoja, String titulo, int filaDesde, int filaHasta,
                               int filaAncla, int colDesde, int colHasta) {
        XSSFDrawing dibujo = hoja.createDrawingPatriarch();
        XSSFChart grafico = dibujo.createChart(
                dibujo.createAnchor(0, 0, 0, 0, colDesde, filaAncla, colHasta + 3, filaAncla + 16));
        grafico.setTitleText(titulo);
        grafico.setTitleOverlay(false);
        XDDFCategoryAxis ejeX = grafico.createCategoryAxis(AxisPosition.BOTTOM);
        XDDFValueAxis ejeY = grafico.createValueAxis(AxisPosition.LEFT);
        ejeY.setCrosses(AxisCrosses.AUTO_ZERO);
        XDDFBarChartData datos = (XDDFBarChartData) grafico.createData(ChartTypes.BAR, ejeX, ejeY);
        datos.setBarDirection(BarDirection.COL);
        datos.setVaryColors(false);
        XDDFChartData.Series serie = datos.addSeries(
                XDDFDataSourcesFactory.fromStringCellRange(hoja, new CellRangeAddress(filaDesde, filaHasta, 0, 0)),
                XDDFDataSourcesFactory.fromNumericCellRange(hoja, new CellRangeAddress(filaDesde, filaHasta, 1, 1)));
        serie.setTitle("Activos", null);
        grafico.plot(datos);
    }

    private void graficoTorta(XSSFSheet hoja, String titulo, int filaDesde, int filaHasta,
                              int filaAncla, int colDesde, int colHasta) {
        XSSFDrawing dibujo = hoja.createDrawingPatriarch();
        XSSFChart grafico = dibujo.createChart(
                dibujo.createAnchor(0, 0, 0, 0, colDesde, filaAncla, colHasta + 3, filaAncla + 16));
        grafico.setTitleText(titulo);
        grafico.setTitleOverlay(false);
        XDDFChartLegend leyenda = grafico.getOrAddLegend();
        leyenda.setPosition(LegendPosition.RIGHT);
        XDDFChartData datos = grafico.createData(ChartTypes.PIE, null, null);
        datos.setVaryColors(true);
        XDDFChartData.Series serie = datos.addSeries(
                XDDFDataSourcesFactory.fromStringCellRange(hoja, new CellRangeAddress(filaDesde, filaHasta, 0, 0)),
                XDDFDataSourcesFactory.fromNumericCellRange(hoja, new CellRangeAddress(filaDesde, filaHasta, 1, 1)));
        serie.setTitle("Activos", null);
        grafico.plot(datos);
    }

    // ------------------------------------------------------------------ Listados

    private void hojaActivos(XSSFWorkbook libro, Estilos est, List<FilaActivo> activos) {
        XSSFSheet hoja = libro.createSheet("Activos");
        String[] cols = {"Código patrimonial", "Categoría", "Marca", "Modelo", "N.° de serie", "Estado",
                "Sede", "Sociedad", "Colaborador asignado", "Fecha de registro"};
        int[] anchos = {20, 18, 14, 22, 20, 18, 18, 22, 30, 18};
        prepararListado(hoja, est, cols, anchos);
        int f = 1;
        for (FilaActivo a : activos) {
            Row fila = hoja.createRow(f++);
            texto(fila, 0, a.codigo(), est);
            texto(fila, 1, a.categoria(), est);
            texto(fila, 2, a.marca(), est);
            texto(fila, 3, a.modelo(), est);
            texto(fila, 4, a.serie(), est);
            texto(fila, 5, a.estado(), est);
            texto(fila, 6, a.sede(), est);
            texto(fila, 7, a.sociedad(), est);
            texto(fila, 8, a.colaborador(), est);
            fecha(fila, 9, a.fechaRegistro(), est);
        }
        cerrarListado(hoja, cols.length, f);
    }

    private void hojaMovimientos(XSSFWorkbook libro, Estilos est, List<MovimientoResponse> movimientos) {
        XSSFSheet hoja = libro.createSheet("Movimientos");
        String[] cols = {"Fecha", "Tipo", "Código patrimonial", "Ticket", "Colaborador origen",
                "Colaborador destino", "Estado anterior", "Estado nuevo", "Registrado por", "Actas"};
        int[] anchos = {18, 18, 20, 9, 28, 28, 18, 18, 26, 26};
        prepararListado(hoja, est, cols, anchos);
        int f = 1;
        for (MovimientoResponse m : movimientos) {
            Row fila = hoja.createRow(f++);
            fecha(fila, 0, m.fecha(), est);
            texto(fila, 1, TIPOS_MOVIMIENTO.getOrDefault(m.tipo(), m.tipo()), est);
            texto(fila, 2, m.codigoPatrimonial(), est);
            numero(fila, 3, m.ticketId() == null ? null : m.ticketId().longValue(), est);
            texto(fila, 4, m.usuarioOrigen(), est);
            texto(fila, 5, m.usuarioDestino(), est);
            texto(fila, 6, m.estadoAnterior(), est);
            texto(fila, 7, m.estadoNuevo(), est);
            texto(fila, 8, m.registradoPor(), est);
            texto(fila, 9, m.actas().stream().map(MovimientoResponse.ActaResumen::codigo)
                    .collect(Collectors.joining(", ")), est);
        }
        cerrarListado(hoja, cols.length, f);
    }

    private void hojaTickets(XSSFWorkbook libro, Estilos est, List<FilaTicket> tickets) {
        XSSFSheet hoja = libro.createSheet("Tickets");
        String[] cols = {"N.°", "Fecha de creación", "Asunto", "Categoría", "Prioridad", "Estado",
                "Solicitante", "Técnico", "Fecha de finalización"};
        int[] anchos = {8, 18, 40, 18, 11, 13, 28, 28, 20};
        prepararListado(hoja, est, cols, anchos);
        int f = 1;
        for (FilaTicket t : tickets) {
            Row fila = hoja.createRow(f++);
            numero(fila, 0, t.id() == null ? null : t.id().longValue(), est);
            fecha(fila, 1, t.fechaCreacion(), est);
            texto(fila, 2, t.asunto(), est);
            texto(fila, 3, t.categoria(), est);
            texto(fila, 4, t.prioridad(), est);
            texto(fila, 5, t.estado(), est);
            texto(fila, 6, t.solicitante(), est);
            texto(fila, 7, t.tecnico(), est);
            fecha(fila, 8, t.fechaFinalizacion(), est);
        }
        cerrarListado(hoja, cols.length, f);
    }

    private void prepararListado(XSSFSheet hoja, Estilos est, String[] cols, int[] anchos) {
        encabezado(hoja, 0, est, cols);
        for (int i = 0; i < anchos.length; i++) hoja.setColumnWidth(i, anchos[i] * 256);
        hoja.createFreezePane(0, 1);
    }

    private void cerrarListado(XSSFSheet hoja, int columnas, int filaSiguiente) {
        hoja.setAutoFilter(new CellRangeAddress(0, Math.max(0, filaSiguiente - 1), 0, columnas - 1));
    }

    // ------------------------------------------------------------------ Celdas y estilos

    private static void celda(Sheet hoja, int f, int c, String valor, CellStyle estilo) {
        Row fila = hoja.getRow(f) != null ? hoja.getRow(f) : hoja.createRow(f);
        Cell cell = fila.createCell(c);
        cell.setCellValue(valor);
        cell.setCellStyle(estilo);
    }

    private static void encabezado(Sheet hoja, int f, Estilos est, String... cols) {
        Row fila = hoja.createRow(f);
        for (int i = 0; i < cols.length; i++) {
            Cell c = fila.createCell(i);
            c.setCellValue(cols[i]);
            c.setCellStyle(est.encabezado());
        }
    }

    private static void texto(Row fila, int c, String valor, Estilos est) {
        Cell cell = fila.createCell(c);
        cell.setCellValue(valor == null ? "" : valor);
        cell.setCellStyle(est.texto());
    }

    private static void numero(Row fila, int c, Long valor, Estilos est) {
        Cell cell = fila.createCell(c);
        if (valor != null) cell.setCellValue(valor);
        cell.setCellStyle(est.numero());
    }

    private static void fecha(Row fila, int c, LocalDateTime valor, Estilos est) {
        Cell cell = fila.createCell(c);
        if (valor != null) cell.setCellValue(valor);
        cell.setCellStyle(est.fecha());
    }

    private static Estilos estilos(XSSFWorkbook libro) {
        DataFormat formato = libro.createDataFormat();

        XSSFFont negrita = libro.createFont();
        negrita.setBold(true);
        XSSFFont blanca = libro.createFont();
        blanca.setBold(true);
        blanca.setColor(IndexedColors.WHITE.getIndex());
        XSSFFont tituloF = libro.createFont();
        tituloF.setBold(true);
        tituloF.setFontHeightInPoints((short) 14);
        tituloF.setColor(new XSSFColor(new byte[]{(byte) 0x1F, (byte) 0x3A, (byte) 0x5F}, null));
        XSSFFont gris = libro.createFont();
        gris.setItalic(true);
        gris.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
        XSSFFont verde = libro.createFont();
        verde.setBold(true);
        verde.setColor(new XSSFColor(new byte[]{(byte) 0x1E, (byte) 0x7A, (byte) 0x46}, null));
        XSSFFont roja = libro.createFont();
        roja.setBold(true);
        roja.setColor(new XSSFColor(new byte[]{(byte) 0xB9, (byte) 0x1C, (byte) 0x1C}, null));

        XSSFCellStyle titulo = libro.createCellStyle();
        titulo.setFont(tituloF);
        XSSFCellStyle subtitulo = libro.createCellStyle();
        subtitulo.setFont(gris);
        XSSFCellStyle seccion = libro.createCellStyle();
        seccion.setFont(negrita);

        XSSFCellStyle encabezado = libro.createCellStyle();
        encabezado.setFont(blanca);
        encabezado.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 0x1F, (byte) 0x3A, (byte) 0x5F}, null));
        encabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        encabezado.setVerticalAlignment(VerticalAlignment.CENTER);
        bordes(encabezado);

        XSSFCellStyle texto = libro.createCellStyle();
        texto.setVerticalAlignment(VerticalAlignment.TOP);
        bordes(texto);
        XSSFCellStyle numero = libro.createCellStyle();
        numero.cloneStyleFrom(texto);
        numero.setDataFormat(formato.getFormat("0"));
        XSSFCellStyle fecha = libro.createCellStyle();
        fecha.cloneStyleFrom(texto);
        fecha.setDataFormat(formato.getFormat("dd/mm/yyyy hh:mm"));
        XSSFCellStyle cumple = libro.createCellStyle();
        cumple.cloneStyleFrom(texto);
        cumple.setFont(verde);
        XSSFCellStyle noCumple = libro.createCellStyle();
        noCumple.cloneStyleFrom(texto);
        noCumple.setFont(roja);

        return new Estilos(titulo, subtitulo, encabezado, texto, numero, fecha, seccion, cumple, noCumple);
    }

    private static void bordes(CellStyle s) {
        s.setBorderTop(BorderStyle.THIN);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBorderLeft(BorderStyle.THIN);
        s.setBorderRight(BorderStyle.THIN);
        short gris = IndexedColors.GREY_25_PERCENT.getIndex();
        s.setTopBorderColor(gris);
        s.setBottomBorderColor(gris);
        s.setLeftBorderColor(gris);
        s.setRightBorderColor(gris);
    }
}

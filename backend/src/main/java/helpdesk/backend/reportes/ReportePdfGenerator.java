package helpdesk.backend.reportes;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import helpdesk.backend.services.ReporteService.Conteo;
import helpdesk.backend.services.ReporteService.Exportacion;
import helpdesk.backend.services.ReporteService.FilaActivo;
import helpdesk.backend.services.ReporteService.Kpi;
import helpdesk.backend.services.ReporteService.Resumen;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Exporta el reporte de inventario a PDF con OpenPDF (la misma libreria de las actas).
 *
 * Pagina 1: indicadores de inventario, graficos estadisticos (activos por categoria,
 * por estado y tickets por estado) y tabla de KPI/SLA. Paginas siguientes: listado
 * de activos con su estado, sede y colaborador.
 */
@Component
public class ReportePdfGenerator {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final Color AZUL = new Color(0x1F, 0x3A, 0x5F);
    private static final Color GRIS_FONDO = new Color(0xF3, 0xF4, 0xF6);
    private static final Color GRIS_BORDE = new Color(0xD1, 0xD5, 0xDB);
    private static final Color GRIS_TEXTO = new Color(0x6B, 0x72, 0x80);
    private static final Color VERDE = new Color(0x1E, 0x7A, 0x46);
    private static final Color ROJO_TEXTO = new Color(0xB9, 0x1C, 0x1C);
    /** Paleta de los graficos de barras. */
    private static final Color[] PALETA = {
            new Color(0x2F, 0x6F, 0xB0), new Color(0xE3, 0x19, 0x2D), new Color(0x1F, 0x9D, 0x8B),
            new Color(0xF5, 0x9E, 0x0B), new Color(0x7C, 0x3A, 0xED), new Color(0x64, 0x74, 0x8B),
            new Color(0xDB, 0x27, 0x77), new Color(0x0E, 0x74, 0x90)};

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, AZUL);
    private static final Font SUBTITULO = FontFactory.getFont(FontFactory.HELVETICA, 9, GRIS_TEXTO);
    private static final Font SECCION = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, AZUL);
    private static final Font ENCABEZADO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
    private static final Font CELDA = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
    private static final Font CELDA_GRIS = FontFactory.getFont(FontFactory.HELVETICA, 7, GRIS_TEXTO);
    private static final Font CUMPLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, VERDE);
    private static final Font NO_CUMPLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, ROJO_TEXTO);
    private static final Font STAT_VALOR = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, AZUL);
    private static final Font STAT_LABEL = FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS_TEXTO);

    public byte[] generar(Exportacion e) {
        Resumen r = e.resumen();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 32, 32, 30, 36);
        try {
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new PiePagina(e.generado()));
            doc.addTitle("Reporte de inventario y KPI");
            doc.open();

            doc.add(new Paragraph("Reporte de inventario y KPI", TITULO));
            Paragraph sub = new Paragraph("Sistema Helpdesk y Gestión de Activos de TI  ·  Sede: " + r.sede()
                    + "  ·  Periodo: últimos " + r.dias() + " días (desde " + r.desde().format(FECHA) + ")"
                    + "  ·  Generado: " + e.generado().format(FECHA_HORA), SUBTITULO);
            sub.setSpacingAfter(10);
            doc.add(sub);

            doc.add(tarjetas(r.inventario()));
            doc.add(graficos(writer, r));

            Paragraph tk = new Paragraph("Indicadores clave (KPI) y SLA", SECCION);
            tk.setSpacingBefore(8);
            tk.setSpacingAfter(4);
            doc.add(tk);
            doc.add(tablaKpi(r.kpis()));

            doc.newPage();
            Paragraph ta = new Paragraph("Listado de activos (" + e.activos().size() + ")", SECCION);
            ta.setSpacingAfter(4);
            doc.add(ta);
            doc.add(tablaActivos(e.activos()));

            doc.close();
            return out.toByteArray();
        } catch (DocumentException | IOException ex) {
            throw new UncheckedIOException("No se pudo generar el PDF del reporte",
                    ex instanceof IOException io ? io : new IOException(ex));
        }
    }

    // ------------------------------------------------------------------ Bloques

    private PdfPTable tarjetas(Map<String, Long> inv) {
        PdfPTable t = new PdfPTable(5);
        t.setWidthPercentage(100);
        t.setSpacingAfter(10);
        tarjeta(t, inv.get("total"), "Activos vigentes");
        tarjeta(t, inv.get("asignados"), "Asignados");
        tarjeta(t, inv.get("disponibles"), "Disponibles");
        tarjeta(t, inv.get("mantenimiento"), "En mantenimiento");
        tarjeta(t, inv.get("registradosEnPeriodo"), "Registrados en el periodo");
        return t;
    }

    private void tarjeta(PdfPTable t, Long valor, String etiqueta) {
        PdfPCell c = new PdfPCell();
        c.setBorderColor(GRIS_BORDE);
        c.setPadding(8);
        c.setBackgroundColor(GRIS_FONDO);
        Paragraph v = new Paragraph(String.valueOf(valor == null ? 0 : valor), STAT_VALOR);
        c.addElement(v);
        c.addElement(new Paragraph(etiqueta, STAT_LABEL));
        t.addCell(c);
    }

    private PdfPTable graficos(PdfWriter writer, Resumen r) throws DocumentException, IOException {
        PdfPTable t = new PdfPTable(3);
        t.setWidthPercentage(100);
        List<Conteo> tickets = r.tickets().entrySet().stream()
                .map(it -> new Conteo(it.getKey(), it.getValue())).toList();
        t.addCell(celdaGrafico(writer, "Activos vigentes por categoría", r.porCategoria()));
        t.addCell(celdaGrafico(writer, "Activos por estado", r.porEstado()));
        t.addCell(celdaGrafico(writer, "Tickets del periodo por estado", tickets));
        return t;
    }

    /** Grafico de barras horizontales dibujado sobre una plantilla PDF (vectorial). */
    private PdfPCell celdaGrafico(PdfWriter writer, String titulo, List<Conteo> datos) throws DocumentException, IOException {
        float ancho = 245, alto = 170;
        PdfTemplate tpl = writer.getDirectContent().createTemplate(ancho, alto);
        BaseFont normal = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
        BaseFont negrita = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);

        texto(tpl, negrita, 9, AZUL, titulo, 0, alto - 11, PdfContentByte.ALIGN_LEFT);
        List<Conteo> filas = datos.stream().limit(8).toList();
        if (filas.isEmpty() || filas.stream().allMatch(c -> c.cantidad() == 0)) {
            texto(tpl, normal, 8, GRIS_TEXTO, "Sin datos en el periodo", ancho / 2, alto / 2, PdfContentByte.ALIGN_CENTER);
        } else {
            long max = filas.stream().mapToLong(Conteo::cantidad).max().orElse(1);
            float etiqueta = 92, inicioBarras = etiqueta + 4, anchoBarras = ancho - inicioBarras - 22;
            float alturaFila = Math.min(18, (alto - 24) / filas.size());
            float y = alto - 22 - alturaFila;
            for (int i = 0; i < filas.size(); i++) {
                Conteo c = filas.get(i);
                float largo = max == 0 ? 0 : anchoBarras * c.cantidad() / max;
                texto(tpl, normal, 7.5f, Color.DARK_GRAY, recortar(c.nombre(), 22), etiqueta, y + alturaFila * 0.3f,
                        PdfContentByte.ALIGN_RIGHT);
                tpl.setColorFill(PALETA[i % PALETA.length]);
                tpl.rectangle(inicioBarras, y + 2, Math.max(largo, 0.5f), alturaFila - 5);
                tpl.fill();
                texto(tpl, negrita, 7.5f, Color.DARK_GRAY, String.valueOf(c.cantidad()), inicioBarras + largo + 3,
                        y + alturaFila * 0.3f, PdfContentByte.ALIGN_LEFT);
                y -= alturaFila;
            }
            // eje vertical
            tpl.setColorStroke(GRIS_BORDE);
            tpl.setLineWidth(0.6f);
            tpl.moveTo(inicioBarras, alto - 22);
            tpl.lineTo(inicioBarras, y + alturaFila);
            tpl.stroke();
        }
        PdfPCell celda = new PdfPCell(Image.getInstance(tpl));
        celda.setBorderColor(GRIS_BORDE);
        celda.setPadding(8);
        return celda;
    }

    private PdfPTable tablaKpi(List<Kpi> kpis) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{30, 10, 9, 9, 42});
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (String h : new String[]{"Indicador", "Valor", "Meta", "Estado", "Cálculo"}) t.addCell(encabezado(h));
        for (Kpi k : kpis) {
            boolean sinDatos = "—".equals(k.valor());
            t.addCell(celda(k.nombre(), CELDA));
            t.addCell(celda(k.valor(), CELDA));
            t.addCell(celda(k.meta(), CELDA));
            t.addCell(celda(sinDatos ? "Sin datos" : k.cumple() ? "Cumple" : "No cumple",
                    sinDatos ? CELDA : k.cumple() ? CUMPLE : NO_CUMPLE));
            t.addCell(celda(k.calculo(), CELDA_GRIS));
        }
        return t;
    }

    private PdfPTable tablaActivos(List<FilaActivo> activos) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{11, 11, 9, 13, 12, 11, 11, 15, 8});
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (String h : new String[]{"Código", "Categoría", "Marca", "Modelo", "N.° de serie", "Estado",
                "Sede", "Colaborador", "Registro"}) {
            t.addCell(encabezado(h));
        }
        int i = 0;
        for (FilaActivo a : activos) {
            Color fondo = (i++ % 2 == 1) ? GRIS_FONDO : Color.WHITE;
            for (String v : new String[]{a.codigo(), a.categoria(), a.marca(), a.modelo(), a.serie(), a.estado(),
                    a.sede(), a.colaborador(), a.fechaRegistro() == null ? "" : a.fechaRegistro().format(FECHA)}) {
                PdfPCell c = celda(v, CELDA);
                c.setBackgroundColor(fondo);
                t.addCell(c);
            }
        }
        if (activos.isEmpty()) {
            PdfPCell c = celda("No hay activos registrados.", CELDA_GRIS);
            c.setColspan(9);
            t.addCell(c);
        }
        return t;
    }

    // ------------------------------------------------------------------ Utilidades

    private static PdfPCell encabezado(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, ENCABEZADO));
        c.setBackgroundColor(AZUL);
        c.setBorderColor(AZUL);
        c.setPadding(4);
        return c;
    }

    private static PdfPCell celda(String texto, Font fuente) {
        PdfPCell c = new PdfPCell(new Phrase(compatible(texto), fuente));
        c.setBorderColor(GRIS_BORDE);
        c.setPadding(4);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private static void texto(PdfTemplate tpl, BaseFont fuente, float tamano, Color color, String texto,
                              float x, float y, int alineacion) {
        tpl.beginText();
        tpl.setFontAndSize(fuente, tamano);
        tpl.setColorFill(color);
        tpl.showTextAligned(alineacion, compatible(texto), x, y, 0);
        tpl.endText();
    }

    /** Las fuentes estandar del PDF no tienen "≤" ni "≥": se escriben como "<=" y ">=". */
    static String compatible(String s) {
        if (s == null) return "";
        return s.replace("≤", "<=").replace("≥", ">=");
    }

    private static String recortar(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    /** Pie de pagina: numero de pagina y fecha de generacion. */
    private static final class PiePagina extends PdfPageEventHelper {
        private final String generado;

        PiePagina(LocalDateTime generado) {
            this.generado = generado.format(FECHA_HORA);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            Rectangle p = document.getPageSize();
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_LEFT,
                    new Phrase("Helpdesk TI – Terpel Perú · Reporte generado el " + generado, CELDA_GRIS),
                    document.leftMargin(), 20, 0);
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("Página " + writer.getPageNumber(), CELDA_GRIS),
                    p.getWidth() - document.rightMargin(), 20, 0);
        }
    }
}

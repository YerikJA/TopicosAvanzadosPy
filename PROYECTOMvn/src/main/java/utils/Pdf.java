package utils;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import model.Alumno;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Reporte PDF de los alumnos que se ven en la tabla.
 *
 * Solo ESCRIBE el archivo; no muestra ventanas. Así se puede llamar desde un
 * SwingWorker (otro hilo) y la ventana avisa al terminar.
 *
 * @author yerik
 */
public class Pdf
{

    private static final Color OSCURO = new Color(0x08292D);
    private static final Color ALTERNO = new Color(0xF4F9FA);

    /**
     * Genera el PDF en la carpeta Documentos del usuario (o en su carpeta
     * personal si no hay Documentos).
     *
     * @param lista alumnos en el orden de la tabla
     * @param filtros texto con los filtros aplicados (va en el encabezado)
     * @return el archivo creado
     */
    public static File generarPdf(List<Alumno> lista, String filtros) throws DocumentException, IOException
    {
        File carpeta = new File(System.getProperty("user.home"), "Documents");
        if (!carpeta.isDirectory())
        {
            carpeta = new File(System.getProperty("user.home"));
        }
        String fecha = new SimpleDateFormat("yyyy-MM-dd_HHmm").format(new Date());
        File archivo = new File(carpeta, "ReporteAlumnos_" + fecha + ".pdf");

        // 1. Instanciar el documento (tamaño carta, horizontal: cabe la carrera completa)
        Document documento = new Document(PageSize.LETTER.rotate(), 36, 36, 36, 36);
        try
        {
            // 2. El "tubo" (FileOutputStream) guarda el archivo en la PC.
            //    Lo cierra documento.close(), por eso no va en un try-with-resources.
            PdfWriter.getInstance(documento, new FileOutputStream(archivo));
            documento.open();

            Font fTitulo = new Font(Font.HELVETICA, 18, Font.BOLD, OSCURO);
            Font fSub = new Font(Font.HELVETICA, 10, Font.NORMAL, Color.DARK_GRAY);
            Font fEncabezado = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
            Font fCelda = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.BLACK);

            Paragraph titulo = new Paragraph("Reporte de Alumnos", fTitulo);
            titulo.setAlignment(Element.ALIGN_CENTER);
            documento.add(titulo);
            Paragraph sub = new Paragraph(filtros + "   ·   " + lista.size() + " alumno(s)   ·   Generado el "
                    + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()), fSub);
            sub.setAlignment(Element.ALIGN_CENTER);
            sub.setSpacingAfter(14);
            documento.add(sub);

            // 3. Tabla de 7 columnas
            String[] columnas =
            {
                "No. control", "Nombre", "Carrera", "Sem.", "Promedio", "Correo", "Domicilio"
            };
            PdfPTable tabla = new PdfPTable(columnas.length);
            tabla.setWidthPercentage(100);
            tabla.setWidths(new float[]
            {
                9, 19, 20, 5, 7, 18, 22
            });
            tabla.setHeaderRows(1); // el encabezado se repite en cada hoja

            for (String c : columnas)
            {
                PdfPCell celda = new PdfPCell(new Phrase(c, fEncabezado));
                celda.setBackgroundColor(OSCURO);
                celda.setPadding(6);
                tabla.addCell(celda);
            }

            // 4. Un renglón por alumno (renglones alternados para leerlo fácil)
            int fila = 0;
            for (Alumno a : lista)
            {
                Color fondo = (fila++ % 2 == 0) ? Color.WHITE : ALTERNO;
                celda(tabla, a.getNo_control(), fCelda, fondo, Element.ALIGN_LEFT);
                celda(tabla, a.getNombre(), fCelda, fondo, Element.ALIGN_LEFT);
                celda(tabla, a.getCarerra() == null ? "" : a.getCarerra().getNombre(), fCelda, fondo, Element.ALIGN_LEFT);
                celda(tabla, a.getSemestre() + "°", fCelda, fondo, Element.ALIGN_CENTER);
                celda(tabla, String.format(Locale.US, "%.2f", a.getPromedio()), fCelda, fondo, Element.ALIGN_RIGHT);
                celda(tabla, a.getCorreo(), fCelda, fondo, Element.ALIGN_LEFT);
                celda(tabla, a.getDomicilio() == null ? "" : a.getDomicilio().toString(), fCelda, fondo, Element.ALIGN_LEFT);
            }

            documento.add(tabla);
        } finally
        {
            // 5. Cerrar el documento (obligatorio para que se guarde completo)
            if (documento.isOpen())
            {
                documento.close();
            }
        }
        return archivo;
    }

    private static void celda(PdfPTable tabla, String texto, Font f, Color fondo, int alineacion)
    {
        PdfPCell c = new PdfPCell(new Phrase(texto == null ? "" : texto, f));
        c.setBackgroundColor(fondo);
        c.setPadding(5);
        c.setHorizontalAlignment(alineacion);
        tabla.addCell(c);
    }
}

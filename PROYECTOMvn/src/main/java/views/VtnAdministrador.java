package views;

import com.toedter.calendar.JDateChooser;
import controller.*;
import estilos.Estilos;
import exception.AppException;
import java.awt.*;
import java.awt.event.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List; // java.awt también tiene una List
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.event.*;
import javax.swing.table.*;
import javax.swing.text.*;
import model.*;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.slf4j.*;
import utils.Pdf;

/**
 * Ventana principal de administración de alumnos (diseño "lista + detalle").
 * Es la ÚNICA ventana mientras se trabaja: el alta y la edición son paneles
 * (PnlAlumno, PnlEdicion) que se ponen en el lugar de la tabla.
 *
 * El diseño está en VtnAdministrador.form (ábrelo con el diseñador de
 * NetBeans). Barra superior: ALUMNOS [Nuevo alumno] | ... [Reporte PDF]
 * [Regresar]; Editar y Dar de baja están en la ficha de la derecha.
 *
 * Todo el CRUD se hace desde una sola pantalla:
 * - Consulta: tabla con filtros (se actualiza mientras escribes) y ficha del
 * alumno a la derecha.
 * - Alta: botón "Nuevo alumno" (Ctrl+N) abre PnlAlumno (3 pasos) en la misma
 * ventana.
 * - Edición: botón "Editar", doble clic o Enter sobre la tabla abre PnlEdicion
 * en la misma ventana; la ficha de la derecha sigue mostrando cómo está
 * guardado el alumno, para comparar.
 * - Baja: botón "Dar de baja" o tecla Supr, con confirmación (baja lógica).
 *
 * HILOS: todo lo que va a la base de datos (cargar, guardar, dar de baja) y el
 * PDF corre en un SwingWorker. Mientras tanto la ventana sigue respondiendo y
 * se muestra "Cargando..." / "Guardando...". Los filtros NO van a la base: se
 * aplican sobre la lista ya cargada, por eso son instantáneos.
 */
public class VtnAdministrador extends javax.swing.JFrame
{

    private static final Logger log = LoggerFactory.getLogger(VtnAdministrador.class);

    // primera opción de los combos: sin filtro (al abrir se ven TODOS los alumnos)
    private static final String TODAS = "Todas";
    private static final SimpleDateFormat FORMATO_FECHA = new SimpleDateFormat("dd/MM/yyyy");

    /** Letra normal de textos y campos (la usan también los .form). */
    static final Font TEXTO = new Font("Segoe UI", Font.PLAIN, 15);
    /** Rojo de los errores y letra del mensaje bajo cada campo (los usan los .form). */
    static final Color ROJO = new Color(0xB42318);
    static final Font FUENTE_ERROR = TEXTO.deriveFont(Font.BOLD, 12.5f);

    // ---------- ESTADO ----------
    private final AlumnoController controllerAdministracion;
    private final CatalogoController catalogo = new CatalogoController();

    private List<ItemCatalogo> carreras = new ArrayList<>();       // catálogo (sin el "Seleccione")
    private List<ItemCatalogo> materiasCatalogo = new ArrayList<>(); // catálogo de materias
    private List<Sexo> sexos = new ArrayList<>();                    // catálogo de sexos
    private List<Alumno> todos = new ArrayList<>();           // alumnos leídos de la base de datos
    private final List<Alumno> visibles = new ArrayList<>();  // alumnos que muestra la tabla
    private boolean cargando = false;         // true mientras se llenan los combos (no filtrar)
    private boolean datosListos = false;      // true cuando ya se leyó la base de datos
    private String alumnoAMostrar = null;     // al cerrar alta/edición: alumno a seleccionar
    private String avisoAlCerrar = null;      // y el mensaje verde que se muestra
    private JPanel formularioActual = null; // PnlAlumno o PnlEdicion abierto (null si no hay)
    private boolean trabajando = false;        // dando de baja o generando PDF (evita doble clic)
    private boolean preguntandoSalida = false; // ya se está preguntando si salir del alta
    private boolean modoFormularioActivo = false; // el área de la tabla muestra el alta o la edición

    private DefaultTableModel modelo;          // modelo de la tabla (definido en el .form)
    private javax.swing.Timer timerEstado;     // borra el aviso verde de abajo

    // qué está mostrando el aviso del centro (decide qué hace su botón)
    private static final int AVISO_SIN_ALUMNOS = 0, AVISO_SIN_RESULTADOS = 1,
            AVISO_CARGANDO = 3, AVISO_ERROR = 4;
    private int modoAviso = AVISO_CARGANDO;

    public VtnAdministrador(AlumnoController controller)
    {
        this.controllerAdministracion = controller;
        initComponents();
        modelo = (DefaultTableModel) tabla.getModel();

        // grande, pero sin salirse de la pantalla (descontando la barra de tareas)
        java.awt.Rectangle pantalla = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1440, pantalla.width), Math.min(900, pantalla.height));

        // al elegir un renglón se muestra la ficha del alumno
        tabla.getSelectionModel().addListSelectionListener(e ->
        {
            if (!e.getValueIsAdjusting())
            {
                mostrarFicha(seleccionado());
            }
        });
        alEscribir(txtBuscar, this::filtroCambiado);
        pintarInactivos();
        configurarAtajos();
        mostrarFicha(null);     // sin alumno elegido: aviso en lugar de la ficha
        cargarDatosIniciales(); // en otro hilo: la ventana aparece de inmediato

        Estilos.estilizarVentana(this); // fondo crema + centrada
        txtBuscar.requestFocusInWindow();
    }

    /** Círculo de color suave donde va el ícono del aviso (código de creación del .form). */
    private JPanel crearCirculo()
    {
        return new JPanel()
        {
            @Override
            protected void paintComponent(java.awt.Graphics g)
            {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Estilos.HOVER_SUAVE);
                g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
    }

    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents()
    {
        java.awt.GridBagConstraints gridBagConstraints;

        pnlNorte = new javax.swing.JPanel();
        pnlBarraAcciones = new javax.swing.JPanel();
        pnlIzqCentrado = new javax.swing.JPanel();
        pnlIzq = new javax.swing.JPanel();
        lblTitulo = new javax.swing.JLabel();
        btnNuevo = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnNuevo);
        pnlSeparador = new javax.swing.JPanel();
        pnlLineaSeparador = new javax.swing.JPanel();
        pnlDerCentrado = new javax.swing.JPanel();
        pnlDer = new javax.swing.JPanel();
        btnPdf = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnPdf);
        btnRegresar = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnRegresar);
        pnlFiltros = new javax.swing.JPanel();
        lblBuscar = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblBuscar);
        txtBuscar = campoTexto("Nombre, No. de control o correo", 22);
        estilos.Estilos.estilizarCampo(txtBuscar);
        pnlDivisor = new javax.swing.JPanel();
        lblFiltrarPor = new javax.swing.JLabel();
        lblCarrera = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblCarrera);
        cmbCarrera = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbCarrera); // letra normal y "Elige..." en gris
        lblMateria = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblMateria);
        cmbMateria = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbMateria); // letra normal y "Elige..." en gris
        lblPromedio = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblPromedio);
        spMin = new javax.swing.JSpinner();
        lblA = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblA);
        spMax = new javax.swing.JSpinner();
        btnLimpiar = new javax.swing.JButton();
        pnlCentro = new javax.swing.JPanel();
        pnlAvisoBase = new javax.swing.JPanel();
        lblAvisoBase = new javax.swing.JLabel();
        pnlRevisar = new javax.swing.JPanel();
        btnRevisar = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnRevisar);
        pnlTarjetaTabla = new javax.swing.JPanel();
        estilos.Estilos.estilizarPanelConSombra(pnlTarjetaTabla); // borde negro y sombra
        areaTabla = new javax.swing.JPanel();
        scrollTabla = new javax.swing.JScrollPane();
        tabla = new javax.swing.JTable();
        estilos.Estilos.estilizarTabla(tabla); // encabezado negro y selección turquesa
        pnlAviso = new javax.swing.JPanel();
        pnlCirculoAviso = crearCirculo();
        lblAvisoIcono = new javax.swing.JLabel();
        lblAvisoTitulo = new javax.swing.JLabel();
        lblAvisoTexto = new javax.swing.JLabel();
        pnlBotonesAviso = new javax.swing.JPanel();
        btnAviso = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnAviso);
        btnAviso2 = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnAviso2);
        lblAvisoAtajo = new javax.swing.JLabel();
        pnlContenedorFormulario = new javax.swing.JPanel();
        pnlTarjetaFicha = new javax.swing.JPanel();
        estilos.Estilos.estilizarPanelConSombra(pnlTarjetaFicha);
        areaFicha = new javax.swing.JPanel();
        pnlDatosFicha = new javax.swing.JPanel();
        lblFichaGuardada = new javax.swing.JLabel();
        scrollFicha = new javax.swing.JScrollPane();
        pnlFicha = new views.VtnAdministrador.PanelAjustable();
        pnlCabecera = new javax.swing.JPanel();
        pnlIdentidadFicha = new javax.swing.JPanel();
        lblFNombre = new javax.swing.JLabel();
        pnlControlFicha = new javax.swing.JPanel();
        lblFControl = new javax.swing.JLabel();
        pnlEstatus = new javax.swing.JPanel();
        lblFEstatus = new javax.swing.JLabel();
        pnlPromArriba = new javax.swing.JPanel();
        pnlPromBox = new javax.swing.JPanel();
        lblFPromedio = new javax.swing.JLabel();
        lblTitPromedio = new javax.swing.JLabel();
        pnlDatoCarrera = new javax.swing.JPanel();
        lblTitCarrera = new javax.swing.JLabel();
        lblFCarrera = new javax.swing.JLabel();
        pnlDosColumnas = new javax.swing.JPanel();
        pnlDatoSemestre = new javax.swing.JPanel();
        lblTitSemestre = new javax.swing.JLabel();
        lblFSemestre = new javax.swing.JLabel();
        pnlDatoSexo = new javax.swing.JPanel();
        lblTitSexo = new javax.swing.JLabel();
        lblFSexo = new javax.swing.JLabel();
        pnlDatoCorreo = new javax.swing.JPanel();
        lblTitCorreo = new javax.swing.JLabel();
        lblFCorreo = new javax.swing.JLabel();
        pnlDatoNacimiento = new javax.swing.JPanel();
        lblTitNacimiento = new javax.swing.JLabel();
        lblFFecha = new javax.swing.JLabel();
        pnlDatoDomicilio = new javax.swing.JPanel();
        lblTitDomicilio = new javax.swing.JLabel();
        lblFDomicilio = new javax.swing.JLabel();
        pnlDatoMaterias = new javax.swing.JPanel();
        lblTitMaterias = new javax.swing.JLabel();
        txtFMaterias = new javax.swing.JTextArea();
        rellenoFicha = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        accionesFicha = new javax.swing.JPanel();
        btnFEditar = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnFEditar);
        btnFBaja = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnFBaja);
        pnlFichaVacia = new javax.swing.JPanel();
        lblVaciaIcono = new javax.swing.JLabel();
        lblVaciaTitulo = new javax.swing.JLabel();
        lblVaciaTexto = new javax.swing.JLabel();
        pnlGuia = new javax.swing.JPanel();
        lblGuiaTitulo = new javax.swing.JLabel();
        lblGuiaPaso1 = new javax.swing.JLabel();
        lblGuiaPaso2 = new javax.swing.JLabel();
        lblGuiaPaso3 = new javax.swing.JLabel();
        rellenoGuia = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        lblGuiaTeclas = new javax.swing.JLabel();
        pnlBarraEstado = new javax.swing.JPanel();
        lblContador = new javax.swing.JLabel();
        lblEstado = new javax.swing.JLabel();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Administración de alumnos");
        setMinimumSize(new java.awt.Dimension(1100, 620));

        pnlNorte.setLayout(new java.awt.BorderLayout());

        pnlBarraAcciones.setBackground(estilos.Estilos.AZUL_OSCURO);
        pnlBarraAcciones.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 20, 12, 20));
        pnlBarraAcciones.setLayout(new java.awt.BorderLayout());

        pnlIzqCentrado.setOpaque(false);
        pnlIzqCentrado.setLayout(new java.awt.GridBagLayout());

        pnlIzq.setOpaque(false);
        pnlIzq.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 0));

        lblTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 40));
        lblTitulo.setForeground(java.awt.Color.WHITE);
        lblTitulo.setText("ALUMNOS");
        lblTitulo.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 14));
        pnlIzq.add(lblTitulo);

        btnNuevo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 20));
        btnNuevo.setIconTextGap(8);
        btnNuevo.setText("Nuevo alumno");
        btnNuevo.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        btnNuevo.setToolTipText("Registrar un alumno nuevo (Ctrl+N)");
        btnNuevo.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnNuevoActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnNuevo, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.USER_PLUS, 18);
        pnlIzq.add(btnNuevo);

        pnlSeparador.setOpaque(false);
        pnlSeparador.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 6, 4));

        pnlLineaSeparador.setBackground(new java.awt.Color(0x2E5A60));
        pnlLineaSeparador.setPreferredSize(new java.awt.Dimension(2, 30));
        pnlSeparador.add(pnlLineaSeparador);
        pnlIzq.add(pnlSeparador);
        gridBagConstraints = new java.awt.GridBagConstraints();
        pnlIzqCentrado.add(pnlIzq, gridBagConstraints);
        pnlBarraAcciones.add(pnlIzqCentrado, java.awt.BorderLayout.WEST);

        pnlDerCentrado.setOpaque(false);
        pnlDerCentrado.setLayout(new java.awt.GridBagLayout());

        pnlDer.setOpaque(false);
        pnlDer.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));

        btnPdf.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 20));
        btnPdf.setIconTextGap(8);
        btnPdf.setText("Reporte PDF");
        btnPdf.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        btnPdf.setToolTipText("Generar PDF con los alumnos que se ven en la tabla");
        btnPdf.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnPdfActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnPdf, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.FILE_PDF, 18);
        pnlDer.add(btnPdf);

        btnRegresar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 20));
        btnRegresar.setIconTextGap(8);
        btnRegresar.setText("Regresar");
        btnRegresar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        btnRegresar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnRegresarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnRegresar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ARROW_LEFT, 18);
        pnlDer.add(btnRegresar);
        gridBagConstraints = new java.awt.GridBagConstraints();
        pnlDerCentrado.add(pnlDer, gridBagConstraints);
        pnlBarraAcciones.add(pnlDerCentrado, java.awt.BorderLayout.EAST);
        pnlNorte.add(pnlBarraAcciones, java.awt.BorderLayout.NORTH);

        pnlFiltros.setBackground(estilos.Estilos.CREMA_CLARO);
        pnlFiltros.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 2, 0, estilos.Estilos.NEGRO), javax.swing.BorderFactory.createEmptyBorder(0, 14, 0, 14)));
        pnlFiltros.setLayout(new java.awt.GridBagLayout());

        lblBuscar.setText("BUSCAR");
        estilos.Estilos.icono(lblBuscar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.SEARCH, 16);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblBuscar, gridBagConstraints);

        txtBuscar.setFont(views.VtnAdministrador.TEXTO);
        txtBuscar.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtBuscar.setToolTipText("Escribe un nombre, un No. de control o un correo (Ctrl+F)");
        txtBuscar.setMinimumSize(new java.awt.Dimension(150, txtBuscar.getPreferredSize().height));
        txtBuscar.setPreferredSize(new java.awt.Dimension(220, txtBuscar.getPreferredSize().height));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(txtBuscar, gridBagConstraints);

        pnlDivisor.setBackground(estilos.Estilos.AZUL_SUAVE);
        pnlDivisor.setMinimumSize(new java.awt.Dimension(1, 28));
        pnlDivisor.setPreferredSize(new java.awt.Dimension(1, 28));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(pnlDivisor, gridBagConstraints);

        lblFiltrarPor.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblFiltrarPor.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblFiltrarPor.setText("Filtrar por");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblFiltrarPor, gridBagConstraints);

        lblCarrera.setText("CARRERA");
        estilos.Estilos.icono(lblCarrera, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.BOOK, 16);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblCarrera, gridBagConstraints);

        cmbCarrera.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                cmbCarreraActionPerformed(evt);
            }
        });
        cmbCarrera.setPreferredSize(new java.awt.Dimension(180, cmbCarrera.getPreferredSize().height));
        cmbCarrera.setMinimumSize(new java.awt.Dimension(110, cmbCarrera.getPreferredSize().height));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(cmbCarrera, gridBagConstraints);

        lblMateria.setText("MATERIA");
        estilos.Estilos.icono(lblMateria, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.GRADUATION_CAP, 16);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblMateria, gridBagConstraints);

        cmbMateria.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                cmbMateriaActionPerformed(evt);
            }
        });
        cmbMateria.setPreferredSize(new java.awt.Dimension(180, cmbMateria.getPreferredSize().height));
        cmbMateria.setMinimumSize(new java.awt.Dimension(100, cmbMateria.getPreferredSize().height));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 7;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(cmbMateria, gridBagConstraints);

        lblPromedio.setText("PROMEDIO");
        estilos.Estilos.icono(lblPromedio, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.CHART_LINE, 16);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 8;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblPromedio, gridBagConstraints);

        spMin.setModel(new javax.swing.SpinnerNumberModel(0.0, 0.0, 10.0, 0.5));
        spMin.setToolTipText("Promedio mínimo (0 a 10)");
        spMin.addChangeListener(new javax.swing.event.ChangeListener()
        {
            public void stateChanged(javax.swing.event.ChangeEvent evt)
            {
                spMinStateChanged(evt);
            }
        });
        estilos.Estilos.estilizarSpinner(spMin);
        spMin.setPreferredSize(new java.awt.Dimension(72, spMin.getPreferredSize().height));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 9;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(spMin, gridBagConstraints);

        lblA.setText("A");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 10;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(lblA, gridBagConstraints);

        spMax.setModel(new javax.swing.SpinnerNumberModel(10.0, 0.0, 10.0, 0.5));
        spMax.setToolTipText("Promedio máximo (0 a 10)");
        spMax.addChangeListener(new javax.swing.event.ChangeListener()
        {
            public void stateChanged(javax.swing.event.ChangeEvent evt)
            {
                spMaxStateChanged(evt);
            }
        });
        estilos.Estilos.estilizarSpinner(spMax);
        spMax.setPreferredSize(new java.awt.Dimension(72, spMax.getPreferredSize().height));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 11;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(spMax, gridBagConstraints);

        btnLimpiar.setFont(views.VtnAdministrador.TEXTO.deriveFont(java.util.Map.of(java.awt.font.TextAttribute.SIZE, 14f, java.awt.font.TextAttribute.UNDERLINE, java.awt.font.TextAttribute.UNDERLINE_ON)));
        btnLimpiar.setForeground(estilos.Estilos.AZUL);
        btnLimpiar.setText("Limpiar");
        btnLimpiar.setToolTipText("Quitar todos los filtros");
        btnLimpiar.setBorderPainted(false);
        btnLimpiar.setContentAreaFilled(false);
        btnLimpiar.setFocusPainted(false);
        btnLimpiar.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        btnLimpiar.setMargin(new java.awt.Insets(0, 0, 0, 0));
        btnLimpiar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnLimpiarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnLimpiar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.BROOM, 14);
        btnLimpiar.setMinimumSize(btnLimpiar.getPreferredSize()); // que nunca se corte
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 12;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 5, 12, 5);
        pnlFiltros.add(btnLimpiar, gridBagConstraints);
        pnlNorte.add(pnlFiltros, java.awt.BorderLayout.SOUTH);
        getContentPane().add(pnlNorte, java.awt.BorderLayout.NORTH);

        pnlCentro.setOpaque(false);
        pnlCentro.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 16, 12, 16));
        pnlCentro.setLayout(new java.awt.BorderLayout(14, 0));

        pnlAvisoBase.setBackground(new java.awt.Color(0xFFF4DB));
        pnlAvisoBase.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 12, 0), javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0xC27C0E), 2)), javax.swing.BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        pnlAvisoBase.setVisible(false); // solo aparece si a la base le falta algo
        pnlAvisoBase.setLayout(new java.awt.BorderLayout(12, 0));

        lblAvisoBase.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblAvisoBase.setForeground(new java.awt.Color(0xC27C0E));
        lblAvisoBase.setIconTextGap(10);
        estilos.Estilos.icono(lblAvisoBase, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.EXCLAMATION_TRIANGLE, 18);
        lblAvisoBase.setForeground(new java.awt.Color(0x5C3A00)); // y el texto, café oscuro (se lee mejor)
        pnlAvisoBase.add(lblAvisoBase, java.awt.BorderLayout.CENTER);

        pnlRevisar.setOpaque(false);
        pnlRevisar.setLayout(new java.awt.GridBagLayout());

        btnRevisar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        btnRevisar.setIconTextGap(8);
        btnRevisar.setText("Ya lo ejecuté: revisar de nuevo");
        btnRevisar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        btnRevisar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnRevisarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnRevisar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.REDO, 14);
        gridBagConstraints = new java.awt.GridBagConstraints();
        pnlRevisar.add(btnRevisar, gridBagConstraints);
        pnlAvisoBase.add(pnlRevisar, java.awt.BorderLayout.EAST);
        pnlCentro.add(pnlAvisoBase, java.awt.BorderLayout.NORTH);

        pnlTarjetaTabla.setLayout(new java.awt.BorderLayout());

        areaTabla.setOpaque(false);
        areaTabla.setLayout(new java.awt.CardLayout());

        scrollTabla.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scrollTabla.getViewport().setBackground(estilos.Estilos.CREMA_CLARO);

        tabla.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][]
            {

            },
            new String []
            {
                "No. control", "Nombre", "Carrera", "Semestre", "Promedio"
            }
        )
        {
            Class[] types = new Class []
            {
                java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.Integer.class, java.lang.Double.class
            };
            boolean[] canEdit = new boolean []
            {
                false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex)
            {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex)
            {
                return canEdit [columnIndex];
            }
        });
        tabla.setAutoCreateRowSorter(true);
        tabla.setFont(views.VtnAdministrador.TEXTO);
        tabla.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        tabla.setFillsViewportHeight(true);
        tabla.setRowHeight(40);
        tabla.setShowVerticalLines(false);
        tabla.setGridColor(new java.awt.Color(0xE3EEEE));
        tabla.setIntercellSpacing(new java.awt.Dimension(0, 1));
        tabla.addMouseListener(new java.awt.event.MouseAdapter()
        {
            public void mouseClicked(java.awt.event.MouseEvent evt)
            {
                tablaMouseClicked(evt);
            }
        });
        tabla.getTableHeader().setReorderingAllowed(false);
        tabla.getTableHeader().setPreferredSize(new java.awt.Dimension(0, 40));
        tabla.getTableHeader().setToolTipText("Clic en un encabezado para ordenar");
        scrollTabla.setViewportView(tabla);
        if (tabla.getColumnModel().getColumnCount() > 0)
        {
            tabla.getColumnModel().getColumn(0).setPreferredWidth(110);
            tabla.getColumnModel().getColumn(0).setCellRenderer(new views.VtnAdministrador.CeldaTabla(views.VtnAdministrador.CeldaTabla.TEXTO));
            tabla.getColumnModel().getColumn(1).setPreferredWidth(250);
            tabla.getColumnModel().getColumn(1).setCellRenderer(new views.VtnAdministrador.CeldaTabla(views.VtnAdministrador.CeldaTabla.TEXTO));
            tabla.getColumnModel().getColumn(2).setPreferredWidth(330);
            tabla.getColumnModel().getColumn(2).setCellRenderer(new views.VtnAdministrador.CeldaTabla(views.VtnAdministrador.CeldaTabla.TEXTO));
            tabla.getColumnModel().getColumn(3).setPreferredWidth(85);
            tabla.getColumnModel().getColumn(3).setCellRenderer(new views.VtnAdministrador.CeldaTabla(views.VtnAdministrador.CeldaTabla.SEMESTRE));
            tabla.getColumnModel().getColumn(4).setPreferredWidth(90);
            tabla.getColumnModel().getColumn(4).setCellRenderer(new views.VtnAdministrador.CeldaTabla(views.VtnAdministrador.CeldaTabla.PROMEDIO));
        }
        areaTabla.add(scrollTabla, "tabla");

        pnlAviso.setBackground(estilos.Estilos.CREMA_CLARO);
        pnlAviso.setLayout(new java.awt.GridBagLayout());

        pnlCirculoAviso.setOpaque(false);
        pnlCirculoAviso.setPreferredSize(new java.awt.Dimension(92, 92));
        pnlCirculoAviso.setLayout(new java.awt.BorderLayout());

        lblAvisoIcono.setForeground(estilos.Estilos.AZUL);
        lblAvisoIcono.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblAvisoIcono.setPreferredSize(new java.awt.Dimension(92, 92));
        lblAvisoIcono.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        pnlCirculoAviso.add(lblAvisoIcono, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        pnlAviso.add(pnlCirculoAviso, gridBagConstraints);

        lblAvisoTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 32));
        lblAvisoTitulo.setForeground(estilos.Estilos.NEGRO);
        lblAvisoTitulo.setText("CARGANDO...");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlAviso.add(lblAvisoTitulo, gridBagConstraints);

        lblAvisoTexto.setFont(views.VtnAdministrador.TEXTO);
        lblAvisoTexto.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblAvisoTexto.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 18, 0);
        pnlAviso.add(lblAvisoTexto, gridBagConstraints);

        pnlBotonesAviso.setOpaque(false);
        pnlBotonesAviso.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 12, 0));

        btnAviso.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 22));
        btnAviso.setIconTextGap(8);
        btnAviso.setText("Reintentar");
        btnAviso.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(8, 20, 8, 20)));
        btnAviso.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnAvisoActionPerformed(evt);
            }
        });
        pnlBotonesAviso.add(btnAviso);

        btnAviso2.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 22));
        btnAviso2.setIconTextGap(8);
        btnAviso2.setText("Nuevo alumno");
        btnAviso2.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(8, 20, 8, 20)));
        btnAviso2.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnAviso2ActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnAviso2, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.USER_PLUS, 18);
        btnAviso2.setVisible(false); // botón secundario del aviso
        pnlBotonesAviso.add(btnAviso2);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlAviso.add(pnlBotonesAviso, gridBagConstraints);

        lblAvisoAtajo.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblAvisoAtajo.setForeground(estilos.Estilos.GRIS_TEXTO);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlAviso.add(lblAvisoAtajo, gridBagConstraints);
        areaTabla.add(pnlAviso, "aviso");

        pnlContenedorFormulario.setOpaque(false);
        pnlContenedorFormulario.setLayout(new java.awt.BorderLayout());
        areaTabla.add(pnlContenedorFormulario, "formulario");
        pnlTarjetaTabla.add(areaTabla, java.awt.BorderLayout.CENTER);
        pnlCentro.add(pnlTarjetaTabla, java.awt.BorderLayout.CENTER);

        pnlTarjetaFicha.setPreferredSize(new java.awt.Dimension(380, 0));
        pnlTarjetaFicha.setLayout(new java.awt.BorderLayout());

        areaFicha.setOpaque(false);
        areaFicha.setLayout(new java.awt.CardLayout());

        pnlDatosFicha.setOpaque(false);
        pnlDatosFicha.setLayout(new java.awt.BorderLayout());

        lblFichaGuardada.setBackground(estilos.Estilos.AZUL_SUAVE);
        lblFichaGuardada.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblFichaGuardada.setForeground(estilos.Estilos.AZUL_OSCURO);
        lblFichaGuardada.setIconTextGap(10);
        lblFichaGuardada.setOpaque(true);
        lblFichaGuardada.setText("<html><b>ASÍ ESTÁ GUARDADO</b><br>Compáralo con lo que estás editando.</html>");
        lblFichaGuardada.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 16, 8, 12));
        estilos.Estilos.icono(lblFichaGuardada, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.DATABASE, 16);
        lblFichaGuardada.setVisible(false);
        pnlDatosFicha.add(lblFichaGuardada, java.awt.BorderLayout.NORTH);

        scrollFicha.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollFicha.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scrollFicha.setOpaque(false);
        scrollFicha.getViewport().setOpaque(false);
        scrollFicha.getVerticalScrollBar().setUnitIncrement(16);

        pnlFicha.setOpaque(false);
        pnlFicha.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 20, 4, 20));
        pnlFicha.setLayout(new java.awt.GridBagLayout());

        pnlCabecera.setOpaque(false);
        pnlCabecera.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, new java.awt.Color(0xE3EEEE)), javax.swing.BorderFactory.createEmptyBorder(0, 0, 10, 0)));
        pnlCabecera.setLayout(new java.awt.BorderLayout(12, 0));

        pnlIdentidadFicha.setOpaque(false);
        pnlIdentidadFicha.setLayout(new java.awt.BorderLayout(0, 4));

        lblFNombre.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 30));
        lblFNombre.setForeground(estilos.Estilos.NEGRO);
        pnlIdentidadFicha.add(lblFNombre, java.awt.BorderLayout.CENTER);

        pnlControlFicha.setOpaque(false);
        pnlControlFicha.setLayout(new java.awt.GridLayout(0, 1, 0, 2));

        lblFControl.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblFControl.setForeground(estilos.Estilos.GRIS_TEXTO);
        pnlControlFicha.add(lblFControl);

        pnlEstatus.setOpaque(false);
        pnlEstatus.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));

        lblFEstatus.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 14));
        lblFEstatus.setOpaque(true);
        pnlEstatus.add(lblFEstatus);
        pnlControlFicha.add(pnlEstatus);
        pnlIdentidadFicha.add(pnlControlFicha, java.awt.BorderLayout.SOUTH);
        pnlCabecera.add(pnlIdentidadFicha, java.awt.BorderLayout.CENTER);

        pnlPromArriba.setOpaque(false);
        pnlPromArriba.setLayout(new java.awt.BorderLayout());

        pnlPromBox.setBackground(estilos.Estilos.HOVER_SUAVE);
        pnlPromBox.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.AZUL_SUAVE, 1), javax.swing.BorderFactory.createEmptyBorder(4, 10, 6, 10)));
        pnlPromBox.setLayout(new java.awt.BorderLayout());

        lblFPromedio.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 40));
        lblFPromedio.setForeground(estilos.Estilos.AZUL);
        lblFPromedio.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        pnlPromBox.add(lblFPromedio, java.awt.BorderLayout.CENTER);

        lblTitPromedio.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 14));
        lblTitPromedio.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblTitPromedio.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblTitPromedio.setText("PROMEDIO");
        pnlPromBox.add(lblTitPromedio, java.awt.BorderLayout.SOUTH);
        pnlPromArriba.add(pnlPromBox, java.awt.BorderLayout.NORTH);
        pnlCabecera.add(pnlPromArriba, java.awt.BorderLayout.EAST);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 10, 0);
        pnlFicha.add(pnlCabecera, gridBagConstraints);

        pnlDatoCarrera.setOpaque(false);
        pnlDatoCarrera.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitCarrera.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitCarrera.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitCarrera.setIconTextGap(6);
        lblTitCarrera.setText("CARRERA");
        estilos.Estilos.icono(lblTitCarrera, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.BOOK, 13);
        pnlDatoCarrera.add(lblTitCarrera, java.awt.BorderLayout.NORTH);

        lblFCarrera.setFont(views.VtnAdministrador.TEXTO);
        lblFCarrera.setForeground(estilos.Estilos.NEGRO);
        pnlDatoCarrera.add(lblFCarrera, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDatoCarrera, gridBagConstraints);

        pnlDosColumnas.setOpaque(false);
        pnlDosColumnas.setLayout(new java.awt.GridLayout(1, 2, 12, 0));

        pnlDatoSemestre.setOpaque(false);
        pnlDatoSemestre.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitSemestre.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitSemestre.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitSemestre.setIconTextGap(6);
        lblTitSemestre.setText("SEMESTRE");
        estilos.Estilos.icono(lblTitSemestre, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.LAYER_GROUP, 13);
        pnlDatoSemestre.add(lblTitSemestre, java.awt.BorderLayout.NORTH);

        lblFSemestre.setFont(views.VtnAdministrador.TEXTO);
        lblFSemestre.setForeground(estilos.Estilos.NEGRO);
        pnlDatoSemestre.add(lblFSemestre, java.awt.BorderLayout.CENTER);
        pnlDosColumnas.add(pnlDatoSemestre);

        pnlDatoSexo.setOpaque(false);
        pnlDatoSexo.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitSexo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitSexo.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitSexo.setIconTextGap(6);
        lblTitSexo.setText("SEXO");
        estilos.Estilos.icono(lblTitSexo, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.VENUS_MARS, 13);
        pnlDatoSexo.add(lblTitSexo, java.awt.BorderLayout.NORTH);

        lblFSexo.setFont(views.VtnAdministrador.TEXTO);
        lblFSexo.setForeground(estilos.Estilos.NEGRO);
        pnlDatoSexo.add(lblFSexo, java.awt.BorderLayout.CENTER);
        pnlDosColumnas.add(pnlDatoSexo);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDosColumnas, gridBagConstraints);

        pnlDatoCorreo.setOpaque(false);
        pnlDatoCorreo.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitCorreo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitCorreo.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitCorreo.setIconTextGap(6);
        lblTitCorreo.setText("CORREO");
        estilos.Estilos.icono(lblTitCorreo, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ENVELOPE, 13);
        pnlDatoCorreo.add(lblTitCorreo, java.awt.BorderLayout.NORTH);

        lblFCorreo.setFont(views.VtnAdministrador.TEXTO);
        lblFCorreo.setForeground(estilos.Estilos.NEGRO);
        pnlDatoCorreo.add(lblFCorreo, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDatoCorreo, gridBagConstraints);

        pnlDatoNacimiento.setOpaque(false);
        pnlDatoNacimiento.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitNacimiento.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitNacimiento.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitNacimiento.setIconTextGap(6);
        lblTitNacimiento.setText("NACIMIENTO");
        estilos.Estilos.icono(lblTitNacimiento, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.CALENDAR_ALT, 13);
        pnlDatoNacimiento.add(lblTitNacimiento, java.awt.BorderLayout.NORTH);

        lblFFecha.setFont(views.VtnAdministrador.TEXTO);
        lblFFecha.setForeground(estilos.Estilos.NEGRO);
        pnlDatoNacimiento.add(lblFFecha, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDatoNacimiento, gridBagConstraints);

        pnlDatoDomicilio.setOpaque(false);
        pnlDatoDomicilio.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitDomicilio.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitDomicilio.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitDomicilio.setIconTextGap(6);
        lblTitDomicilio.setText("DOMICILIO");
        estilos.Estilos.icono(lblTitDomicilio, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.MAP_MARKER_ALT, 13);
        pnlDatoDomicilio.add(lblTitDomicilio, java.awt.BorderLayout.NORTH);

        lblFDomicilio.setFont(views.VtnAdministrador.TEXTO);
        lblFDomicilio.setForeground(estilos.Estilos.NEGRO);
        pnlDatoDomicilio.add(lblFDomicilio, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDatoDomicilio, gridBagConstraints);

        pnlDatoMaterias.setOpaque(false);
        pnlDatoMaterias.setLayout(new java.awt.BorderLayout(0, 3));

        lblTitMaterias.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 16));
        lblTitMaterias.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblTitMaterias.setIconTextGap(6);
        lblTitMaterias.setText("MATERIAS");
        estilos.Estilos.icono(lblTitMaterias, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.GRADUATION_CAP, 13);
        pnlDatoMaterias.add(lblTitMaterias, java.awt.BorderLayout.NORTH);

        txtFMaterias.setColumns(20);
        txtFMaterias.setRows(4);
        txtFMaterias.setFont(views.VtnAdministrador.TEXTO);
        txtFMaterias.setForeground(estilos.Estilos.NEGRO);
        txtFMaterias.setEditable(false);
        txtFMaterias.setLineWrap(true);
        txtFMaterias.setWrapStyleWord(true);
        txtFMaterias.setOpaque(false);
        txtFMaterias.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        pnlDatoMaterias.add(txtFMaterias, java.awt.BorderLayout.CENTER);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 7;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(pnlDatoMaterias, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 9;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFicha.add(rellenoFicha, gridBagConstraints);
        scrollFicha.setViewportView(pnlFicha);
        pnlDatosFicha.add(scrollFicha, java.awt.BorderLayout.CENTER);

        accionesFicha.setOpaque(false);
        accionesFicha.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 20, 18, 20));
        accionesFicha.setLayout(new java.awt.GridLayout(1, 2, 10, 0));

        btnFEditar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 18));
        btnFEditar.setIconTextGap(8);
        btnFEditar.setText("Editar");
        btnFEditar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        btnFEditar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnFEditarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnFEditar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.PENCIL_ALT, 16);
        accionesFicha.add(btnFEditar);

        btnFBaja.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 18));
        btnFBaja.setIconTextGap(8);
        btnFBaja.setText("Dar de baja");
        btnFBaja.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        btnFBaja.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnFBajaActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnFBaja, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.TRASH, 16);
        accionesFicha.add(btnFBaja);
        pnlDatosFicha.add(accionesFicha, java.awt.BorderLayout.SOUTH);
        areaFicha.add(pnlDatosFicha, "datos");

        pnlFichaVacia.setOpaque(false);
        pnlFichaVacia.setLayout(new java.awt.GridBagLayout());

        lblVaciaIcono.setForeground(new java.awt.Color(0x9FB8B8));
        estilos.Estilos.icono(lblVaciaIcono, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.SEARCH, 38);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 12, 0);
        pnlFichaVacia.add(lblVaciaIcono, gridBagConstraints);

        lblVaciaTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 24));
        lblVaciaTitulo.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblVaciaTitulo.setText("FICHA DEL ALUMNO");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFichaVacia.add(lblVaciaTitulo, gridBagConstraints);

        lblVaciaTexto.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblVaciaTexto.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblVaciaTexto.setText("<html><div style='text-align:center;width:250px'>Haz clic en un alumno de la tabla para ver aquí sus datos. Después podrás <b>editarlo</b> o <b>darlo de baja</b>.</div></html>");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlFichaVacia.add(lblVaciaTexto, gridBagConstraints);
        areaFicha.add(pnlFichaVacia, "vacia");

        pnlGuia.setOpaque(false);
        pnlGuia.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 18, 20, 18));
        pnlGuia.setLayout(new java.awt.GridBagLayout());

        lblGuiaTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 24));
        lblGuiaTitulo.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblGuiaTitulo.setIconTextGap(8);
        lblGuiaTitulo.setText("CÓMO VAS");
        estilos.Estilos.icono(lblGuiaTitulo, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.INFO_CIRCLE, 20);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 12, 0);
        pnlGuia.add(lblGuiaTitulo, gridBagConstraints);

        lblGuiaPaso1.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblGuiaPaso1.setOpaque(true);
        lblGuiaPaso1.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlGuia.add(lblGuiaPaso1, gridBagConstraints);

        lblGuiaPaso2.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblGuiaPaso2.setOpaque(true);
        lblGuiaPaso2.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlGuia.add(lblGuiaPaso2, gridBagConstraints);

        lblGuiaPaso3.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblGuiaPaso3.setOpaque(true);
        lblGuiaPaso3.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlGuia.add(lblGuiaPaso3, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlGuia.add(rellenoGuia, gridBagConstraints);

        lblGuiaTeclas.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblGuiaTeclas.setForeground(estilos.Estilos.GRIS_TEXTO);
        lblGuiaTeclas.setText("<html><b>Atajos</b><br>Enter = Siguiente / Guardar<br>Esc = salir sin guardar<br>Tab = pasar al siguiente campo</html>");
        lblGuiaTeclas.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, new java.awt.Color(0xE3EEEE)), javax.swing.BorderFactory.createEmptyBorder(10, 0, 0, 0)));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 0);
        pnlGuia.add(lblGuiaTeclas, gridBagConstraints);
        areaFicha.add(pnlGuia, "guia");
        pnlTarjetaFicha.add(areaFicha, java.awt.BorderLayout.CENTER);
        pnlCentro.add(pnlTarjetaFicha, java.awt.BorderLayout.EAST);
        getContentPane().add(pnlCentro, java.awt.BorderLayout.CENTER);

        pnlBarraEstado.setOpaque(false);
        pnlBarraEstado.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 16, 10, 16));
        pnlBarraEstado.setLayout(new java.awt.BorderLayout());

        lblContador.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblContador.setForeground(estilos.Estilos.AZUL_OSCURO);
        pnlBarraEstado.add(lblContador, java.awt.BorderLayout.WEST);

        lblEstado.setFont(views.VtnAdministrador.TEXTO.deriveFont(java.awt.Font.BOLD, 13f));
        lblEstado.setForeground(new java.awt.Color(0x1D7A3A));
        pnlBarraEstado.add(lblEstado, java.awt.BorderLayout.EAST);
        getContentPane().add(pnlBarraEstado, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    // ==================================================================
    // EVENTOS DEL .form
    // Los botones NUNCA se apagan: si falta algo (elegir un alumno, que
    // carguen los datos...), al pulsarlos se explica qué hacer. Si el alta o
    // la edición están abiertas, primero se pregunta si salir (solo si hay
    // algo sin guardar).
    // ==================================================================
    private void btnNuevoActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnNuevoActionPerformed
    {//GEN-HEADEREND:event_btnNuevoActionPerformed
        if (formularioActual instanceof PnlAlumno alta)
        {
            alta.enfocar(); // el alta ya está abierta
        } else if (salirDelFormulario())
        {
            nuevoAlumno();
        }
    }//GEN-LAST:event_btnNuevoActionPerformed

    private void btnPdfActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnPdfActionPerformed
    {//GEN-HEADEREND:event_btnPdfActionPerformed
        // si el alta o la edición están abiertas, primero se pregunta si salir
        if (!salirDelFormulario() || trabajando || !datosDisponibles())
        {
            return;
        }
        if (visibles.isEmpty())
        {
            JOptionPane.showMessageDialog(this, todos.isEmpty()
                    ? "Todavía no hay alumnos registrados, así que el reporte saldría vacío.\n"
                    + "Usa «Nuevo alumno» para agregar el primero."
                    : "Ningún alumno coincide con la búsqueda o los filtros, así que el reporte saldría vacío.\n"
                    + "Pulsa «Limpiar» para ver a todos.",
                    "Reporte PDF", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        // el PDF sale en el mismo orden en que se ve la tabla
        List<Alumno> enOrden = new ArrayList<>();
        for (int i = 0; i < tabla.getRowCount(); i++)
        {
            enOrden.add(visibles.get(tabla.convertRowIndexToModel(i)));
        }
        String filtros = descripcionFiltros();

        trabajando = true;
        btnPdf.setText("Generando...");
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));

        // escribir el archivo puede tardar: en otro hilo
        SwingWorker<java.io.File, Void> worker = new SwingWorker<>()
        {
            @Override
            protected java.io.File doInBackground() throws Exception
            {
                return Pdf.generarPdf(enOrden, filtros);
            }

            @Override
            protected void done()
            {
                setCursor(null);
                trabajando = false;
                btnPdf.setText("Reporte PDF");
                try
                {
                    java.io.File archivo = get();
                    log.info("PDF generado en {}", archivo.getAbsolutePath());
                    Object[] opciones =
                    {
                        "Abrir el PDF", "Cerrar"
                    };
                    int r = JOptionPane.showOptionDialog(VtnAdministrador.this,
                            "El reporte con " + enOrden.size() + " alumno(s) se guardó en:\n"
                            + archivo.getAbsolutePath(),
                            "Reporte PDF listo", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE,
                            null, opciones, opciones[0]);
                    if (r == 0)
                    {
                        abrirArchivo(archivo);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al generar el PDF", e);
                    error("No se pudo generar el PDF", "Revisa que el archivo no esté abierto en otro "
                            + "programa e intenta de nuevo.\n\nDetalle: " + e.getCause().getMessage());
                }
            }
        };
        worker.execute();
    }//GEN-LAST:event_btnPdfActionPerformed

    private void btnRegresarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnRegresarActionPerformed
    {//GEN-HEADEREND:event_btnRegresarActionPerformed
        if (!salirDelFormulario()) // si el alta o la edición están abiertas, primero se pregunta
        {
            return;
        }
        new VtnHome(controllerAdministracion).setVisible(true);
        dispose();
    }//GEN-LAST:event_btnRegresarActionPerformed

    private void cmbCarreraActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_cmbCarreraActionPerformed
    {//GEN-HEADEREND:event_cmbCarreraActionPerformed
        filtroCambiado();
    }//GEN-LAST:event_cmbCarreraActionPerformed

    private void cmbMateriaActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_cmbMateriaActionPerformed
    {//GEN-HEADEREND:event_cmbMateriaActionPerformed
        filtroCambiado();
    }//GEN-LAST:event_cmbMateriaActionPerformed

    private void spMinStateChanged(javax.swing.event.ChangeEvent evt)//GEN-FIRST:event_spMinStateChanged
    {//GEN-HEADEREND:event_spMinStateChanged
        filtroCambiado();
    }//GEN-LAST:event_spMinStateChanged

    private void spMaxStateChanged(javax.swing.event.ChangeEvent evt)//GEN-FIRST:event_spMaxStateChanged
    {//GEN-HEADEREND:event_spMaxStateChanged
        filtroCambiado();
    }//GEN-LAST:event_spMaxStateChanged

    private void btnLimpiarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnLimpiarActionPerformed
    {//GEN-HEADEREND:event_btnLimpiarActionPerformed
        if (salirDelFormulario())
        {
            limpiarFiltros();
        }
    }//GEN-LAST:event_btnLimpiarActionPerformed

    private void btnRevisarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnRevisarActionPerformed
    {//GEN-HEADEREND:event_btnRevisarActionPerformed
        if (salirDelFormulario())
        {
            cargarDatosIniciales();
        }
    }//GEN-LAST:event_btnRevisarActionPerformed

    private void tablaMouseClicked(java.awt.event.MouseEvent evt)//GEN-FIRST:event_tablaMouseClicked
    {//GEN-HEADEREND:event_tablaMouseClicked
        if (evt.getClickCount() == 2 && tabla.rowAtPoint(evt.getPoint()) >= 0)
        {
            editarSeleccionado();
        }
    }//GEN-LAST:event_tablaMouseClicked

    private void btnAvisoActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnAvisoActionPerformed
    {//GEN-HEADEREND:event_btnAvisoActionPerformed
        switch (modoAviso)
        {
            case AVISO_SIN_ALUMNOS:
                nuevoAlumno();
                break;
            case AVISO_SIN_RESULTADOS:
                limpiarFiltros();
                break;
            case AVISO_ERROR:
                cargarDatosIniciales(); // "Reintentar"
                break;
        }
    }//GEN-LAST:event_btnAvisoActionPerformed

    private void btnAviso2ActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnAviso2ActionPerformed
    {//GEN-HEADEREND:event_btnAviso2ActionPerformed
        nuevoAlumno();
    }//GEN-LAST:event_btnAviso2ActionPerformed

    private void btnFEditarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnFEditarActionPerformed
    {//GEN-HEADEREND:event_btnFEditarActionPerformed
        editarSeleccionado();
    }//GEN-LAST:event_btnFEditarActionPerformed

    private void btnFBajaActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnFBajaActionPerformed
    {//GEN-HEADEREND:event_btnFBajaActionPerformed
        darBajaSeleccionado();
    }//GEN-LAST:event_btnFBajaActionPerformed

    // ==================================================================
    // COLORES DE CONTROLES INACTIVOS
    // ==================================================================
    /** Gris oscuro legible para lo que está desactivado (antes se veía casi blanco). */
    static final Color INACTIVO = new Color(0x56696C);
    /** Fondo gris muy suave: se nota que está apagado, pero se lee bien. */
    static final Color FONDO_INACTIVO = new Color(0xE9EEEF);

    /**
     * Swing pinta lo desactivado en gris muy clarito y los combos en azul
     * pálido. Aquí se les pone un gris oscuro y un fondo gris suave para que
     * el usuario los lea bien y aun así entienda que no se pueden usar.
     */
    private void pintarInactivos()
    {
        javax.swing.UIManager.put("ComboBox.disabledForeground", INACTIVO);
        javax.swing.UIManager.put("ComboBox.disabledBackground", FONDO_INACTIVO);

        for (JButton b : new JButton[]
        {
            btnNuevo, btnPdf, btnRegresar, btnFEditar, btnFBaja, btnLimpiar
        })
        {
            if (b.getUI() instanceof javax.swing.plaf.metal.MetalButtonUI)
            {
                b.setUI(new javax.swing.plaf.metal.MetalButtonUI()
                {
                    @Override
                    protected Color getDisabledTextColor()
                    {
                        return INACTIVO;
                    }
                });
            }
            if (b.getIcon() != null)
            {
                b.setDisabledIcon(iconoInactivo(b.getIcon()));
            }
            if (b == btnLimpiar)
            {
                continue; // es un enlace: no lleva fondo
            }
            Color fondoNormal = b.getBackground();
            b.addPropertyChangeListener("enabled", e ->
                    b.setBackground(b.isEnabled() ? fondoNormal : FONDO_INACTIVO));
            // el estilo cambia el fondo al pasar el mouse; si está apagado, se queda gris
            Runnable gris = () ->
            {
                if (!b.isEnabled())
                {
                    b.setBackground(FONDO_INACTIVO);
                }
            };
            b.addMouseListener(new MouseAdapter()
            {
                @Override
                public void mouseEntered(MouseEvent e)
                {
                    gris.run();
                }

                @Override
                public void mouseExited(MouseEvent e)
                {
                    gris.run();
                }
            });
            gris.run();
        }

        for (JSpinner sp : new JSpinner[]
        {
            spMin, spMax
        })
        {
            if (sp.getEditor() instanceof JSpinner.DefaultEditor)
            {
                ((JSpinner.DefaultEditor) sp.getEditor()).getTextField().setDisabledTextColor(INACTIVO);
            }
        }
    }

    /** Mismo icono, pero pintado del gris de "inactivo". */
    private static javax.swing.Icon iconoInactivo(javax.swing.Icon base)
    {
        return new javax.swing.Icon()
        {
            @Override
            public int getIconWidth()
            {
                return base.getIconWidth();
            }

            @Override
            public int getIconHeight()
            {
                return base.getIconHeight();
            }

            @Override
            public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y)
            {
                int w = Math.max(1, getIconWidth()), h = Math.max(1, getIconHeight());
                java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h,
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D gi = img.createGraphics();
                base.paintIcon(c, gi, 0, 0);
                gi.setComposite(java.awt.AlphaComposite.SrcIn);
                gi.setColor(INACTIVO);
                gi.fillRect(0, 0, w, h);
                gi.dispose();
                g.drawImage(img, x, y, null);
            }
        };
    }

    /**
     * Ajusta el aviso: sin alumnos registrados, o sin resultados por filtros.
     */
    private void mostrarAviso(boolean sinAlumnos)
    {
        if (modoFormularioActivo)
        {
            return;
        }
        modoAviso = sinAlumnos ? AVISO_SIN_ALUMNOS : AVISO_SIN_RESULTADOS;
        btnAviso.setVisible(true);
        btnAviso2.setVisible(false);
        if (sinAlumnos)
        {
            Estilos.icono(lblAvisoIcono, FontAwesomeSolid.USERS, 44);
            lblAvisoTitulo.setText("AÚN NO HAY ALUMNOS REGISTRADOS");
            lblAvisoTexto.setText("<html><div style='text-align:center;width:360px'>Cuando registres alumnos aparecerán aquí. "
                    + "Podrás buscarlos, filtrarlos y ver su ficha con un clic.<br><br>"
                    + "Empieza con el botón de abajo: te pedirá los datos en 3 pasos.</div></html>");
            btnAviso.setText("Registrar el primer alumno");
            Estilos.icono(btnAviso, FontAwesomeSolid.USER_PLUS, 18);
            lblAvisoAtajo.setText("o presiona Ctrl + N");
        } else
        {
            Estilos.icono(lblAvisoIcono, FontAwesomeSolid.SEARCH, 40);
            lblAvisoTitulo.setText("NINGÚN ALUMNO COINCIDE");
            lblAvisoTexto.setText("<html><div style='text-align:center;width:340px'>Prueba con otro nombre o número de control, "
                    + "o quita algunos filtros.</div></html>");
            btnAviso.setText("Limpiar filtros");
            Estilos.icono(btnAviso, FontAwesomeSolid.BROOM, 18);
            lblAvisoAtajo.setText(" ");
        }
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
    }

    /**
     * Aviso mientras se lee la base de datos (lo pone el SwingWorker).
     */
    private void mostrarCargando(String texto)
    {
        if (modoFormularioActivo)
        {
            return;
        }
        modoAviso = AVISO_CARGANDO;
        Estilos.icono(lblAvisoIcono, FontAwesomeSolid.HOURGLASS_HALF, 40);
        lblAvisoTitulo.setText("CARGANDO...");
        lblAvisoTexto.setText("<html><div style='text-align:center;width:360px'>" + texto + "</div></html>");
        btnAviso.setVisible(false);
        btnAviso2.setVisible(false);
        lblAvisoAtajo.setText(" ");
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
    }

    /**
     * Aviso cuando no se pudo leer la base de datos: dice qué pasó y deja
     * reintentar con un clic (sin cerrar el programa).
     */
    private void mostrarErrorCarga(String mensaje)
    {
        modoAviso = AVISO_ERROR;
        boolean faltaActualizar = mensaje.contains(exception.MensajesError.ACTUALIZAR_BD);
        Estilos.icono(lblAvisoIcono, faltaActualizar ? FontAwesomeSolid.DATABASE : FontAwesomeSolid.PLUG, 40);
        lblAvisoTitulo.setText(faltaActualizar ? "FALTA ACTUALIZAR LA BASE DE DATOS" : "NO SE PUDO CONECTAR");
        lblAvisoTexto.setText("<html><div style='text-align:center;width:380px'>" + mensaje + "</div></html>");
        btnAviso.setText("Reintentar");
        Estilos.icono(btnAviso, FontAwesomeSolid.REDO, 18);
        btnAviso.setVisible(true);
        btnAviso2.setVisible(false);
        lblAvisoAtajo.setText(faltaActualizar
                ? "Después de ejecutarlo, pulsa Reintentar (no hace falta cerrar el programa)."
                : "Si el problema sigue, avisa a quien administra la base de datos.");
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
        lblContador.setText(faltaActualizar ? "La base de datos necesita actualizarse" : "Sin conexión con la base de datos");
    }

    /**
     * Mientras se captura un alumno NADA se apaga: si el usuario usa otro botón
     * o un filtro, se le pregunta si quiere salir del alta (solo si escribió
     * algo), y luego se hace lo que pidió. Aquí solo se cambia el texto de abajo.
     */
    private void bloquear(String mensaje)
    {
        lblContador.setText(mensaje + "  ·  Puedes usar cualquier botón: "
                + "si hay algo sin guardar, te preguntaremos antes de salir.");
    }

    /** true si no hay alta/edición abierta o si el usuario aceptó salir de ella. */
    private boolean salirDelFormulario()
    {
        if (!modoFormularioActivo || formularioActual == null)
        {
            return true;
        }
        if (preguntandoSalida)
        {
            return false;
        }
        preguntandoSalida = true;
        try
        {
            if (formularioActual instanceof PnlAlumno alta)
            {
                return alta.pedirCerrar();
            }
            return ((PnlEdicion) formularioActual).pedirCerrar();
        } finally
        {
            preguntandoSalida = false;
        }
    }

    /**
     * Un filtro cambió. Si el alta está abierta, usar la búsqueda o un filtro
     * significa "quiero ver la lista": se ofrece salir del alta y luego se
     * filtra. (invokeLater: no se abre una ventanita a media escritura.)
     */
    private void filtroCambiado()
    {
        if (cargando)
        {
            return;
        }
        if (modoFormularioActivo)
        {
            if (!preguntandoSalida)
            {
                javax.swing.SwingUtilities.invokeLater(() ->
                {
                    if (modoFormularioActivo)
                    {
                        salirDelFormulario(); // al cerrar, mostrarVistaAlumnos() ya aplica los filtros
                    }
                });
            }
            return;
        }
        aplicarFiltros();
    }

    /**
     * Antes de editar o dar de baja: el alumno elegido. Si no hay ninguno, se
     * explica qué hacer (en vez de tener el botón apagado sin decir por qué).
     */
    private Alumno alumnoElegido(String accion)
    {
        if (!datosDisponibles())
        {
            return null;
        }
        Alumno a = seleccionado();
        if (a != null)
        {
            return a;
        }
        String msg;
        if (todos.isEmpty())
        {
            msg = "Todavía no hay alumnos registrados.\n"
                    + "Usa el botón «Nuevo alumno» para agregar el primero.";
        } else if (visibles.isEmpty())
        {
            msg = "Ningún alumno coincide con la búsqueda o los filtros.\n"
                    + "Pulsa «Limpiar» para ver a todos y después elige uno.";
        } else
        {
            msg = "Primero elige al alumno que quieres " + accion + ":\n"
                    + "haz clic en su renglón de la tabla y vuelve a pulsar el botón.\n\n"
                    + "Si no lo ves, escribe su nombre o No. de control en «Buscar».";
        }
        JOptionPane.showMessageDialog(this, msg, "Elige un alumno", JOptionPane.INFORMATION_MESSAGE);
        tabla.requestFocusInWindow();
        return null;
    }

    /**
     * Antes de abrir el alta o la edición: si a la base le falta la columna o
     * la tabla nuevas, se avisa ANTES de que el usuario capture todo.
     */
    private boolean baseListaParaGuardar(String accion)
    {
        String falta = controllerAdministracion.getFaltaEnBase();
        if (falta == null)
        {
            return true;
        }
        JOptionPane.showMessageDialog(this, "Para " + accion + " primero hay que actualizar la base de datos:\n"
                + "le falta " + falta + ".\n\n"
                + "1. Abre la conexión de Aiven (NetBeans > Services) y ejecuta\n"
                + "    sql/Complemento_BD_existente.sql  (no borra nada).\n"
                + "2. Pulsa «Ya lo ejecuté: revisar de nuevo» en la franja amarilla.",
                "Falta actualizar la base de datos", JOptionPane.WARNING_MESSAGE);
        return false;
    }

    /**
     * ¿Ya se leyó la base de datos? Si todavía carga o no hubo conexión, lo
     * explica y devuelve false.
     */
    private boolean datosDisponibles()
    {
        if (datosListos)
        {
            return true;
        }
        JOptionPane.showMessageDialog(this, modoAviso == AVISO_ERROR
                ? "Todavía no se pudo leer la base de datos, así que esto no se puede hacer aún.\n"
                + "Lee el aviso del centro de la pantalla y pulsa «Reintentar»."
                : "Un momento: se están cargando los datos de la base. Intenta de nuevo en unos segundos.",
                "Espera un momento", JOptionPane.INFORMATION_MESSAGE);
        return false;
    }

    /** Muestra u oculta la franja según lo que encontró el DAO en la última lectura. */
    private void actualizarAvisoBase()
    {
        String falta = controllerAdministracion.getFaltaEnBase();
        pnlAvisoBase.setVisible(falta != null);
        if (falta != null)
        {
            lblAvisoBase.setText("<html><b>Tus alumnos se ven, pero a la base le falta " + falta + ".</b><br>"
                    + "Para <b>registrar o editar</b> alumnos, ejecuta en Aiven "
                    + "<b>sql/Complemento_BD_existente.sql</b> (no borra nada).</html>");
        }
    }

    /**
     * Marca en la guía el paso actual (turquesa) y el terminado (palomita).
     */
    private void actualizarGuia(int paso)
    {
        pasoGuia(lblGuiaPaso1, "1", "DATOS PERSONALES",
                "Nombre, apellidos, fecha de nacimiento, sexo y correo.", paso == 1, paso > 1);
        pasoGuia(lblGuiaPaso2, "2", "DOMICILIO",
                "Calle con número y código postal.", paso == 2, paso > 2);
        pasoGuia(lblGuiaPaso3, "3", "DATOS ACADÉMICOS",
                "Carrera, semestre, promedio y materias. El No. de control se asigna solo.", paso == 3, false);
    }

    private void pasoGuia(JLabel l, String n, String titulo, String desc, boolean actual, boolean hecho)
    {
        String color = actual ? "#08292D" : (hecho ? "#1F7A86" : "#7D9999");
        String marca = hecho ? "&#10003;" : n;
        l.setText("<html><table cellpadding=0 cellspacing=0><tr><td valign=top width=26>"
                + "<font size=5 color='" + color + "'><b>" + marca + "</b></font></td><td>"
                + "<font size=4 color='" + color + "'><b>" + titulo + "</b></font><br>"
                + "<font color='#4D6A6A'>" + desc + "</font></td></tr></table></html>");
        l.setBackground(actual ? Estilos.HOVER_SUAVE : Estilos.CREMA_CLARO);
        l.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, actual ? Estilos.NARANJA : Estilos.CREMA_CLARO),
                BorderFactory.createEmptyBorder(8, 10, 8, 8)));
    }

    /**
     * Atajos de teclado: Ctrl+N nuevo, Enter editar, Supr dar de baja, Ctrl+F
     * buscar.
     */
    private void configurarAtajos()
    {
        JComponent r = getRootPane();
        atajo(r, KeyStroke.getKeyStroke(KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK), "nuevo", this::nuevoAlumno);
        atajo(r, KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "buscar", txtBuscar::requestFocusInWindow);
        // Enter y Supr solo cuando la tabla tiene el foco (para no estorbar al escribir)
        tabla.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "editar");
        tabla.getActionMap().put("editar", accion(this::editarSeleccionado));
        tabla.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "baja");
        tabla.getActionMap().put("baja", accion(this::darBajaSeleccionado));
        // Flecha abajo desde el buscador baja a la tabla
        txtBuscar.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "aTabla");
        txtBuscar.getActionMap().put("aTabla", accion(() ->
                {
                    tabla.requestFocusInWindow();
                    if (tabla.getRowCount() > 0 && tabla.getSelectedRow() < 0)
                    {
                        tabla.setRowSelectionInterval(0, 0);
                    }
        }));
    }

    // ==================================================================
    // DATOS
    // ==================================================================
    /**
     * Lee catálogos y alumnos de la base de datos EN OTRO HILO (SwingWorker).
     * Mientras tanto se ve "Cargando..." y la ventana no se congela. Si falla,
     * se muestra el motivo y un botón "Reintentar".
     */
    private void cargarDatosIniciales()
    {
        datosListos = false;
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)); // los botones siguen activos (ver datosDisponibles)
        mostrarCargando("Leyendo carreras, materias y alumnos de la base de datos...");
        lblContador.setText("Conectando con la base de datos...");

        SwingWorker<Object[], Void> worker = new SwingWorker<>()
        {
            @Override
            protected Object[] doInBackground() throws AppException
            {
                log.debug("doInBackground corre en el hilo: {}", Thread.currentThread().getName());
                List<ItemCatalogo> listaCarreras = catalogo.obtenerCarreras();
                // el primer elemento es el texto "Seleccione una carrera"
                listaCarreras = new ArrayList<>(listaCarreras.subList(Math.min(1, listaCarreras.size()),
                        listaCarreras.size()));
                return new Object[]
                {
                    listaCarreras, catalogo.obtenerMaterias(), catalogo.obtenerSexos(),
                    controllerAdministracion.consultarAlumnos()
                };
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done()
            {
                log.debug("done corre en el hilo: {}", Thread.currentThread().getName());
                try
                {
                    Object[] r = get();
                    carreras = (List<ItemCatalogo>) r[0];
                    materiasCatalogo = (List<ItemCatalogo>) r[1];
                    sexos = (List<Sexo>) r[2];
                    todos = (List<Alumno>) r[3];
                    actualizarAvisoBase();
                    datosListos = true;
                    llenarComboCarreras();
                    setCursor(null);
                    actualizarComboMaterias();
                    aplicarFiltros();
                    txtBuscar.requestFocusInWindow();
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al cargar los datos", e);
                    setCursor(null);
                    mostrarErrorCarga(mensajeDe(e));
                }
            }
        };
        worker.execute();
    }

    /**
     * Vuelve a leer los alumnos (en otro hilo) y deja seleccionado el alumno
     * indicado (o ninguno). Se usa después de dar de alta, editar o dar de baja.
     */
    private void recargar(String noControlSeleccionar)
    {
        lblContador.setText("Actualizando la lista...");
        SwingWorker<List<Alumno>, Void> worker = new SwingWorker<>()
        {
            @Override
            protected List<Alumno> doInBackground() throws AppException
            {
                return controllerAdministracion.consultarAlumnos();
            }

            @Override
            protected void done()
            {
                try
                {
                    todos = get();
                    actualizarAvisoBase();
                    actualizarComboMaterias();
                    aplicarFiltros();
                    if (noControlSeleccionar != null && !modoFormularioActivo)
                    {
                        mostrarAlumno(noControlSeleccionar);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al recargar alumnos", e);
                    error("No se pudo actualizar la lista", mensajeDe(e));
                }
            }
        };
        worker.execute();
    }

    private void llenarComboCarreras()
    {
        cargando = true;
        DefaultComboBoxModel<String> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(TODAS);
        for (ItemCatalogo c : carreras)
        {
            mCarreras.addElement(c.getNombre());
        }
        cmbCarrera.setModel(mCarreras);
        cargando = false;
    }

    /** Materias del catálogo + las que tengan los alumnos (por si alguna se desactivó). */
    private void actualizarComboMaterias()
    {
        cargando = true;
        Object materiaPrevia = cmbMateria.getSelectedItem();
        TreeSet<String> materias = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ItemCatalogo m : materiasCatalogo)
        {
            materias.add(m.getNombre());
        }
        for (Alumno a : todos)
        {
            materias.addAll(nombresMaterias(a.getMaterias()));
        }
        DefaultComboBoxModel<String> mMaterias = new DefaultComboBoxModel<>();
        mMaterias.addElement(TODAS);
        mMaterias.addAll(materias);
        cmbMateria.setModel(mMaterias);
        cmbMateria.setSelectedItem(materiaPrevia != null && materias.contains(materiaPrevia.toString())
                ? materiaPrevia : TODAS);
        cargando = false;
    }

    /** Mensaje entendible de un error que ocurrió dentro de un SwingWorker. */
    private static String mensajeDe(ExecutionException e)
    {
        Throwable causa = e.getCause();
        return (causa instanceof AppException) ? causa.getMessage()
                : "Ocurrió un error inesperado. Intenta de nuevo.";
    }

    private void aplicarFiltros()
    {
        // con el formulario abierto todo lo demás está bloqueado: no se toca la vista
        if (cargando || !datosListos || modoFormularioActivo)
        {
            return;
        }
        String texto = txtBuscar.getText().trim().toLowerCase();

        String noControlPrevio = seleccionado() != null ? seleccionado().getNo_control() : null;

        String carrera = String.valueOf(cmbCarrera.getSelectedItem());
        String materia = String.valueOf(cmbMateria.getSelectedItem());

        // "Todas" (o nada elegido) = sin filtro: al abrir se ve la lista completa
        boolean hayCarrera = !TODAS.equals(carrera) && !carrera.isEmpty() && !"null".equals(carrera);
        boolean hayMateria = !TODAS.equals(materia) && !materia.isEmpty() && !"null".equals(materia);

        double a1 = ((Number) spMin.getValue()).doubleValue(), a2 = ((Number) spMax.getValue()).doubleValue();
        double min = Math.min(a1, a2), max = Math.max(a1, a2); // aunque los pongan al revés

        visibles.clear();
        modelo.setRowCount(0);
        for (Alumno a : todos)
        {
            boolean coincideTexto = texto.isEmpty()
                    || texto(a.getNombre()).toLowerCase().contains(texto)
                    || texto(a.getNo_control()).toLowerCase().contains(texto)
                    || texto(a.getCorreo()).toLowerCase().contains(texto);
            boolean coincideCarrera = !hayCarrera
                    || texto(a.getCarerra()).equalsIgnoreCase(carrera);
            boolean coincideMateria = !hayMateria
                    || nombresMaterias(a.getMaterias()).contains(materia);
            boolean enRango = a.getPromedio() >= min && a.getPromedio() <= max;

            if (coincideTexto && coincideCarrera && coincideMateria && enRango)
            {
                visibles.add(a);
                modelo.addRow(new Object[]
                {
                    a.getNo_control(), a.getNombre(), texto(a.getCarerra()), a.getSemestre(), a.getPromedio()
                });
            }
        }

        if (noControlPrevio != null)
        {
            seleccionarPorNoControl(noControlPrevio);
        }
        if (seleccionado() == null)
        {
            mostrarFicha(null);
        }

        // tabla o aviso, según haya algo que mostrar
        if (todos.isEmpty())
        {
            mostrarAviso(true);
        } else if (visibles.isEmpty())
        {
            mostrarAviso(false);
        } else
        {
            ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "tabla");
        }
        lblContador.setText(todos.isEmpty()
                ? "0 alumnos registrados"
                : "Mostrando " + visibles.size() + " de " + todos.size() + " alumnos"
                + "   ·   Doble clic o Enter para editar   ·   Supr para dar de baja");
    }

    private void limpiarFiltros()
    {
        cargando = true;
        txtBuscar.setText("");
        cmbCarrera.setSelectedIndex(0);
        cmbMateria.setSelectedIndex(0);
        spMin.setValue(0.0);
        spMax.setValue(10.0);
        cargando = false;
        aplicarFiltros();
        txtBuscar.requestFocusInWindow();
    }

    /**
     * Alumno de la fila seleccionada (tomando en cuenta el orden de la tabla).
     */
    private Alumno seleccionado()
    {
        int fila = tabla.getSelectedRow();
        if (fila < 0)
        {
            return null;
        }
        int filaModelo = tabla.convertRowIndexToModel(fila);
        return filaModelo < visibles.size() ? visibles.get(filaModelo) : null;
    }

    private void seleccionarPorNoControl(String noControl)
    {
        for (int i = 0; i < visibles.size(); i++)
        {
            if (visibles.get(i).getNo_control().equals(noControl))
            {
                int fila = tabla.convertRowIndexToView(i);
                tabla.setRowSelectionInterval(fila, fila);
                tabla.scrollRectToVisible(tabla.getCellRect(fila, 0, true));
                return;
            }
        }
        tabla.clearSelection();
    }

    private void mostrarFicha(Alumno a)
    {
        java.awt.CardLayout cl = (java.awt.CardLayout) areaFicha.getLayout();
        cl.show(areaFicha, a == null ? "vacia" : "datos");
        if (a == null)
        {
            return;
        }
        // <html> deja que un nombre o una carrera largos bajen de renglón en vez de cortarse
        lblFNombre.setText("<html>" + texto(a.getNombre()) + "</html>");
        lblFControl.setText("No. de control " + texto(a.getNo_control()));
        lblFCarrera.setText("<html>" + texto(a.getCarerra()) + "</html>");
        lblFCorreo.setText(texto(a.getCorreo()));
        lblFCorreo.setToolTipText(texto(a.getCorreo()));
        lblFFecha.setText(a.getFechaNaciomiento() == null ? "Sin registrar (usa Editar para agregarla)"
                : FORMATO_FECHA.format(a.getFechaNaciomiento()) + "   (" + edad(a.getFechaNaciomiento()) + " años)");
        lblFSexo.setText(a.getSexo() == null ? "-" : texto(a.getSexo()));
        lblFSemestre.setText(a.getSemestre() > 0 ? a.getSemestre() + "° semestre" : "Sin registrar");
        lblFDomicilio.setText(a.getDomicilio() == null ? "Sin domicilio registrado"
                : "<html>" + texto(a.getDomicilio().getCalle()) + "<br>C.P. "
                + texto(a.getDomicilio().getCodigoPostal()) + "</html>");
        String estatus = texto(a.getEstatus()).isEmpty() ? "ACTIVO" : texto(a.getEstatus());
        boolean activo = "ACTIVO".equalsIgnoreCase(estatus);
        lblFEstatus.setText(" " + estatus + " ");
        lblFEstatus.setBackground(activo ? new Color(0xE3F4EA) : Estilos.AZUL_SUAVE);
        lblFEstatus.setForeground(activo ? new Color(0x14532D) : Estilos.AZUL_OSCURO);
        lblFEstatus.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(activo ? new Color(0x1D7A3A) : Estilos.AZUL, 1),
                BorderFactory.createEmptyBorder(1, 4, 1, 4)));
        lblFPromedio.setText(formatoPromedio(a.getPromedio()));
        List<String> ms = nombresMaterias(a.getMaterias());
        txtFMaterias.setText(ms.isEmpty() ? "Sin materias asignadas" : String.join("\n", ms));
        txtFMaterias.setCaretPosition(0);
    }

    // ==================================================================
    // ACCIONES (ALTA, EDICIÓN, BAJA, PDF)
    // ==================================================================
    private void nuevoAlumno()
    {
        if (modoFormularioActivo)
        {
            // ya hay un formulario abierto: solo se lleva el cursor ahí
            if (formularioActual instanceof PnlAlumno alta)
            {
                alta.enfocar();
            } else if (formularioActual instanceof PnlEdicion edicion)
            {
                edicion.enfocar();
            }
            return;
        }
        if (!datosDisponibles()) // explica que falta cargar / reintentar
        {
            return;
        }
        if (!baseListaParaGuardar("registrar alumnos"))
        {
            return;
        }
        alumnoAMostrar = null;
        PnlAlumno pnl = new PnlAlumno(
                controllerAdministracion,
                carreras,
                materiasCatalogo,
                sexos,
                guardado ->
                {
                    if (guardado != null)
                    {
                        // entra a la lista de inmediato (así se puede mostrar en cuanto se cierre el
                        // formulario) y además se relee la base en otro hilo para quedar al día
                        alumnoAMostrar = guardado.getNo_control();
                        avisoAlCerrar = "Alumno registrado con No. de control " + guardado.getNo_control();
                        todos.add(guardado);
                        recargar(null);
                    } else
                    {
                        // Cancelar / Cerrar o tecla Esc: regresa a la vista de alumnos
                        mostrarVistaAlumnos();
                    }
                }
        );

        abrirFormulario(pnl);
        // el panel derecho muestra la guía de pasos en lugar de la ficha vacía
        pnl.setAlCambiarPaso(this::actualizarGuia);
        ((java.awt.CardLayout) areaFicha.getLayout()).show(areaFicha, "guia");
        bloquear("Capturando un alumno nuevo");
        pnl.enfocar();
    }

    /** Pone el formulario (alta o edición) en el lugar de la tabla. */
    private void abrirFormulario(JPanel pnl)
    {
        modoFormularioActivo = true;
        formularioActual = pnl;
        pnlContenedorFormulario.removeAll();
        pnlContenedorFormulario.add(pnl, BorderLayout.CENTER);
        pnlContenedorFormulario.revalidate();
        pnlContenedorFormulario.repaint();
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "formulario");
    }

    private void mostrarVistaAlumnos()
    {
        modoFormularioActivo = false;
        formularioActual = null;
        pnlContenedorFormulario.removeAll();
        pnlContenedorFormulario.revalidate();
        pnlContenedorFormulario.repaint();
        // la ficha vuelve a su modo normal (con Editar / Dar de baja)
        lblFichaGuardada.setVisible(false);
        accionesFicha.setVisible(true);
        aplicarFiltros();
        if (alumnoAMostrar != null)
        {
            // al cerrar se ve (y queda seleccionado) el alumno que se registró o editó
            mostrarAlumno(alumnoAMostrar);
            if (avisoAlCerrar != null)
            {
                avisar(avisoAlCerrar);
            }
        }
        alumnoAMostrar = null;
        avisoAlCerrar = null;
    }

    /**
     * Selecciona al alumno en la tabla; si los filtros lo esconden, primero
     * los quita para que el usuario lo vea.
     */
    private void mostrarAlumno(String noControl)
    {
        seleccionarPorNoControl(noControl);
        if (seleccionado() == null) // lo esconde algún filtro: se quitan
        {
            limpiarFiltros();
            seleccionarPorNoControl(noControl);
        }
        tabla.requestFocusInWindow();
    }

    private void editarSeleccionado()
    {
        if (modoFormularioActivo)
        {
            return;
        }
        Alumno a = alumnoElegido("editar");
        if (a == null || !baseListaParaGuardar("editar alumnos"))
        {
            return;
        }
        alumnoAMostrar = a.getNo_control(); // al cerrar (guarde o no) vuelve a quedar seleccionado
        avisoAlCerrar = null;
        PnlEdicion pnl = new PnlEdicion(controllerAdministracion, carreras, materiasCatalogo, sexos, a,
                guardado ->
                {
                    if (guardado != null)
                    {
                        // se reemplaza en la lista de inmediato y se relee la base en otro hilo
                        todos.replaceAll(x -> x.getNo_control().equals(guardado.getNo_control()) ? guardado : x);
                        avisoAlCerrar = "Cambios guardados: " + guardado.getNombre();
                        recargar(null);
                    }
                    mostrarVistaAlumnos();
                });
        abrirFormulario(pnl);
        // a la derecha queda la ficha con los datos GUARDADOS, para comparar
        mostrarFicha(a);
        accionesFicha.setVisible(false);
        lblFichaGuardada.setVisible(true);
        bloquear("Editando a " + a.getNombre());
        pnl.enfocar();
    }

    private void darBajaSeleccionado()
    {
        if (modoFormularioActivo || trabajando)
        {
            return;
        }
        Alumno a = alumnoElegido("dar de baja");
        if (a == null)
        {
            return;
        }
        Object[] opciones =
        {
            "Sí, dar de baja", "No, cancelar"
        };
        int r = JOptionPane.showOptionDialog(this,
                "¿Dar de baja a " + a.getNombre() + "?\n"
                + "No. de control: " + a.getNo_control() + "\n\n"
                + "Ya no aparecerá en la lista, pero sus datos se conservan en la base de datos.",
                "Confirmar baja", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE,
                null, opciones, opciones[1]); // "No, cancelar" queda como opción por defecto
        if (r != 0)
        {
            return;
        }

        int filaAnterior = tabla.getSelectedRow();
        trabajando = true;
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        lblContador.setText("Dando de baja a " + a.getNombre() + "...");

        // el UPDATE va a la base de datos: en otro hilo
        SwingWorker<Boolean, Void> worker = new SwingWorker<>()
        {
            @Override
            protected Boolean doInBackground() throws AppException
            {
                return controllerAdministracion.darBajaAlumno(a);
            }

            @Override
            protected void done()
            {
                setCursor(null);
                trabajando = false;
                try
                {
                    if (get())
                    {
                        log.info("Alumno con No. Control {} dado de baja", a.getNo_control());
                        todos.removeIf(x -> x.getNo_control().equals(a.getNo_control()));
                        aplicarFiltros();
                        avisar("Se dio de baja a " + a.getNombre());
                        // seleccionar el siguiente alumno para seguir trabajando sin tocar el mouse
                        if (tabla.getRowCount() > 0)
                        {
                            int fila = Math.min(Math.max(filaAnterior, 0), tabla.getRowCount() - 1);
                            tabla.setRowSelectionInterval(fila, fila);
                        }
                        tabla.requestFocusInWindow();
                    } else
                    {
                        error("No se pudo dar de baja", "El alumno ya no existe o ya estaba dado de baja.");
                        recargar(null);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al dar de baja", e);
                    error("No se pudo dar de baja", mensajeDe(e));
                    aplicarFiltros();
                }
            }
        };
        worker.execute();
    }

    /** Texto con los filtros activos (va en el encabezado del PDF). */
    private String descripcionFiltros()
    {
        List<String> f = new ArrayList<>();
        String carrera = texto(cmbCarrera.getSelectedItem());
        String materia = texto(cmbMateria.getSelectedItem());
        if (!txtBuscar.getText().isBlank())
        {
            f.add("búsqueda \"" + txtBuscar.getText().trim() + "\"");
        }
        if (!carrera.isEmpty() && !TODAS.equals(carrera))
        {
            f.add("carrera " + carrera);
        }
        if (!materia.isEmpty() && !TODAS.equals(materia))
        {
            f.add("materia " + materia);
        }
        double min = ((Number) spMin.getValue()).doubleValue(), max = ((Number) spMax.getValue()).doubleValue();
        if (min > 0 || max < 10)
        {
            f.add(String.format(Locale.US, "promedio de %.1f a %.1f", Math.min(min, max), Math.max(min, max)));
        }
        return f.isEmpty() ? "Todos los alumnos" : "Filtros: " + String.join(", ", f);
    }

    private void abrirArchivo(java.io.File archivo)
    {
        try
        {
            if (java.awt.Desktop.isDesktopSupported())
            {
                java.awt.Desktop.getDesktop().open(archivo);
                return;
            }
        } catch (java.io.IOException | RuntimeException e)
        {
            log.warn("No se pudo abrir el PDF", e);
        }
        JOptionPane.showMessageDialog(this, "No se pudo abrir automáticamente.\nBúscalo en:\n"
                + archivo.getAbsolutePath(), "Reporte PDF", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Mensaje verde breve en la esquina inferior derecha (se borra solo). */
    private void avisar(String texto)
    {
        lblEstado.setText(texto);
        Estilos.icono(lblEstado, FontAwesomeSolid.CHECK_CIRCLE, 14);
        if (timerEstado != null)
        {
            timerEstado.stop();
        }
        timerEstado = new javax.swing.Timer(6000, e ->
        {
            lblEstado.setText("");
            lblEstado.setIcon(null);
        });
        timerEstado.setRepeats(false);
        timerEstado.start();
    }

    private static int edad(java.util.Date nacimiento)
    {
        java.time.LocalDate n = new java.sql.Date(nacimiento.getTime()).toLocalDate();
        return java.time.Period.between(n, java.time.LocalDate.now()).getYears();
    }

    /**
     * Celda de la tabla con espacio a los lados y renglones alternados. El
     * semestre va centrado ("3°") y el promedio a la derecha, con 2 decimales
     * y en negritas (en rojo si es reprobatorio, menor a 7).
     */
    private static class CeldaTabla extends DefaultTableCellRenderer
    {

        static final int TEXTO = 0, SEMESTRE = 1, PROMEDIO = 2;
        private static final Color ALTERNO = new Color(0xF4F9FA);
        private static final Color REPROBADO = new Color(0xB42318);
        private final int tipo;

        CeldaTabla(int tipo)
        {
            this.tipo = tipo;
            setHorizontalAlignment(tipo == PROMEDIO ? SwingConstants.RIGHT
                    : (tipo == SEMESTRE ? SwingConstants.CENTER : SwingConstants.LEFT));
        }

        @Override
        public java.awt.Component getTableCellRendererComponent(JTable t, Object valor,
                boolean sel, boolean foco, int fila, int col)
        {
            super.getTableCellRendererComponent(t, valor, sel, false, fila, col);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setFont(tipo == PROMEDIO ? VtnAdministrador.TEXTO.deriveFont(Font.BOLD) : VtnAdministrador.TEXTO);
            if (tipo == PROMEDIO)
            {
                setText(valor instanceof Double ? String.format(Locale.US, "%.2f", (Double) valor) : "");
            } else if (tipo == SEMESTRE)
            {
                setText(valor instanceof Integer && (Integer) valor > 0 ? valor + "°" : "");
            }
            // si el texto no cabe, al dejar el mouse encima se ve completo
            setToolTipText(tipo == TEXTO && valor != null ? valor.toString() : null);
            if (!sel)
            {
                setBackground(fila % 2 == 0 ? Color.WHITE : ALTERNO);
                boolean rojo = tipo == PROMEDIO && valor instanceof Double && (Double) valor < 7;
                setForeground(!t.isEnabled() ? Estilos.GRIS_TEXTO : (rojo ? REPROBADO : Estilos.NEGRO));
            }
            return this;
        }
    }

    // ==================================================================
    // CAMPOS DEL ALUMNO (los usan PnlAlumno y PnlEdicion)
    // Cada campo guarda en sus "client properties" su etiqueta de error, su
    // borde original y su título; así no hacen falta mapas.
    // ==================================================================
    static final ItemCatalogo ELIGE_CARRERA = new ItemCatalogo(0, "Elige una carrera");
    static final Sexo ELIGE_SEXO = new Sexo("", "Elige una opción");

    /**
     * Lo que el .form no puede hacer: opciones de sexo y carrera (llegan del
     * catálogo), una casilla por materia y el interior del calendario. Se
     * llama después de initComponents().
     */
    static void prepararCampos(JDateChooser fecha, JComboBox<Sexo> sexo, JComboBox<ItemCatalogo> carrera,
            JPanel panelMaterias, List<Sexo> sexos, List<ItemCatalogo> carreras, List<ItemCatalogo> materias)
    {
        // ---- fecha: lo de adentro del calendario (el .form no llega ahí) ----
        for (Component c : fecha.getComponents())
        {
            if (c instanceof JTextField)
            {
                c.setFont(TEXTO); // la fuente de títulos cortaba la fecha
                ((JTextField) c).setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 8));
            } else if (c instanceof JButton)
            {
                // botón del calendario dentro del borde, separado por una línea
                JButton b = (JButton) c;
                b.setBorder(BorderFactory.createMatteBorder(0, 2, 0, 0, Estilos.NEGRO));
                b.setPreferredSize(new Dimension(40, 36)); // 4 menos que el campo
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.setToolTipText("Abrir calendario");
            }
        }

        // ---- sexo y carrera: las opciones llegan del catálogo ----
        DefaultComboBoxModel<Sexo> mSexo = new DefaultComboBoxModel<>();
        mSexo.addElement(ELIGE_SEXO);
        if (sexos != null)
        {
            mSexo.addAll(sexos);
        }
        sexo.setModel(mSexo);

        DefaultComboBoxModel<ItemCatalogo> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(ELIGE_CARRERA);
        if (carreras != null)
        {
            mCarreras.addAll(carreras);
        }
        carrera.setModel(mCarreras);

        // ---- materias: una casilla por materia del catálogo, en 2 columnas ----
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                JCheckBox chk = new JCheckBox(m.getNombre());
                chk.putClientProperty("materia", m);
                chk.setOpaque(false);
                chk.setFont(TEXTO);
                chk.setForeground(Estilos.NEGRO);
                chk.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                panelMaterias.add(chk);
            }
        }
        if (panelMaterias.getComponentCount() == 0)
        {
            JLabel sin = new JLabel("  No hay materias activas en el catálogo.");
            sin.setFont(TEXTO);
            sin.setForeground(Estilos.GRIS_TEXTO);
            panelMaterias.getParent().add(sin, BorderLayout.CENTER);
        }
    }

    /** Conecta una celda del .form: título arriba, campo y, abajo, su mensaje rojo. */
    static void registrar(JPanel celda, JLabel titulo, JComponent c, JLabel error)
    {
        // ancho base pequeño: así dos celdas en la misma fila miden lo mismo
        int alto = celda.getPreferredSize().height;
        celda.setPreferredSize(new Dimension(100, alto));
        celda.setMinimumSize(new Dimension(100, alto));
        c.putClientProperty("error", error);
        c.putClientProperty("borde", c.getBorder()); // para regresarlo al corregir
        c.putClientProperty("titulo", titulo);       // la edición lo pinta en ámbar
    }

    /** Las casillas que hay dentro de un componente (las de materias). */
    static List<JCheckBox> casillas(Container c)
    {
        List<JCheckBox> lista = new ArrayList<>();
        for (Component h : c.getComponents())
        {
            if (h instanceof JCheckBox)
            {
                lista.add((JCheckBox) h);
            } else if (h instanceof Container)
            {
                lista.addAll(casillas((Container) h));
            }
        }
        return lista;
    }

    static List<ItemCatalogo> materiasMarcadas(Container c)
    {
        List<ItemCatalogo> marcadas = new ArrayList<>();
        for (JCheckBox chk : casillas(c))
        {
            if (chk.isSelected())
            {
                marcadas.add((ItemCatalogo) chk.getClientProperty("materia"));
            }
        }
        return marcadas;
    }

    /** Bloquea o desbloquea los campos (mientras se guarda). */
    static void habilitar(JComponent[] campos, boolean si)
    {
        for (JComponent c : campos)
        {
            if (c instanceof JScrollPane)
            {
                for (JCheckBox chk : casillas(c))
                {
                    chk.setEnabled(si);
                }
            } else
            {
                c.setEnabled(si);
            }
        }
    }

    /** Ejecuta "r" cada vez que el usuario cambia un campo (y le quita el rojo). */
    static void alCambiar(JComponent[] campos, Runnable r)
    {
        for (JComponent c : campos)
        {
            Runnable cambio = () ->
            {
                quitarError(c);
                r.run();
            };
            if (c instanceof JTextField)
            {
                alEscribir((JTextField) c, cambio);
            } else if (c instanceof JComboBox)
            {
                ((JComboBox<?>) c).addActionListener(e -> cambio.run());
            } else if (c instanceof JDateChooser)
            {
                c.addPropertyChangeListener("date", e -> cambio.run());
            } else
            {
                for (JCheckBox chk : casillas(c))
                {
                    chk.addActionListener(e -> cambio.run());
                }
            }
        }
    }

    /** Ejecuta "r" cada vez que se escribe o se borra en el campo. */
    static void alEscribir(JTextComponent t, Runnable r)
    {
        t.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                r.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
                r.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
                r.run();
            }
        });
    }

    /**
     * Marca un campo en rojo con su mensaje, le pone el cursor y baja la
     * pantalla hasta él (también sirve para errores de la BD).
     */
    static void marcarError(JComponent c, String msg)
    {
        JLabel l = (JLabel) c.getClientProperty("error");
        if (l != null)
        {
            l.setText(msg);
            Estilos.icono(l, FontAwesomeSolid.EXCLAMATION_CIRCLE, 12);
            // baja la pantalla hasta la celda (título, campo y mensaje) para que se vea
            if (l.getParent() instanceof JComponent celda)
            {
                celda.scrollRectToVisible(new java.awt.Rectangle(celda.getSize()));
            }
        }
        c.setBorder(c instanceof JTextField
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ROJO, 2),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8))
                : BorderFactory.createLineBorder(ROJO, 2));
        List<JCheckBox> chk = casillas(c);
        if (c instanceof JDateChooser)
        {
            ((JDateChooser) c).getDateEditor().getUiComponent().requestFocusInWindow();
        } else if (c instanceof JScrollPane && !chk.isEmpty())
        {
            chk.get(0).requestFocusInWindow();
        } else
        {
            c.requestFocusInWindow();
        }
    }

    /** Quita el mensaje rojo de un campo en cuanto el usuario lo corrige. */
    static void quitarError(JComponent c)
    {
        JLabel error = (JLabel) c.getClientProperty("error");
        if (error != null && !" ".equals(error.getText()))
        {
            error.setText(" ");
            error.setIcon(null);
            c.setBorder((Border) c.getClientProperty("borde"));
        }
    }

    static void limpiarErrores(JComponent[] campos)
    {
        for (JComponent c : campos)
        {
            quitarError(c);
        }
    }

    /**
     * Campo de texto que muestra una ayuda gris mientras está vacío.
     */
    static JTextField campoTexto(String ayuda, int columnas)
    {
        return new JTextField(columnas)
        {
            @Override
            protected void paintComponent(java.awt.Graphics g)
            {
                super.paintComponent(g);
                if (getText().isEmpty() && !isFocusOwner() && isEditable())
                {
                    java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setColor(Estilos.GRIS_TEXTO);
                    g2.setFont(getFont().deriveFont(Font.ITALIC));
                    Insets in = getInsets();
                    int y = (getHeight() - g2.getFontMetrics().getHeight()) / 2 + g2.getFontMetrics().getAscent();
                    g2.drawString(ayuda, in.left, y);
                    g2.dispose();
                }
            }

            
            {
                // repintar al entrar/salir para mostrar u ocultar la ayuda
                addFocusListener(new java.awt.event.FocusAdapter()
                {
                    @Override
                    public void focusGained(java.awt.event.FocusEvent e)
                    {
                        repaint();
                    }

                    @Override
                    public void focusLost(java.awt.event.FocusEvent e)
                    {
                        repaint();
                    }
                });
            }
        };
    }

    static void atajo(JComponent c, KeyStroke tecla, String nombre, Runnable r)
    {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(tecla, nombre);
        c.getActionMap().put(nombre, accion(r));
    }

    static AbstractAction accion(Runnable r)
    {
        return new AbstractAction()
        {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e)
            {
                r.run();
            }
        };
    }

    /**
     * Combo con letra normal, margen y el texto "Elige..." en gris (así se
     * nota que todavía no se ha elegido nada).
     *
     * Swing pinta el combo con el cursor encima en azul grisáceo y con la
     * letra de títulos; este renderer "fija" sus colores y su letra para que
     * se vea siempre limpio. El foco se nota con un fondo turquesa muy suave.
     */
    static void estilizarCombo(JComboBox<?> c)
    {
        Estilos.estilizarCombo(c);
        c.setFont(VtnAdministrador.TEXTO);
        c.setBackground(Estilos.CREMA_CLARO);
        c.setRenderer(new DefaultListCellRenderer()
        {
            private boolean fijo = false; // true: ignora los colores que quiera poner Swing

            @Override
            public Component getListCellRendererComponent(JList<?> lista, Object valor, int indice,
                    boolean seleccionado, boolean foco)
            {
                fijo = false;
                super.getListCellRendererComponent(lista, valor, indice, seleccionado, false);
                boolean esAyuda = c.getItemCount() > 0 && valor == c.getItemAt(0);
                setFont(esAyuda ? VtnAdministrador.TEXTO.deriveFont(Font.ITALIC) : VtnAdministrador.TEXTO);
                if (indice < 0)
                {
                    // lo que se ve en el combo cerrado
                    setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 4));
                    setBackground(!c.isEnabled() ? VtnAdministrador.FONDO_INACTIVO
                            : (c.isFocusOwner() ? Estilos.HOVER_SUAVE : Estilos.CREMA_CLARO));
                    setForeground(!c.isEnabled() ? VtnAdministrador.INACTIVO
                            : (esAyuda ? Estilos.GRIS_TEXTO : Estilos.NEGRO));
                    fijo = true;
                } else
                {
                    setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
                    setBackground(seleccionado ? Estilos.AZUL_SUAVE : Color.WHITE);
                    setForeground(esAyuda ? Estilos.GRIS_TEXTO : Estilos.NEGRO);
                }
                return this;
            }

            @Override
            public void setBackground(Color color)
            {
                if (!fijo)
                {
                    super.setBackground(color);
                }
            }

            @Override
            public void setForeground(Color color)
            {
                if (!fijo)
                {
                    super.setForeground(color);
                }
            }

            @Override
            public void setFont(Font font)
            {
                if (!fijo)
                {
                    super.setFont(font);
                }
            }
        });
        // repinta al entrar/salir para mostrar u ocultar el fondo de foco
        c.addFocusListener(new java.awt.event.FocusAdapter()
        {
            @Override
            public void focusGained(java.awt.event.FocusEvent e)
            {
                c.repaint();
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e)
            {
                c.repaint();
            }
        });
        // la lista desplegable se ensancha hasta caber el texto más largo
        // (el combo cerrado conserva su ancho, así no se mueve nada alrededor)
        c.addPopupMenuListener(new PopupMenuListener()
        {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e)
            {
                // después de que Swing le pone a la lista el ancho del combo
                SwingUtilities.invokeLater(() ->
                {
                    if (!(c.getAccessibleContext().getAccessibleChild(0) instanceof javax.swing.plaf.basic.BasicComboPopup popup)
                            || !popup.isShowing())
                    {
                        return;
                    }
                    JScrollPane scroll = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, popup.getList());
                    Insets in = scroll.getInsets();
                    int ancho = popup.getList().getPreferredSize().width + in.left + in.right
                            + (c.getItemCount() > c.getMaximumRowCount() ? scroll.getVerticalScrollBar().getPreferredSize().width : 0);
                    if (ancho > scroll.getWidth())
                    {
                        Dimension tam = new Dimension(ancho, scroll.getHeight());
                        scroll.setPreferredSize(tam);
                        scroll.setMinimumSize(tam);
                        scroll.setMaximumSize(tam);
                        scroll.invalidate(); // sin esto el popup recuerda su ancho anterior
                        popup.pack();
                    }
                });
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e)
            {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e)
            {
            }
        });
        // si lo elegido no cabe en el combo cerrado, el tooltip lo muestra completo
        // (sin pisar un tooltip puesto por otro, como el "Antes decía" de la edición)
        Runnable tooltip = () ->
        {
            String texto = c.getSelectedItem() == null ? null : c.getSelectedItem().toString();
            int flecha = 0;
            for (Component hijo : c.getComponents())
            {
                flecha = hijo instanceof AbstractButton ? hijo.getWidth() : flecha;
            }
            Insets in = c.getInsets();
            boolean cortado = texto != null && c.getWidth() > 0
                    && c.getFontMetrics(c.getFont()).stringWidth(texto) + 10 > c.getWidth() - in.left - in.right - flecha;
            String actual = c.getToolTipText();
            if (actual == null || actual.equals(c.getClientProperty("tooltipCompleto")))
            {
                c.putClientProperty("tooltipCompleto", cortado ? texto : null);
                c.setToolTipText(cortado ? texto : null);
            }
        };
        c.addActionListener(e -> tooltip.run());
        c.addPropertyChangeListener("model", e -> tooltip.run());
        c.addComponentListener(new ComponentAdapter()
        {
            @Override
            public void componentResized(ComponentEvent e)
            {
                tooltip.run();
            }
        });
    }

    /** El campo solo acepta los caracteres indicados y hasta "maximo" de largo. */
    static void soloPermitir(JTextField t, String regexCaracter, int maximo)
    {
        ((AbstractDocument) t.getDocument()).setDocumentFilter(new DocumentFilter()
        {
            @Override
            public void insertString(FilterBypass fb, int ofs, String s, AttributeSet a) throws BadLocationException
            {
                replace(fb, ofs, 0, s, a);
            }

            @Override
            public void replace(FilterBypass fb, int ofs, int largo, String s, AttributeSet a) throws BadLocationException
            {
                if (s == null)
                {
                    super.replace(fb, ofs, largo, s, a);
                    return;
                }
                StringBuilder limpio = new StringBuilder();
                for (char ch : s.toCharArray())
                {
                    if (String.valueOf(ch).matches(regexCaracter))
                    {
                        limpio.append(ch);
                    }
                }
                int cabe = maximo - (fb.getDocument().getLength() - largo);
                if (limpio.length() > cabe)
                {
                    limpio.setLength(Math.max(0, cabe));
                }
                if (limpio.length() < s.length())
                {
                    java.awt.Toolkit.getDefaultToolkit().beep(); // avisa que se ignoró algo
                }
                super.replace(fb, ofs, largo, limpio.toString(), a);
            }
        });
    }

    /** Quita espacios de los lados y deja uno solo entre palabras. */
    static String limpio(String s)
    {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    static String formatoPromedio(double p)
    {
        // 9.0 -> "9", 8.75 -> "8.75"
        String s = String.format(java.util.Locale.US, "%.2f", p);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /**
     * Texto seguro de cualquier objeto (evita "null").
     */
    static String texto(Object o)
    {
        return o == null ? "" : o.toString().trim();
    }

    static List<String> nombresMaterias(List<ItemCatalogo> materias)
    {
        List<String> nombres = new ArrayList<>();
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                if (m != null && m.getNombre() != null)
                {
                    nombres.add(m.getNombre());
                }
            }
        }
        return nombres;
    }

    private void error(String titulo, String msg)
    {
        JOptionPane.showMessageDialog(this, msg, titulo, JOptionPane.ERROR_MESSAGE);
    }
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel accionesFicha;
    private javax.swing.JPanel areaFicha;
    private javax.swing.JPanel areaTabla;
    private javax.swing.JButton btnAviso;
    private javax.swing.JButton btnAviso2;
    private javax.swing.JButton btnFBaja;
    private javax.swing.JButton btnFEditar;
    private javax.swing.JButton btnLimpiar;
    private javax.swing.JButton btnNuevo;
    private javax.swing.JButton btnPdf;
    private javax.swing.JButton btnRegresar;
    private javax.swing.JButton btnRevisar;
    private javax.swing.JComboBox<String> cmbCarrera;
    private javax.swing.JComboBox<String> cmbMateria;
    private javax.swing.JLabel lblA;
    private javax.swing.JLabel lblAvisoAtajo;
    private javax.swing.JLabel lblAvisoBase;
    private javax.swing.JLabel lblAvisoIcono;
    private javax.swing.JLabel lblAvisoTexto;
    private javax.swing.JLabel lblAvisoTitulo;
    private javax.swing.JLabel lblBuscar;
    private javax.swing.JLabel lblCarrera;
    private javax.swing.JLabel lblContador;
    private javax.swing.JLabel lblEstado;
    private javax.swing.JLabel lblFCarrera;
    private javax.swing.JLabel lblFControl;
    private javax.swing.JLabel lblFCorreo;
    private javax.swing.JLabel lblFDomicilio;
    private javax.swing.JLabel lblFEstatus;
    private javax.swing.JLabel lblFFecha;
    private javax.swing.JLabel lblFNombre;
    private javax.swing.JLabel lblFPromedio;
    private javax.swing.JLabel lblFSemestre;
    private javax.swing.JLabel lblFSexo;
    private javax.swing.JLabel lblFichaGuardada;
    private javax.swing.JLabel lblFiltrarPor;
    private javax.swing.JLabel lblGuiaPaso1;
    private javax.swing.JLabel lblGuiaPaso2;
    private javax.swing.JLabel lblGuiaPaso3;
    private javax.swing.JLabel lblGuiaTeclas;
    private javax.swing.JLabel lblGuiaTitulo;
    private javax.swing.JLabel lblMateria;
    private javax.swing.JLabel lblPromedio;
    private javax.swing.JLabel lblTitCarrera;
    private javax.swing.JLabel lblTitCorreo;
    private javax.swing.JLabel lblTitDomicilio;
    private javax.swing.JLabel lblTitMaterias;
    private javax.swing.JLabel lblTitNacimiento;
    private javax.swing.JLabel lblTitPromedio;
    private javax.swing.JLabel lblTitSemestre;
    private javax.swing.JLabel lblTitSexo;
    private javax.swing.JLabel lblTitulo;
    private javax.swing.JLabel lblVaciaIcono;
    private javax.swing.JLabel lblVaciaTexto;
    private javax.swing.JLabel lblVaciaTitulo;
    private javax.swing.JPanel pnlAviso;
    private javax.swing.JPanel pnlAvisoBase;
    private javax.swing.JPanel pnlBarraAcciones;
    private javax.swing.JPanel pnlBarraEstado;
    private javax.swing.JPanel pnlBotonesAviso;
    private javax.swing.JPanel pnlCabecera;
    private javax.swing.JPanel pnlCentro;
    private javax.swing.JPanel pnlCirculoAviso;
    private javax.swing.JPanel pnlContenedorFormulario;
    private javax.swing.JPanel pnlControlFicha;
    private javax.swing.JPanel pnlDatoCarrera;
    private javax.swing.JPanel pnlDatoCorreo;
    private javax.swing.JPanel pnlDatoDomicilio;
    private javax.swing.JPanel pnlDatoMaterias;
    private javax.swing.JPanel pnlDatoNacimiento;
    private javax.swing.JPanel pnlDatoSemestre;
    private javax.swing.JPanel pnlDatoSexo;
    private javax.swing.JPanel pnlDatosFicha;
    private javax.swing.JPanel pnlDer;
    private javax.swing.JPanel pnlDerCentrado;
    private javax.swing.JPanel pnlDivisor;
    private javax.swing.JPanel pnlDosColumnas;
    private javax.swing.JPanel pnlEstatus;
    private javax.swing.JPanel pnlFicha;
    private javax.swing.JPanel pnlFichaVacia;
    private javax.swing.JPanel pnlFiltros;
    private javax.swing.JPanel pnlGuia;
    private javax.swing.JPanel pnlIdentidadFicha;
    private javax.swing.JPanel pnlIzq;
    private javax.swing.JPanel pnlIzqCentrado;
    private javax.swing.JPanel pnlLineaSeparador;
    private javax.swing.JPanel pnlNorte;
    private javax.swing.JPanel pnlPromArriba;
    private javax.swing.JPanel pnlPromBox;
    private javax.swing.JPanel pnlRevisar;
    private javax.swing.JPanel pnlSeparador;
    private javax.swing.JPanel pnlTarjetaFicha;
    private javax.swing.JPanel pnlTarjetaTabla;
    private javax.swing.Box.Filler rellenoFicha;
    private javax.swing.Box.Filler rellenoGuia;
    private javax.swing.JScrollPane scrollFicha;
    private javax.swing.JScrollPane scrollTabla;
    private javax.swing.JSpinner spMax;
    private javax.swing.JSpinner spMin;
    private javax.swing.JTable tabla;
    private javax.swing.JTextField txtBuscar;
    private javax.swing.JTextArea txtFMaterias;
    // End of variables declaration//GEN-END:variables

    /**
     * Panel que se ajusta al ancho del área visible de un JScrollPane: así el
     * contenido nunca se corta a la derecha (los textos largos bajan de renglón)
     * y solo se desplaza hacia abajo si no cabe.
     *
     * Lo usan la ficha de VtnAdministrador, los pasos de PnlAlumno y el cuerpo de
     * PnlEdicion. Es public static con constructor vacío para que los .form lo
     * puedan crear (new views.VtnAdministrador.PanelAjustable()).
     */
    public static class PanelAjustable extends JPanel implements javax.swing.Scrollable
    {

        public PanelAjustable()
        {
            super(new java.awt.BorderLayout());
        }

        @Override
        public Dimension getPreferredScrollableViewportSize()
        {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int orientacion, int dir)
        {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int orientacion, int dir)
        {
            return r.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth()
        {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight()
        {
            // si sobra alto, ocupa todo; si falta, se desplaza
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }
}

package views;

import controller.AlumnoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import model.Alumno;
import model.Domicilio;
import model.ItemCatalogo;
import model.Sexo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import validaciones.ValidadorAlumno;

/**
 * ALTA de un alumno en 3 pasos, DENTRO de la ventana principal (no es una
 * ventana emergente: VtnAdministrador lo pone en el lugar de la tabla):
 *
 * 1) Datos personales: nombre, apellidos, fecha de nacimiento, sexo y correo.
 * 2) Domicilio: calle con número y código postal.
 * 3) Datos académicos: carrera, semestre, promedio y materias.
 *
 * El diseño está en PnlAlumno.form (ábrelo con el diseñador de NetBeans). Los
 * campos se crean ahí; después prepararCampos() les pone estilo, las
 * opciones de los combos y las casillas de materias.
 *
 * - "Siguiente" solo avanza si el paso está bien; si no, marca en rojo qué
 * corregir y pone el cursor ahí.
 * - El No. de control NO se pide: lo genera la base de datos y se muestra al
 * guardar.
 * - Guardar se hace en OTRO HILO (SwingWorker): la ventana no se congela y el
 * botón dice "Guardando..." mientras tanto.
 *
 * Al guardar avisa a VtnAdministrador con "alTerminar(alumno)" y pregunta qué
 * sigue: volver a la lista (opción por defecto) o registrar otro. Para salir
 * llama "alTerminar(null)". Enter = Siguiente / Guardar, Esc = Cancelar.
 */
public class PnlAlumno extends javax.swing.JPanel
{

    private static final Logger log = LoggerFactory.getLogger(PnlAlumno.class);

    private static final ItemCatalogo ELIGE_CARRERA = new ItemCatalogo(0, "Elige una carrera");
    private static final Sexo ELIGE_SEXO = new Sexo("", "Elige una opción");

    private static final String[] NOMBRE_PASO =
    {
        "", "DATOS PERSONALES", "DOMICILIO", "DATOS ACADÉMICOS"
    };
    private static final String[] AYUDA_PASO =
    {
        "",
        "Completa los datos personales y presiona Siguiente",
        "Escribe el domicilio y presiona Siguiente",
        "Elige carrera, semestre y materias, y presiona Guardar alumno"
    };

    private final AlumnoController controller;
    // casillas de materias (salen del catálogo, por eso se crean en código)
    private final List<JCheckBox> chkMaterias = new ArrayList<>();
    // mensaje de error y borde original de cada campo
    private final Map<JComponent, JLabel> errores = new LinkedHashMap<>();
    private final Map<JComponent, Border> bordes = new LinkedHashMap<>();
    private final Consumer<Alumno> alTerminar; // se llama al guardar (alumno) o cancelar (null)

    private int pasoActual = 1;
    private boolean guardando = false;
    private IntConsumer alCambiarPaso;      // avisa a la ventana en qué paso vamos

    public PnlAlumno(AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, List<Sexo> sexos, Consumer<Alumno> alTerminar)
    {
        this.controller = controller;
        this.alTerminar = alTerminar;
        initComponents();
        prepararCampos(carreras, materias, sexos);

        // cada celda del .form: título, campo y mensaje de error
        registrar(pnlCeldaNombre, txtNombre, lblErrNombre);
        registrar(pnlCeldaApPat, txtApPat, lblErrApPat);
        registrar(pnlCeldaApMat, txtApMat, lblErrApMat);
        registrar(pnlCeldaNacimiento, dcNacimiento, lblErrNacimiento);
        registrar(pnlCeldaSexo, cmbSexo, lblErrSexo);
        registrar(pnlCeldaCorreo, txtCorreo, lblErrCorreo);
        registrar(pnlCeldaCalle, txtCalle, lblErrCalle);
        registrar(pnlCeldaCp, txtCp, lblErrCp);
        registrar(pnlCeldaCarrera, cmbCarrera, lblErrCarrera);
        registrar(pnlCeldaSemestre, cmbSemestre, lblErrSemestre);
        registrar(pnlCeldaPromedio, txtPromedio, lblErrPromedio);
        registrar(pnlCeldaMaterias, spMaterias, lblErrMaterias);

        // Esc cancela mientras el cursor esté dentro del formulario
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getActionMap().put("cancelar", VtnAdministrador.accion(this::pedirCerrar));

        alCambiar(() -> lblExito.setVisible(lblExito.isVisible() && !hayDatos()));
        actualizarVistaPasos();
    }

    /** La ventana se entera de en qué paso va el usuario (para su guía). */
    public void setAlCambiarPaso(IntConsumer accion)
    {
        this.alCambiarPaso = accion;
        accion.accept(pasoActual);
    }

    /** Pone el cursor en el primer campo del paso actual. */
    public void enfocar()
    {
        SwingUtilities.invokeLater(() -> primerCampo().requestFocusInWindow());
    }

    private JComponent primerCampo()
    {
        switch (pasoActual)
        {
            case 1:
                return txtNombre;
            case 2:
                return txtCalle;
            default:
                return cmbCarrera;
        }
    }

    private void actualizarBotonPorDefecto()
    {
        if (SwingUtilities.getRootPane(this) != null)
        {
            SwingUtilities.getRootPane(this).setDefaultButton(pasoActual < 3 ? btnSiguiente : btnGuardar);
        }
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        actualizarBotonPorDefecto();
    }

    @Override
    public void removeNotify()
    {
        if (SwingUtilities.getRootPane(this) != null)
        {
            JButton def = SwingUtilities.getRootPane(this).getDefaultButton();
            if (def == btnGuardar || def == btnSiguiente)
            {
                SwingUtilities.getRootPane(this).setDefaultButton(null);
            }
        }
        super.removeNotify();
    }

    // ==================================================================
    // CAMPOS: estilo, leer, errores en rojo
    // ==================================================================
    /**
     * Lo que el .form no puede hacer: opciones de sexo y carrera (llegan del
     * catálogo), casillas de materias y el interior del calendario. Va después
     * de initComponents() (el estilo de cada campo ya está en el .form).
     */
    private void prepararCampos(List<ItemCatalogo> carreras, List<ItemCatalogo> materias, List<Sexo> sexos)
    {
        // ---- fecha: lo de adentro del calendario (el .form no llega ahí) ----
        for (Component c : dcNacimiento.getComponents())
        {
            if (c instanceof JTextField)
            {
                c.setFont(VtnAdministrador.TEXTO); // la fuente de títulos cortaba la fecha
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
            for (Sexo s : sexos)
            {
                mSexo.addElement(s);
            }
        }
        cmbSexo.setModel(mSexo);

        DefaultComboBoxModel<ItemCatalogo> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(ELIGE_CARRERA);
        if (carreras != null)
        {
            for (ItemCatalogo c : carreras)
            {
                mCarreras.addElement(c);
            }
        }
        cmbCarrera.setModel(mCarreras);

        // ---- materias: una casilla por materia del catálogo, en 2 columnas ----
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                JCheckBox chk = new JCheckBox(m.getNombre());
                chk.putClientProperty("materia", m);
                chk.setOpaque(false);
                chk.setFont(VtnAdministrador.TEXTO);
                chk.setForeground(Estilos.NEGRO);
                chk.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                chkMaterias.add(chk);
                panelMaterias.add(chk);
            }
        }
        if (chkMaterias.isEmpty())
        {
            JLabel sin = new JLabel("  No hay materias activas en el catálogo.");
            sin.setFont(VtnAdministrador.TEXTO);
            sin.setForeground(Estilos.GRIS_TEXTO);
            pnlMateriasFondo.add(sin, BorderLayout.CENTER);
        }
    }

    /**
     * Conecta una celda del .form: el campo y, abajo, la etiqueta de su
     * mensaje rojo.
     */
    private void registrar(JPanel celda, JComponent c, JLabel error)
    {
        // ancho base pequeño: así dos celdas en la misma fila miden lo mismo
        int alto = celda.getPreferredSize().height;
        celda.setPreferredSize(new Dimension(100, alto));
        celda.setMinimumSize(new Dimension(100, alto));
        errores.put(c, error);
        bordes.put(c, c.getBorder());
    }

    private JTextField[] textos()
    {
        return new JTextField[]
        {
            txtNombre, txtApPat, txtApMat, txtCorreo, txtCalle, txtCp, txtPromedio
        };
    }


    /**
     * Arma el alumno con lo capturado (nombres y calle en MAYÚSCULAS, correo
     * en minúsculas, como los guarda la base). Se llama después de los if del botón.
     */
    private Alumno leer(String noControl)
    {
        String apMat = VtnAdministrador.limpio(txtApMat.getText()).toUpperCase();
        return new Alumno(
                noControl,
                VtnAdministrador.limpio(txtNombre.getText()).toUpperCase(),
                VtnAdministrador.limpio(txtApPat.getText()).toUpperCase(),
                apMat.isEmpty() ? null : apMat,
                txtCorreo.getText().trim().toLowerCase(),
                (Sexo) cmbSexo.getSelectedItem(),
                (ItemCatalogo) cmbCarrera.getSelectedItem(),
                cmbSemestre.getSelectedIndex(),
                ValidadorAlumno.promedioValido(txtPromedio.getText()),
                dcNacimiento.getDate(),
                materiasMarcadas(),
                new Domicilio(VtnAdministrador.limpio(txtCalle.getText()).toUpperCase(), txtCp.getText().trim()));
    }


    private List<ItemCatalogo> materiasMarcadas()
    {
        List<ItemCatalogo> marcadas = new ArrayList<>();
        for (JCheckBox chk : chkMaterias)
        {
            if (chk.isSelected())
            {
                marcadas.add((ItemCatalogo) chk.getClientProperty("materia"));
            }
        }
        return marcadas;
    }


    /** Bloquea o desbloquea todos los campos (mientras se guarda). */
    private void setHabilitado(boolean si)
    {
        for (JComponent c : new JComponent[]
        {
            txtNombre, txtApPat, txtApMat, dcNacimiento, cmbSexo, txtCorreo,
            txtCalle, txtCp, cmbCarrera, cmbSemestre, txtPromedio
        })
        {
            c.setEnabled(si);
        }
        for (JCheckBox chk : chkMaterias)
        {
            chk.setEnabled(si);
        }
    }


    /** Ejecuta "r" cada vez que el usuario cambia cualquier campo. */
    private void alCambiar(Runnable r)
    {
        for (JTextField t : textos())
        {
            t.getDocument().addDocumentListener(new DocumentListener()
            {
                @Override
                public void insertUpdate(DocumentEvent e)
                {
                    quitarError(t);
                    r.run();
                }

                @Override
                public void removeUpdate(DocumentEvent e)
                {
                    quitarError(t);
                    r.run();
                }

                @Override
                public void changedUpdate(DocumentEvent e)
                {
                }
            });
        }
        for (JComboBox<?> c : new JComboBox<?>[]
        {
            cmbSexo, cmbCarrera, cmbSemestre
        })
        {
            c.addActionListener(e ->
            {
                quitarError(c);
                r.run();
            });
        }
        dcNacimiento.addPropertyChangeListener("date", e ->
        {
            quitarError(dcNacimiento);
            r.run();
        });
        for (JCheckBox chk : chkMaterias)
        {
            chk.addActionListener(e ->
            {
                quitarError(spMaterias);
                r.run();
            });
        }
    }


    /**
     * Marca un campo en rojo con su mensaje y le pone el cursor (también sirve
     * para errores de la BD).
     */
    private void marcarError(JComponent c, String msg)
    {
        JLabel l = errores.get(c);
        if (l != null)
        {
            l.setText(msg);
            Estilos.icono(l, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.EXCLAMATION_CIRCLE, 12);
            // baja la pantalla hasta la celda (título, campo y mensaje) para que se vea
            if (l.getParent() instanceof JComponent celda)
            {
                celda.scrollRectToVisible(new java.awt.Rectangle(celda.getSize()));
            }
        }
        c.setBorder(c instanceof JTextField
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(VtnAdministrador.ROJO, 2),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8))
                : BorderFactory.createLineBorder(VtnAdministrador.ROJO, 2));
        if (c == dcNacimiento)
        {
            dcNacimiento.getDateEditor().getUiComponent().requestFocusInWindow();
        } else if (c == spMaterias && !chkMaterias.isEmpty())
        {
            chkMaterias.get(0).requestFocusInWindow();
        } else
        {
            c.requestFocusInWindow();
        }
    }


    /** Quita el mensaje rojo de un solo campo en cuanto el usuario lo corrige. */
    private void quitarError(JComponent c)
    {
        JLabel error = errores.get(c);
        if (error != null && !" ".equals(error.getText()))
        {
            error.setText(" ");
            error.setIcon(null);
            c.setBorder(bordes.get(c));
        }
    }


    private void limpiarErrores()
    {
        for (JComponent c : errores.keySet())
        {
            quitarError(c);
        }
    }


    /** ¿El usuario ya escribió o eligió algo? (para preguntar antes de salir) */
    private boolean hayDatos()
    {
        for (JTextField t : textos())
        {
            if (!t.getText().isBlank())
            {
                return true;
            }
        }
        return dcNacimiento.getDate() != null || cmbSexo.getSelectedIndex() > 0
                || cmbCarrera.getSelectedIndex() > 0 || cmbSemestre.getSelectedIndex() > 0
                || !materiasMarcadas().isEmpty();
    }


    private void limpiar()
    {
        for (JTextField t : textos())
        {
            t.setText("");
        }
        dcNacimiento.setDate(null);
        cmbSexo.setSelectedIndex(0);
        cmbCarrera.setSelectedIndex(0);
        cmbSemestre.setSelectedIndex(0);
        for (JCheckBox chk : chkMaterias)
        {
            chk.setSelected(false);
        }
        limpiarErrores();
    }


    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents()
    {
        java.awt.GridBagConstraints gridBagConstraints;

        pnlEncabezado = new javax.swing.JPanel();
        lblTitulo = new javax.swing.JLabel();
        indicador = new views.PnlAlumno.IndicadorPasos();
        pnlCards = new javax.swing.JPanel();
        scrollPaso1 = new javax.swing.JScrollPane();
        pnlAjustablePaso1 = new views.VtnAdministrador.PanelAjustable();
        pnlPaso1 = new javax.swing.JPanel();
        lblBarraPaso1 = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblBarraPaso1); // barra negra con texto blanco
        lblAyudaPaso1 = new javax.swing.JLabel();
        lblExito = new javax.swing.JLabel();
        pnlCeldaNombre = new javax.swing.JPanel();
        lblTitNombre = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitNombre);
        txtNombre = views.VtnAdministrador.campoTexto("Ej. Luis Alberto", 16);
        estilos.Estilos.estilizarCampo(txtNombre);
        lblErrNombre = new javax.swing.JLabel();
        pnlCeldaApPat = new javax.swing.JPanel();
        lblTitApPat = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitApPat);
        txtApPat = views.VtnAdministrador.campoTexto("Ej. Estrada", 16);
        estilos.Estilos.estilizarCampo(txtApPat);
        lblErrApPat = new javax.swing.JLabel();
        pnlCeldaApMat = new javax.swing.JPanel();
        lblTitApMat = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitApMat);
        txtApMat = views.VtnAdministrador.campoTexto("Ej. Peña  (si no tiene, déjalo vacío)", 16);
        estilos.Estilos.estilizarCampo(txtApMat);
        lblErrApMat = new javax.swing.JLabel();
        pnlCeldaNacimiento = new javax.swing.JPanel();
        lblTitNacimiento = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitNacimiento);
        dcNacimiento = new com.toedter.calendar.JDateChooser();
        estilos.Estilos.estilizarFecha(dcNacimiento);
        lblErrNacimiento = new javax.swing.JLabel();
        pnlCeldaSexo = new javax.swing.JPanel();
        lblTitSexo = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitSexo);
        cmbSexo = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbSexo);
        lblErrSexo = new javax.swing.JLabel();
        pnlCeldaCorreo = new javax.swing.JPanel();
        lblTitCorreo = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCorreo);
        txtCorreo = views.VtnAdministrador.campoTexto("Ej. luis.estrada@gmail.com", 16);
        estilos.Estilos.estilizarCampo(txtCorreo);
        lblErrCorreo = new javax.swing.JLabel();
        rellenoPaso1 = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        scrollPaso2 = new javax.swing.JScrollPane();
        pnlAjustablePaso2 = new views.VtnAdministrador.PanelAjustable();
        pnlPaso2 = new javax.swing.JPanel();
        lblBarraPaso2 = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblBarraPaso2); // barra negra con texto blanco
        lblAyudaPaso2 = new javax.swing.JLabel();
        pnlCeldaCalle = new javax.swing.JPanel();
        lblTitCalle = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCalle);
        txtCalle = views.VtnAdministrador.campoTexto("Ej. Av. Reforma 123", 16);
        estilos.Estilos.estilizarCampo(txtCalle);
        lblErrCalle = new javax.swing.JLabel();
        pnlCeldaCp = new javax.swing.JPanel();
        lblTitCp = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCp);
        txtCp = views.VtnAdministrador.campoTexto("5 números, ej. 50050", 6);
        estilos.Estilos.estilizarCampo(txtCp);
        views.VtnAdministrador.soloPermitir(txtCp, "[0-9]", 5); // el C.P. no acepta letras ni más de 5
        lblErrCp = new javax.swing.JLabel();
        lblNotaCp = new javax.swing.JLabel();
        rellenoPaso2 = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        scrollPaso3 = new javax.swing.JScrollPane();
        pnlAjustablePaso3 = new views.VtnAdministrador.PanelAjustable();
        pnlPaso3 = new javax.swing.JPanel();
        lblBarraPaso3 = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblBarraPaso3); // barra negra con texto blanco
        lblAyudaPaso3 = new javax.swing.JLabel();
        pnlCeldaCarrera = new javax.swing.JPanel();
        lblTitCarrera = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCarrera);
        cmbCarrera = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbCarrera);
        lblErrCarrera = new javax.swing.JLabel();
        pnlCeldaSemestre = new javax.swing.JPanel();
        lblTitSemestre = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitSemestre);
        cmbSemestre = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbSemestre);
        lblErrSemestre = new javax.swing.JLabel();
        pnlCeldaPromedio = new javax.swing.JPanel();
        lblTitPromedio = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitPromedio);
        txtPromedio = views.VtnAdministrador.campoTexto("Ej. 8.5", 6);
        estilos.Estilos.estilizarCampo(txtPromedio);
        views.VtnAdministrador.soloPermitir(txtPromedio, "[0-9.,]", 5); // solo números y punto
        lblErrPromedio = new javax.swing.JLabel();
        pnlCeldaMaterias = new javax.swing.JPanel();
        lblTitMaterias = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitMaterias);
        spMaterias = new javax.swing.JScrollPane();
        estilos.Estilos.estilizarScroll(spMaterias);
        pnlMateriasFondo = new javax.swing.JPanel();
        panelMaterias = new javax.swing.JPanel();
        lblErrMaterias = new javax.swing.JLabel();
        rellenoPaso3 = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        pnlPie = new javax.swing.JPanel();
        lblResumen = new javax.swing.JLabel();
        pnlBotones = new javax.swing.JPanel();
        btnAnterior = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnAnterior);
        btnCancelar = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnCancelar);
        btnSiguiente = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnSiguiente);
        btnGuardar = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnGuardar);

        setBackground(estilos.Estilos.CREMA_CLARO);
        setLayout(new java.awt.BorderLayout());

        pnlEncabezado.setOpaque(false);
        pnlEncabezado.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 2, 0, estilos.Estilos.NEGRO), javax.swing.BorderFactory.createEmptyBorder(10, 22, 10, 22)));
        pnlEncabezado.setLayout(new java.awt.BorderLayout(0, 6));

        lblTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 28));
        lblTitulo.setForeground(estilos.Estilos.AZUL);
        lblTitulo.setText("NUEVO ALUMNO");
        pnlEncabezado.add(lblTitulo, java.awt.BorderLayout.NORTH);

        pnlEncabezado.add(indicador, java.awt.BorderLayout.CENTER);
        add(pnlEncabezado, java.awt.BorderLayout.NORTH);

        pnlCards.setOpaque(false);
        pnlCards.setLayout(new java.awt.CardLayout());

        scrollPaso1.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scrollPaso1.setOpaque(false);
        scrollPaso1.getViewport().setOpaque(false);
        scrollPaso1.getVerticalScrollBar().setUnitIncrement(16);

        pnlAjustablePaso1.setOpaque(false);
        pnlAjustablePaso1.setLayout(new java.awt.BorderLayout());

        pnlPaso1.setOpaque(false);
        pnlPaso1.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 22, 6, 22));
        pnlPaso1.setLayout(new java.awt.GridBagLayout());

        lblBarraPaso1.setForeground(java.awt.Color.WHITE);
        lblBarraPaso1.setIconTextGap(10);
        lblBarraPaso1.setText("DATOS PERSONALES");
        estilos.Estilos.icono(lblBarraPaso1, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ID_CARD, 18);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 6, 0);
        pnlPaso1.add(lblBarraPaso1, gridBagConstraints);

        lblAyudaPaso1.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblAyudaPaso1.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblAyudaPaso1.setIconTextGap(8);
        lblAyudaPaso1.setText("Escríbelos como aparecen en el acta de nacimiento del alumno.");
        estilos.Estilos.icono(lblAyudaPaso1, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.INFO_CIRCLE, 14);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 2, 10, 0);
        pnlPaso1.add(lblAyudaPaso1, gridBagConstraints);

        lblExito.setBackground(new java.awt.Color(0xE3F4EA));
        lblExito.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblExito.setForeground(new java.awt.Color(0x14532D));
        lblExito.setIconTextGap(10);
        lblExito.setOpaque(true);
        lblExito.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0x1D7A3A), 2), javax.swing.BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        estilos.Estilos.icono(lblExito, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.CHECK_CIRCLE, 20);
        lblExito.setVisible(false); // aviso verde: aparece después de guardar
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 10, 0);
        pnlPaso1.add(lblExito, gridBagConstraints);

        pnlCeldaNombre.setOpaque(false);
        pnlCeldaNombre.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitNombre.setText("NOMBRE(S)");
        lblTitNombre.setLabelFor(txtNombre);
        pnlCeldaNombre.add(lblTitNombre, java.awt.BorderLayout.NORTH);

        txtNombre.setFont(views.VtnAdministrador.TEXTO);
        txtNombre.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtNombre.setMinimumSize(new java.awt.Dimension(120, 40));
        txtNombre.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaNombre.add(txtNombre, java.awt.BorderLayout.CENTER);

        lblErrNombre.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrNombre.setForeground(views.VtnAdministrador.ROJO);
        lblErrNombre.setText(" ");
        pnlCeldaNombre.add(lblErrNombre, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        pnlPaso1.add(pnlCeldaNombre, gridBagConstraints);

        pnlCeldaApPat.setOpaque(false);
        pnlCeldaApPat.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitApPat.setText("APELLIDO PATERNO");
        lblTitApPat.setLabelFor(txtApPat);
        pnlCeldaApPat.add(lblTitApPat, java.awt.BorderLayout.NORTH);

        txtApPat.setFont(views.VtnAdministrador.TEXTO);
        txtApPat.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtApPat.setMinimumSize(new java.awt.Dimension(120, 40));
        txtApPat.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaApPat.add(txtApPat, java.awt.BorderLayout.CENTER);

        lblErrApPat.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrApPat.setForeground(views.VtnAdministrador.ROJO);
        lblErrApPat.setText(" ");
        pnlCeldaApPat.add(lblErrApPat, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        pnlPaso1.add(pnlCeldaApPat, gridBagConstraints);

        pnlCeldaApMat.setOpaque(false);
        pnlCeldaApMat.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitApMat.setText("APELLIDO MATERNO (OPCIONAL)");
        lblTitApMat.setLabelFor(txtApMat);
        pnlCeldaApMat.add(lblTitApMat, java.awt.BorderLayout.NORTH);

        txtApMat.setFont(views.VtnAdministrador.TEXTO);
        txtApMat.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtApMat.setMinimumSize(new java.awt.Dimension(120, 40));
        txtApMat.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaApMat.add(txtApMat, java.awt.BorderLayout.CENTER);

        lblErrApMat.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrApMat.setForeground(views.VtnAdministrador.ROJO);
        lblErrApMat.setText(" ");
        pnlCeldaApMat.add(lblErrApMat, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        pnlPaso1.add(pnlCeldaApMat, gridBagConstraints);

        pnlCeldaNacimiento.setOpaque(false);
        pnlCeldaNacimiento.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitNacimiento.setText("FECHA DE NACIMIENTO");
        lblTitNacimiento.setLabelFor(dcNacimiento);
        pnlCeldaNacimiento.add(lblTitNacimiento, java.awt.BorderLayout.NORTH);

        dcNacimiento.setDateFormatString("dd/MM/yyyy");
        dcNacimiento.setToolTipText("Escribe la fecha (dd/mm/aaaa) o elígela con el calendario");
        dcNacimiento.setMinimumSize(new java.awt.Dimension(120, 40));
        dcNacimiento.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaNacimiento.add(dcNacimiento, java.awt.BorderLayout.CENTER);

        lblErrNacimiento.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrNacimiento.setForeground(views.VtnAdministrador.ROJO);
        lblErrNacimiento.setText(" ");
        pnlCeldaNacimiento.add(lblErrNacimiento, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        pnlPaso1.add(pnlCeldaNacimiento, gridBagConstraints);

        pnlCeldaSexo.setOpaque(false);
        pnlCeldaSexo.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitSexo.setText("SEXO");
        lblTitSexo.setLabelFor(cmbSexo);
        pnlCeldaSexo.add(lblTitSexo, java.awt.BorderLayout.NORTH);

        cmbSexo.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbSexo.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaSexo.add(cmbSexo, java.awt.BorderLayout.CENTER);

        lblErrSexo.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrSexo.setForeground(views.VtnAdministrador.ROJO);
        lblErrSexo.setText(" ");
        pnlCeldaSexo.add(lblErrSexo, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        pnlPaso1.add(pnlCeldaSexo, gridBagConstraints);

        pnlCeldaCorreo.setOpaque(false);
        pnlCeldaCorreo.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCorreo.setText("CORREO ELECTRÓNICO");
        lblTitCorreo.setLabelFor(txtCorreo);
        pnlCeldaCorreo.add(lblTitCorreo, java.awt.BorderLayout.NORTH);

        txtCorreo.setFont(views.VtnAdministrador.TEXTO);
        txtCorreo.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCorreo.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCorreo.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCorreo.add(txtCorreo, java.awt.BorderLayout.CENTER);

        lblErrCorreo.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCorreo.setForeground(views.VtnAdministrador.ROJO);
        lblErrCorreo.setText(" ");
        pnlCeldaCorreo.add(lblErrCorreo, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        pnlPaso1.add(pnlCeldaCorreo, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 7;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pnlPaso1.add(rellenoPaso1, gridBagConstraints);
        pnlAjustablePaso1.add(pnlPaso1, java.awt.BorderLayout.CENTER);
        scrollPaso1.setViewportView(pnlAjustablePaso1);
        pnlCards.add(scrollPaso1, "1");

        scrollPaso2.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scrollPaso2.setOpaque(false);
        scrollPaso2.getViewport().setOpaque(false);
        scrollPaso2.getVerticalScrollBar().setUnitIncrement(16);

        pnlAjustablePaso2.setOpaque(false);
        pnlAjustablePaso2.setLayout(new java.awt.BorderLayout());

        pnlPaso2.setOpaque(false);
        pnlPaso2.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 22, 6, 22));
        pnlPaso2.setLayout(new java.awt.GridBagLayout());

        lblBarraPaso2.setForeground(java.awt.Color.WHITE);
        lblBarraPaso2.setIconTextGap(10);
        lblBarraPaso2.setText("DOMICILIO");
        estilos.Estilos.icono(lblBarraPaso2, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.HOME, 18);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 6, 0);
        pnlPaso2.add(lblBarraPaso2, gridBagConstraints);

        lblAyudaPaso2.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblAyudaPaso2.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblAyudaPaso2.setIconTextGap(8);
        lblAyudaPaso2.setText("Dónde vive el alumno. La colonia y el municipio se sacan del código postal.");
        estilos.Estilos.icono(lblAyudaPaso2, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.INFO_CIRCLE, 14);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 2, 10, 0);
        pnlPaso2.add(lblAyudaPaso2, gridBagConstraints);

        pnlCeldaCalle.setOpaque(false);
        pnlCeldaCalle.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCalle.setText("CALLE Y NÚMERO");
        lblTitCalle.setLabelFor(txtCalle);
        pnlCeldaCalle.add(lblTitCalle, java.awt.BorderLayout.NORTH);

        txtCalle.setFont(views.VtnAdministrador.TEXTO);
        txtCalle.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCalle.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCalle.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCalle.add(txtCalle, java.awt.BorderLayout.CENTER);

        lblErrCalle.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCalle.setForeground(views.VtnAdministrador.ROJO);
        lblErrCalle.setText(" ");
        pnlCeldaCalle.add(lblErrCalle, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        pnlPaso2.add(pnlCeldaCalle, gridBagConstraints);

        pnlCeldaCp.setOpaque(false);
        pnlCeldaCp.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCp.setText("CÓDIGO POSTAL");
        lblTitCp.setLabelFor(txtCp);
        pnlCeldaCp.add(lblTitCp, java.awt.BorderLayout.NORTH);

        txtCp.setFont(views.VtnAdministrador.TEXTO);
        txtCp.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCp.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCp.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCp.add(txtCp, java.awt.BorderLayout.CENTER);

        lblErrCp.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCp.setForeground(views.VtnAdministrador.ROJO);
        lblErrCp.setText(" ");
        pnlCeldaCp.add(lblErrCp, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        pnlPaso2.add(pnlCeldaCp, gridBagConstraints);

        lblNotaCp.setFont(views.VtnAdministrador.TEXTO.deriveFont(13f));
        lblNotaCp.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblNotaCp.setIconTextGap(8);
        lblNotaCp.setText("<html>¿No lo sabes? Búscalo en el recibo de luz o agua del alumno.</html>");
        lblNotaCp.setBorder(javax.swing.BorderFactory.createEmptyBorder(22, 4, 0, 0));
        estilos.Estilos.icono(lblNotaCp, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.LIGHTBULB, 14);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        pnlPaso2.add(lblNotaCp, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pnlPaso2.add(rellenoPaso2, gridBagConstraints);
        pnlAjustablePaso2.add(pnlPaso2, java.awt.BorderLayout.CENTER);
        scrollPaso2.setViewportView(pnlAjustablePaso2);
        pnlCards.add(scrollPaso2, "2");

        scrollPaso3.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scrollPaso3.setOpaque(false);
        scrollPaso3.getViewport().setOpaque(false);
        scrollPaso3.getVerticalScrollBar().setUnitIncrement(16);

        pnlAjustablePaso3.setOpaque(false);
        pnlAjustablePaso3.setLayout(new java.awt.BorderLayout());

        pnlPaso3.setOpaque(false);
        pnlPaso3.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 22, 6, 22));
        pnlPaso3.setLayout(new java.awt.GridBagLayout());

        lblBarraPaso3.setForeground(java.awt.Color.WHITE);
        lblBarraPaso3.setIconTextGap(10);
        lblBarraPaso3.setText("DATOS ACADÉMICOS");
        estilos.Estilos.icono(lblBarraPaso3, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.GRADUATION_CAP, 18);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 6, 0);
        pnlPaso3.add(lblBarraPaso3, gridBagConstraints);

        lblAyudaPaso3.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblAyudaPaso3.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblAyudaPaso3.setIconTextGap(8);
        lblAyudaPaso3.setText("El No. de control no se escribe: el sistema lo asigna al guardar.");
        estilos.Estilos.icono(lblAyudaPaso3, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.INFO_CIRCLE, 14);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 2, 10, 0);
        pnlPaso3.add(lblAyudaPaso3, gridBagConstraints);

        pnlCeldaCarrera.setOpaque(false);
        pnlCeldaCarrera.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCarrera.setText("CARRERA");
        lblTitCarrera.setLabelFor(cmbCarrera);
        pnlCeldaCarrera.add(lblTitCarrera, java.awt.BorderLayout.NORTH);

        cmbCarrera.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbCarrera.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCarrera.add(cmbCarrera, java.awt.BorderLayout.CENTER);

        lblErrCarrera.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCarrera.setForeground(views.VtnAdministrador.ROJO);
        lblErrCarrera.setText(" ");
        pnlCeldaCarrera.add(lblErrCarrera, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        pnlPaso3.add(pnlCeldaCarrera, gridBagConstraints);

        pnlCeldaSemestre.setOpaque(false);
        pnlCeldaSemestre.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitSemestre.setText("SEMESTRE");
        lblTitSemestre.setLabelFor(cmbSemestre);
        pnlCeldaSemestre.add(lblTitSemestre, java.awt.BorderLayout.NORTH);

        cmbSemestre.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Elige el semestre", "1° semestre", "2° semestre", "3° semestre", "4° semestre", "5° semestre", "6° semestre", "7° semestre", "8° semestre", "9° semestre", "10° semestre", "11° semestre", "12° semestre" }));
        cmbSemestre.setMaximumRowCount(12);
        cmbSemestre.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbSemestre.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaSemestre.add(cmbSemestre, java.awt.BorderLayout.CENTER);

        lblErrSemestre.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrSemestre.setForeground(views.VtnAdministrador.ROJO);
        lblErrSemestre.setText(" ");
        pnlCeldaSemestre.add(lblErrSemestre, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        pnlPaso3.add(pnlCeldaSemestre, gridBagConstraints);

        pnlCeldaPromedio.setOpaque(false);
        pnlCeldaPromedio.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitPromedio.setText("PROMEDIO (0 A 10)");
        lblTitPromedio.setLabelFor(txtPromedio);
        pnlCeldaPromedio.add(lblTitPromedio, java.awt.BorderLayout.NORTH);

        txtPromedio.setFont(views.VtnAdministrador.TEXTO);
        txtPromedio.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtPromedio.setMinimumSize(new java.awt.Dimension(120, 40));
        txtPromedio.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaPromedio.add(txtPromedio, java.awt.BorderLayout.CENTER);

        lblErrPromedio.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrPromedio.setForeground(views.VtnAdministrador.ROJO);
        lblErrPromedio.setText(" ");
        pnlCeldaPromedio.add(lblErrPromedio, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        pnlPaso3.add(pnlCeldaPromedio, gridBagConstraints);

        pnlCeldaMaterias.setOpaque(false);
        pnlCeldaMaterias.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitMaterias.setText("MATERIAS QUE CURSA (MARCA UNA O MÁS)");
        lblTitMaterias.setLabelFor(spMaterias);
        pnlCeldaMaterias.add(lblTitMaterias, java.awt.BorderLayout.NORTH);

        spMaterias.setToolTipText("Marca con un clic todas las materias que cursa");
        spMaterias.setPreferredSize(new java.awt.Dimension(0, 120));
        spMaterias.getVerticalScrollBar().setUnitIncrement(16);

        pnlMateriasFondo.setBackground(estilos.Estilos.CREMA_CLARO);
        pnlMateriasFondo.setLayout(new java.awt.BorderLayout());

        panelMaterias.setBackground(estilos.Estilos.CREMA_CLARO);
        panelMaterias.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        // las casillas de materias se agregan en prepararCampos() (salen del catálogo)
        panelMaterias.setLayout(new java.awt.GridLayout(0, 2, 12, 6));
        pnlMateriasFondo.add(panelMaterias, java.awt.BorderLayout.NORTH);

        spMaterias.setViewportView(pnlMateriasFondo);
        pnlCeldaMaterias.add(spMaterias, java.awt.BorderLayout.CENTER);

        lblErrMaterias.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrMaterias.setForeground(views.VtnAdministrador.ROJO);
        lblErrMaterias.setText(" ");
        pnlCeldaMaterias.add(lblErrMaterias, java.awt.BorderLayout.SOUTH);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        pnlPaso3.add(pnlCeldaMaterias, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        pnlPaso3.add(rellenoPaso3, gridBagConstraints);
        pnlAjustablePaso3.add(pnlPaso3, java.awt.BorderLayout.CENTER);
        scrollPaso3.setViewportView(pnlAjustablePaso3);
        pnlCards.add(scrollPaso3, "3");
        add(pnlCards, java.awt.BorderLayout.CENTER);

        pnlPie.setBackground(estilos.Estilos.CREMA);
        pnlPie.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(2, 0, 0, 0, estilos.Estilos.NEGRO), javax.swing.BorderFactory.createEmptyBorder(8, 16, 10, 16)));
        pnlPie.setLayout(new java.awt.BorderLayout());

        lblResumen.setFont(views.VtnAdministrador.TEXTO);
        lblResumen.setForeground(estilos.Estilos.AZUL_OSCURO);
        lblResumen.setText(" ");
        lblResumen.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 2, 8, 0));
        pnlPie.add(lblResumen, java.awt.BorderLayout.NORTH);

        pnlBotones.setOpaque(false);
        pnlBotones.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 10, 0));

        btnAnterior.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnAnterior.setIconTextGap(8);
        btnAnterior.setText("Anterior");
        btnAnterior.setToolTipText("Regresar al paso anterior (no se pierde lo escrito)");
        btnAnterior.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        btnAnterior.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnAnteriorActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnAnterior, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ARROW_LEFT, 16);
        pnlBotones.add(btnAnterior);

        btnCancelar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnCancelar.setIconTextGap(8);
        btnCancelar.setText("Cancelar");
        btnCancelar.setToolTipText("Salir sin guardar (Esc)");
        btnCancelar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        btnCancelar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnCancelarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnCancelar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.TIMES, 16);
        pnlBotones.add(btnCancelar);

        btnSiguiente.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnSiguiente.setIconTextGap(8);
        btnSiguiente.setText("Siguiente");
        btnSiguiente.setToolTipText("Revisar este paso y continuar (Enter)");
        btnSiguiente.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        btnSiguiente.setHorizontalTextPosition(javax.swing.SwingConstants.LEFT);
        btnSiguiente.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnSiguienteActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnSiguiente, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ARROW_RIGHT, 16);
        pnlBotones.add(btnSiguiente);

        btnGuardar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnGuardar.setIconTextGap(8);
        btnGuardar.setText("Guardar alumno");
        btnGuardar.setToolTipText("Guardar al alumno en la base de datos (Enter)");
        btnGuardar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        btnGuardar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnGuardarActionPerformed(evt);
            }
        });
        estilos.Estilos.icono(btnGuardar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.SAVE, 16);
        pnlBotones.add(btnGuardar);
        pnlPie.add(pnlBotones, java.awt.BorderLayout.SOUTH);
        add(pnlPie, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    private void btnAnteriorActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnAnteriorActionPerformed
    {//GEN-HEADEREND:event_btnAnteriorActionPerformed
        if (guardando || pasoActual == 1)
        {
            return;
        }
        pasoActual--;
        actualizarVistaPasos();
    }//GEN-LAST:event_btnAnteriorActionPerformed

    private void btnCancelarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnCancelarActionPerformed
    {//GEN-HEADEREND:event_btnCancelarActionPerformed
        pedirCerrar();
    }//GEN-LAST:event_btnCancelarActionPerformed

    private void btnSiguienteActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnSiguienteActionPerformed
    {//GEN-HEADEREND:event_btnSiguienteActionPerformed
        if (guardando)
        {
            return;
        }
        limpiarErrores();
        if (pasoActual == 1)
        {
            String nombre = VtnAdministrador.limpio(txtNombre.getText());
            String apPat = VtnAdministrador.limpio(txtApPat.getText());
            String apMat = VtnAdministrador.limpio(txtApMat.getText());
            Date fecha = dcNacimiento.getDate();
            String correo = txtCorreo.getText().trim();

            if (ValidadorAlumno.esVacio(nombre))
            {
                marcarError(txtNombre, "Escribe el nombre (solo letras)");
                return;
            }
            if (!ValidadorAlumno.nombreValido(nombre))
            {
                marcarError(txtNombre, "Solo letras y espacios (sin números ni signos)");
                return;
            }
            if (!ValidadorAlumno.largoValido(nombre, 50))
            {
                marcarError(txtNombre, "Máximo 50 letras");
                return;
            }
            if (ValidadorAlumno.esVacio(apPat))
            {
                marcarError(txtApPat, "Escribe el apellido paterno (solo letras)");
                return;
            }
            if (!ValidadorAlumno.nombreValido(apPat))
            {
                marcarError(txtApPat, "Solo letras y espacios (sin números ni signos)");
                return;
            }
            if (!ValidadorAlumno.largoValido(apPat, 50))
            {
                marcarError(txtApPat, "Máximo 50 letras");
                return;
            }
            if (!ValidadorAlumno.esVacio(apMat) && !ValidadorAlumno.nombreValido(apMat))
            {
                marcarError(txtApMat, "Solo letras y espacios (sin números ni signos)");
                return;
            }
            if (!ValidadorAlumno.largoValido(apMat, 50))
            {
                marcarError(txtApMat, "Máximo 50 letras");
                return;
            }
            if (ValidadorAlumno.fechaVacia(fecha))
            {
                marcarError(dcNacimiento, "Elige la fecha en el calendario");
                return;
            }
            if (ValidadorAlumno.fechaFutura(fecha))
            {
                marcarError(dcNacimiento, "La fecha no puede ser después de hoy");
                return;
            }
            if (ValidadorAlumno.fechaPasada(fecha))
            {
                marcarError(dcNacimiento, "Revisa el año (debe ser después de 1950)");
                return;
            }
            if (ValidadorAlumno.muyJoven(fecha))
            {
                marcarError(dcNacimiento, "Debe tener al menos " + ValidadorAlumno.EDAD_MINIMA + " años");
                return;
            }
            if (ValidadorAlumno.seleccionCb(cmbSexo.getSelectedIndex()))
            {
                marcarError(cmbSexo, "Elige una opción de la lista");
                return;
            }
            if (ValidadorAlumno.esVacio(correo))
            {
                marcarError(txtCorreo, "Escribe el correo del alumno");
                return;
            }
            if (!ValidadorAlumno.correoValido(correo) || !ValidadorAlumno.largoValido(correo, 100))
            {
                marcarError(txtCorreo, "Así no es un correo. Ejemplo: luis.estrada@gmail.com");
                return;
            }
        } else
        {
            String calle = VtnAdministrador.limpio(txtCalle.getText());
            String cp = txtCp.getText().trim();

            if (ValidadorAlumno.esVacio(calle))
            {
                marcarError(txtCalle, "Escribe la calle y el número de la casa");
                return;
            }
            if (!ValidadorAlumno.largoValido(calle, 100))
            {
                marcarError(txtCalle, "Máximo 100 caracteres");
                return;
            }
            if (!ValidadorAlumno.calleConNumero(calle))
            {
                marcarError(txtCalle, "Falta el número de la casa (ej. Av. Reforma 123, o S/N)");
                return;
            }
            if (ValidadorAlumno.esVacio(cp))
            {
                marcarError(txtCp, "Escribe el código postal");
                return;
            }
            if (!ValidadorAlumno.codigoPostalValido(cp))
            {
                marcarError(txtCp, "Deben ser 5 números (llevas " + cp.length() + ")");
                return;
            }
        }
        pasoActual++;
        actualizarVistaPasos();
    }//GEN-LAST:event_btnSiguienteActionPerformed

    private void btnGuardarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnGuardarActionPerformed
    {//GEN-HEADEREND:event_btnGuardarActionPerformed
        if (guardando)
        {
            return;
        }
        // los pasos 1 y 2 ya se revisaron al pulsar «Siguiente»
        limpiarErrores();
        String promedio = txtPromedio.getText();

        if (ValidadorAlumno.seleccionCb(cmbCarrera.getSelectedIndex()))
        {
            marcarError(cmbCarrera, "Elige una carrera de la lista");
            return;
        }
        if (ValidadorAlumno.seleccionCb(cmbSemestre.getSelectedIndex()))
        {
            marcarError(cmbSemestre, "Elige el semestre que cursa");
            return;
        }
        if (ValidadorAlumno.esVacio(promedio))
        {
            marcarError(txtPromedio, "Escribe el promedio");
            return;
        }
        if (ValidadorAlumno.promedioValido(promedio) == null)
        {
            marcarError(txtPromedio, "Debe ser un número de 0 a 10 (ej. 8.5)");
            return;
        }
        if (ValidadorAlumno.materiasVacias(materiasMarcadas()))
        {
            marcarError(spMaterias, "Marca al menos una materia");
            return;
        }

        Alumno alumno = leer(null);
        ocupado(true);

        // La BD puede tardar: el INSERT corre en otro hilo para no congelar la ventana
        SwingWorker<String, Void> worker = new SwingWorker<>()
        {
            @Override
            protected String doInBackground() throws AppException
            {
                log.debug("guardar alumno corre en el hilo: {}", Thread.currentThread().getName());
                return controller.agregarAlumno(alumno);
            }

            @Override
            protected void done()
            {
                ocupado(false);
                try
                {
                    String noControl = get();
                    log.info("Alumno {} registrado con No. Control {}", alumno.getNombre(), noControl);
                    alTerminar.accept(alumno); // la ventana ya lo agrega a su lista
                    preguntarQueSigue(alumno, noControl);
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    mostrarErrorAlGuardar(e);
                }
            }
        };
        worker.execute();
    }//GEN-LAST:event_btnGuardarActionPerformed

    // ==================================================================
    // NAVEGACIÓN ENTRE PASOS
    // ==================================================================
    private void actualizarVistaPasos()
    {
        ((CardLayout) pnlCards.getLayout()).show(pnlCards, String.valueOf(pasoActual));
        lblTitulo.setText("NUEVO ALUMNO  ·  PASO " + pasoActual + "/3: " + NOMBRE_PASO[pasoActual]);
        lblResumen.setText("Paso " + pasoActual + " de 3: " + AYUDA_PASO[pasoActual]);
        btnAnterior.setVisible(pasoActual > 1);
        btnSiguiente.setVisible(pasoActual < 3);
        btnGuardar.setVisible(pasoActual == 3);
        actualizarBotonPorDefecto();
        ((IndicadorPasos) indicador).setPaso(pasoActual);
        if (alCambiarPaso != null)
        {
            alCambiarPaso.accept(pasoActual);
        }
        enfocar();
    }

    /**
     * Después de guardar se pregunta qué sigue, porque hay dos casos:
     * - Lo normal es registrar a UNO y volver a la lista: es la opción marcada
     * (basta con Enter) y también lo que pasa si se cierra el aviso con la X.
     * Al volver, el alumno nuevo aparece seleccionado en la tabla con su ficha.
     * - Si va a capturar varios seguidos, "Registrar otro alumno" deja el
     * formulario limpio en el paso 1, con un aviso verde del que se guardó.
     */
    private void preguntarQueSigue(Alumno alumno, String noControl)
    {
        Object[] opciones =
        {
            "Ver la lista de alumnos", "Registrar otro alumno"
        };
        int r = JOptionPane.showOptionDialog(this,
                "<html><b>" + alumno.getNombre() + "</b> quedó registrado.<br>"
                + "Su No. de control es <b>" + noControl + "</b>.<br><br>"
                + "¿Qué quieres hacer ahora?</html>",
                "Alumno registrado", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, opciones, opciones[0]);
        if (r == 1)
        {
            limpiar();
            pasoActual = 1;
            actualizarVistaPasos();
            lblExito.setText("<html><b>" + alumno.getNombre() + "</b> quedó registrado con el "
                    + "<b>No. de control " + noControl + "</b>.<br>Ya puedes capturar al siguiente. "
                    + "Cuando termines pulsa <b>Cerrar</b>.</html>");
            lblExito.setVisible(true);
            btnCancelar.setText("Cerrar");
        } else
        {
            alTerminar.accept(null); // regresa a la lista (sin preguntar: ya está guardado)
        }
    }

    /** Si el error es del correo (repetido), se marca en el campo; si no, ventanita. */
    private void mostrarErrorAlGuardar(ExecutionException e)
    {
        Throwable causa = e.getCause();
        String msg = (causa instanceof AppException) ? causa.getMessage()
                : "Error inesperado al guardar. Intenta de nuevo.";
        log.error("Error al registrar alumno", e);
        if (msg.toLowerCase().contains("correo"))
        {
            pasoActual = 1;
            actualizarVistaPasos();
            marcarError(txtCorreo, msg);
            lblResumen.setText("<html><font color='#B42318'><b>No se guardó:</b></font> " + msg + "</html>");
        } else
        {
            JOptionPane.showMessageDialog(this, msg, "No se pudo guardar", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Mientras se guarda: campos y botones bloqueados, cursor de espera. */
    private void ocupado(boolean si)
    {
        guardando = si;
        setHabilitado(!si);
        for (JButton b : new JButton[]
        {
            btnAnterior, btnCancelar, btnSiguiente, btnGuardar
        })
        {
            b.setEnabled(!si);
        }
        btnGuardar.setText(si ? "Guardando..." : "Guardar alumno");
        lblResumen.setText(si ? "Guardando en la base de datos, espera un momento..."
                : "Paso " + pasoActual + " de 3: " + AYUDA_PASO[pasoActual]);
        setCursor(si ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null);
    }

    /**
     * Sale del alta. Si hay datos escritos, pregunta antes de perderlos. La
     * usa también la ventana cuando el usuario pulsa otro botón o un filtro
     * mientras captura.
     *
     * @return true si se cerró; false si el usuario decidió seguir capturando
     * (o si se está guardando en este momento).
     */
    public boolean pedirCerrar()
    {
        if (guardando)
        {
            JOptionPane.showMessageDialog(this, "Espera un momento: se está guardando al alumno.",
                    "Guardando", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        if (hayDatos())
        {
            Object[] opciones =
            {
                "Sí, descartar", "No, seguir capturando"
            };
            int r = JOptionPane.showOptionDialog(this,
                    "Escribiste datos del alumno nuevo que todavía no se guardan.\n¿Quieres salir y perderlos?",
                    "Salir sin guardar", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, opciones, opciones[1]);
            if (r != 0)
            {
                return false;
            }
        }
        alTerminar.accept(null);
        return true;
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnAnterior;
    private javax.swing.JButton btnCancelar;
    private javax.swing.JButton btnGuardar;
    private javax.swing.JButton btnSiguiente;
    private javax.swing.JComboBox<model.ItemCatalogo> cmbCarrera;
    private javax.swing.JComboBox<String> cmbSemestre;
    private javax.swing.JComboBox<model.Sexo> cmbSexo;
    private com.toedter.calendar.JDateChooser dcNacimiento;
    private javax.swing.JPanel indicador;
    private javax.swing.JLabel lblAyudaPaso1;
    private javax.swing.JLabel lblAyudaPaso2;
    private javax.swing.JLabel lblAyudaPaso3;
    private javax.swing.JLabel lblBarraPaso1;
    private javax.swing.JLabel lblBarraPaso2;
    private javax.swing.JLabel lblBarraPaso3;
    private javax.swing.JLabel lblErrApMat;
    private javax.swing.JLabel lblErrApPat;
    private javax.swing.JLabel lblErrCalle;
    private javax.swing.JLabel lblErrCarrera;
    private javax.swing.JLabel lblErrCorreo;
    private javax.swing.JLabel lblErrCp;
    private javax.swing.JLabel lblErrMaterias;
    private javax.swing.JLabel lblErrNacimiento;
    private javax.swing.JLabel lblErrNombre;
    private javax.swing.JLabel lblErrPromedio;
    private javax.swing.JLabel lblErrSemestre;
    private javax.swing.JLabel lblErrSexo;
    private javax.swing.JLabel lblExito;
    private javax.swing.JLabel lblNotaCp;
    private javax.swing.JLabel lblResumen;
    private javax.swing.JLabel lblTitApMat;
    private javax.swing.JLabel lblTitApPat;
    private javax.swing.JLabel lblTitCalle;
    private javax.swing.JLabel lblTitCarrera;
    private javax.swing.JLabel lblTitCorreo;
    private javax.swing.JLabel lblTitCp;
    private javax.swing.JLabel lblTitMaterias;
    private javax.swing.JLabel lblTitNacimiento;
    private javax.swing.JLabel lblTitNombre;
    private javax.swing.JLabel lblTitPromedio;
    private javax.swing.JLabel lblTitSemestre;
    private javax.swing.JLabel lblTitSexo;
    private javax.swing.JLabel lblTitulo;
    private javax.swing.JPanel panelMaterias;
    private javax.swing.JPanel pnlAjustablePaso1;
    private javax.swing.JPanel pnlAjustablePaso2;
    private javax.swing.JPanel pnlAjustablePaso3;
    private javax.swing.JPanel pnlBotones;
    private javax.swing.JPanel pnlCards;
    private javax.swing.JPanel pnlCeldaApMat;
    private javax.swing.JPanel pnlCeldaApPat;
    private javax.swing.JPanel pnlCeldaCalle;
    private javax.swing.JPanel pnlCeldaCarrera;
    private javax.swing.JPanel pnlCeldaCorreo;
    private javax.swing.JPanel pnlCeldaCp;
    private javax.swing.JPanel pnlCeldaMaterias;
    private javax.swing.JPanel pnlCeldaNacimiento;
    private javax.swing.JPanel pnlCeldaNombre;
    private javax.swing.JPanel pnlCeldaPromedio;
    private javax.swing.JPanel pnlCeldaSemestre;
    private javax.swing.JPanel pnlCeldaSexo;
    private javax.swing.JPanel pnlEncabezado;
    private javax.swing.JPanel pnlMateriasFondo;
    private javax.swing.JPanel pnlPaso1;
    private javax.swing.JPanel pnlPaso2;
    private javax.swing.JPanel pnlPaso3;
    private javax.swing.JPanel pnlPie;
    private javax.swing.Box.Filler rellenoPaso1;
    private javax.swing.Box.Filler rellenoPaso2;
    private javax.swing.Box.Filler rellenoPaso3;
    private javax.swing.JScrollPane scrollPaso1;
    private javax.swing.JScrollPane scrollPaso2;
    private javax.swing.JScrollPane scrollPaso3;
    private javax.swing.JScrollPane spMaterias;
    private javax.swing.JTextField txtApMat;
    private javax.swing.JTextField txtApPat;
    private javax.swing.JTextField txtCalle;
    private javax.swing.JTextField txtCorreo;
    private javax.swing.JTextField txtCp;
    private javax.swing.JTextField txtNombre;
    private javax.swing.JTextField txtPromedio;
    // End of variables declaration//GEN-END:variables

    /**
     * Indicador de pasos del alta: ① Datos personales —— ② Domicilio —— ③ Datos
     * académicos. El paso actual va en turquesa y los terminados con palomita.
     *
     * Va aquí dentro porque solo lo usa este panel. Es public static con
     * constructor vacío para que el .form lo pueda crear.
     */
    public static class IndicadorPasos extends javax.swing.JPanel
    {

        private static final String[] TEXTOS =
        {
            "DATOS PERSONALES", "DOMICILIO", "DATOS ACADÉMICOS"
        };
        private int paso = 1;

        public IndicadorPasos()
        {
            setOpaque(false);
            setPreferredSize(new java.awt.Dimension(420, 30));
        }

        public void setPaso(int paso)
        {
            this.paso = paso;
            repaint();
        }

        public int getPaso()
        {
            return paso;
        }

        @Override
        protected void paintComponent(java.awt.Graphics g0)
        {
            super.paintComponent(g0);
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 18));
            java.awt.FontMetrics fm = g.getFontMetrics();
            int d = 28, y = (getHeight() - d) / 2, hueco = 10, separacion = 16;

            // ancho de cada paso (círculo + texto) y espacio que queda para las líneas
            int[] ancho = new int[3];
            int total = 0;
            for (int i = 0; i < 3; i++)
            {
                ancho[i] = d + hueco + fm.stringWidth(TEXTOS[i]);
                total += ancho[i];
            }
            int linea = Math.max(12, (getWidth() - total - 4 * separacion) / 2);
            boolean cabeTexto = linea > 12 || getWidth() >= total + 2 * (12 + 2 * separacion);

            int x = 0;
            for (int i = 0; i < 3; i++)
            {
                int n = i + 1;
                boolean actual = paso == n, hecho = paso > n;
                circulo(g, x, y, d, String.valueOf(n), actual, hecho);
                if (cabeTexto || actual)
                {
                    g.setColor(actual ? estilos.Estilos.NEGRO : (hecho ? estilos.Estilos.AZUL : estilos.Estilos.GRIS_TEXTO));
                    g.drawString(TEXTOS[i], x + d + hueco, getHeight() / 2 + fm.getAscent() / 2 - 2);
                }
                x += ancho[i];
                if (i < 2)
                {
                    g.setColor(paso > n ? estilos.Estilos.AZUL_OSCURO : new java.awt.Color(0xBFD3D3));
                    g.fillRect(x + separacion, getHeight() / 2 - 1, linea, 2);
                    x += linea + 2 * separacion;
                }
            }
            g.dispose();
        }

        private void circulo(java.awt.Graphics2D g, int x, int y, int d, String n, boolean actual, boolean hecho)
        {
            g.setColor(actual ? estilos.Estilos.NARANJA : (hecho ? estilos.Estilos.AZUL_OSCURO : java.awt.Color.WHITE));
            g.fillOval(x, y, d, d);
            g.setColor(estilos.Estilos.NEGRO);
            g.setStroke(new java.awt.BasicStroke(2f));
            g.drawOval(x + 1, y + 1, d - 2, d - 2);
            if (hecho)
            {
                g.setColor(java.awt.Color.WHITE);
                g.setStroke(new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.drawPolyline(new int[]
                {
                    x + 8, x + 12, x + 20
                }, new int[]
                {
                    y + 14, y + 19, y + 9
                }, 3);
            } else
            {
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.setColor(actual ? estilos.Estilos.NEGRO : estilos.Estilos.GRIS_TEXTO);
                g.drawString(n, x + (d - fm.stringWidth(n)) / 2, y + (d + fm.getAscent()) / 2 - 3);
            }
        }
    }
}

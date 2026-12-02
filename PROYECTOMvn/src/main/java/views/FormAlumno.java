package views;

import com.toedter.calendar.JDateChooser;
import estilos.Estilos;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import model.Alumno;
import model.Domicilio;
import model.ItemCatalogo;
import model.Sexo;
import validaciones.ValidadorAlumno;

/**
 * Los campos del alumno y sus reglas, en UN solo lugar. Lo usan las dos
 * pantallas:
 *
 * - PnlAlumno (alta): acomoda los campos en 3 pasos.
 * - PnlEdicion (edición): acomoda los mismos campos en una sola pantalla.
 *
 * Así una regla (por ejemplo "el código postal lleva 5 números") se escribe
 * una sola vez y se cumple igual en las dos.
 */
class FormAlumno
{

    static final Color ROJO = new Color(0xB42318);
    static final Color AMBAR = new Color(0xC27C0E);
    static final int ALTO_CAMPO = 40; // misma altura para todos los campos

    /** Pasos / secciones del formulario. */
    static final int PERSONALES = 1, DOMICILIO = 2, ACADEMICOS = 3;

    private static final ItemCatalogo ELIGE_CARRERA = new ItemCatalogo(0, "Elige una carrera");
    private static final Sexo ELIGE_SEXO = new Sexo("", "Elige una opción");
    private static final String ELIGE_SEMESTRE = "Elige el semestre";

    // ---------- CAMPOS ----------
    final JTextField txtNombre = VtnAdministrador.campoTexto("Ej. Luis Alberto", 16);
    final JTextField txtApPat = VtnAdministrador.campoTexto("Ej. Estrada", 16);
    final JTextField txtApMat = VtnAdministrador.campoTexto("Ej. Peña  (si no tiene, déjalo vacío)", 16);
    final JDateChooser dcNacimiento = new JDateChooser();
    final JComboBox<Sexo> cmbSexo = new JComboBox<>();
    final JTextField txtCorreo = VtnAdministrador.campoTexto("Ej. luis.estrada@gmail.com", 16);
    final JTextField txtCalle = VtnAdministrador.campoTexto("Ej. Av. Reforma 123", 16);
    final JTextField txtCp = VtnAdministrador.campoTexto("5 números, ej. 50050", 6);
    final JComboBox<ItemCatalogo> cmbCarrera = new JComboBox<>();
    final JComboBox<String> cmbSemestre = new JComboBox<>();
    final JTextField txtPromedio = VtnAdministrador.campoTexto("Ej. 8.5", 6);
    final List<JCheckBox> chkMaterias = new ArrayList<>();
    final JPanel panelMaterias = new JPanel(new GridLayout(0, 2, 12, 6));
    final JScrollPane spMaterias;

    // mensaje de error, borde original y título de cada campo
    private final Map<JComponent, JLabel> errores = new LinkedHashMap<>();
    private final Map<JComponent, Border> bordes = new LinkedHashMap<>();
    private final Map<JComponent, JLabel> titulos = new LinkedHashMap<>();
    private final Map<JComponent, Integer> grupo = new LinkedHashMap<>();

    FormAlumno(List<ItemCatalogo> carreras, List<ItemCatalogo> materias, List<Sexo> sexos)
    {
        for (JTextField t : textos())
        {
            Estilos.estilizarCampo(t);
            t.setFont(VtnAdministrador.TEXTO); // letra normal: se distinguen mayúsculas/minúsculas
            t.setDisabledTextColor(VtnAdministrador.INACTIVO); // legible mientras se guarda
        }
        soloPermitir(txtCp, "[0-9]", 5);              // el C.P. no acepta letras ni más de 5
        soloPermitir(txtPromedio, "[0-9.,]", 5);      // el promedio solo números y punto

        // ---- fecha ----
        dcNacimiento.setDateFormatString("dd/MM/yyyy");
        Estilos.estilizarFecha(dcNacimiento);
        dcNacimiento.setToolTipText("Escribe la fecha (dd/mm/aaaa) o elígela con el calendario");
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
                b.setPreferredSize(new Dimension(40, ALTO_CAMPO - 4));
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.setToolTipText("Abrir calendario");
            }
        }

        // ---- combos ----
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

        DefaultComboBoxModel<String> mSemestre = new DefaultComboBoxModel<>();
        mSemestre.addElement(ELIGE_SEMESTRE);
        for (int i = 1; i <= 12; i++)
        {
            mSemestre.addElement(i + "° semestre");
        }
        cmbSemestre.setModel(mSemestre);
        cmbSemestre.setMaximumRowCount(12);

        for (JComboBox<?> c : new JComboBox<?>[]
        {
            cmbSexo, cmbCarrera, cmbSemestre
        })
        {
            estilizarCombo(c);
        }

        // todos los campos con la misma altura
        for (JComponent c : new JComponent[]
        {
            txtNombre, txtApPat, txtApMat, dcNacimiento, cmbSexo, txtCorreo,
            txtCalle, txtCp, cmbCarrera, cmbSemestre, txtPromedio
        })
        {
            c.setPreferredSize(new Dimension(200, ALTO_CAMPO));
            c.setMinimumSize(new Dimension(120, ALTO_CAMPO));
        }

        // ---- materias: casillas en 2 columnas ----
        panelMaterias.setBackground(Estilos.CREMA_CLARO);
        panelMaterias.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                agregarCasilla(m);
            }
        }
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setBackground(Estilos.CREMA_CLARO);
        arriba.add(panelMaterias, BorderLayout.NORTH);
        if (chkMaterias.isEmpty())
        {
            JLabel sin = new JLabel("  No hay materias activas en el catálogo.");
            sin.setFont(VtnAdministrador.TEXTO);
            sin.setForeground(Estilos.GRIS_TEXTO);
            arriba.add(sin, BorderLayout.CENTER);
        }
        spMaterias = new JScrollPane(arriba);
        Estilos.estilizarScroll(spMaterias);
        spMaterias.setPreferredSize(new Dimension(0, 120));
        spMaterias.getVerticalScrollBar().setUnitIncrement(16);
        spMaterias.setToolTipText("Marca con un clic todas las materias que cursa");
    }

    // ==================================================================
    // CONSTRUCCIÓN DE CELDAS (título + campo + mensaje de error)
    // ==================================================================
    /**
     * Celda de un campo: título arriba, campo en medio y, abajo, el mensaje
     * rojo si hay error. "paso" dice a qué paso/sección pertenece.
     */
    JPanel celda(String texto, JComponent c, int paso)
    {
        JLabel titulo = VtnAdministrador.etiqueta(texto);
        titulo.setLabelFor(c);
        JLabel error = new JLabel(" ");
        error.setForeground(ROJO);
        error.setFont(VtnAdministrador.TEXTO.deriveFont(Font.BOLD, 12.5f));

        JPanel celda = new JPanel(new BorderLayout(0, 4));
        celda.setOpaque(false);
        celda.add(titulo, BorderLayout.NORTH);
        celda.add(c, BorderLayout.CENTER);
        celda.add(error, BorderLayout.SOUTH);
        int alto = celda.getPreferredSize().height;
        celda.setPreferredSize(new Dimension(100, alto));
        celda.setMinimumSize(new Dimension(100, alto));

        errores.put(c, error);
        bordes.put(c, c.getBorder());
        titulos.put(c, titulo);
        grupo.put(c, paso);
        return celda;
    }

    private void agregarCasilla(ItemCatalogo materia)
    {
        JCheckBox chk = new JCheckBox(materia.getNombre());
        chk.putClientProperty("materia", materia);
        chk.setOpaque(false);
        chk.setFont(VtnAdministrador.TEXTO);
        chk.setForeground(Estilos.NEGRO);
        chk.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        chkMaterias.add(chk);
        panelMaterias.add(chk);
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
    }

    /** El campo solo acepta los caracteres indicados y hasta "maximo" de largo. */
    private static void soloPermitir(JTextField t, String regexCaracter, int maximo)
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

    private JTextField[] textos()
    {
        return new JTextField[]
        {
            txtNombre, txtApPat, txtApMat, txtCorreo, txtCalle, txtCp, txtPromedio
        };
    }

    // ==================================================================
    // LLENAR / LEER
    // ==================================================================
    void llenar(Alumno a)
    {
        txtNombre.setText(VtnAdministrador.texto(a.getNombres()));
        txtApPat.setText(VtnAdministrador.texto(a.getApellidoPat()));
        txtApMat.setText(VtnAdministrador.texto(a.getApellidoMat()));
        dcNacimiento.setDate(a.getFechaNaciomiento());
        seleccionar(cmbSexo, a.getSexo());
        txtCorreo.setText(VtnAdministrador.texto(a.getCorreo()));
        Domicilio d = a.getDomicilio();
        txtCalle.setText(d == null ? "" : VtnAdministrador.texto(d.getCalle()));
        txtCp.setText(d == null ? "" : VtnAdministrador.texto(d.getCodigoPostal()));
        seleccionar(cmbCarrera, a.getCarerra());
        cmbSemestre.setSelectedIndex(ValidadorAlumno.semestreValido(a.getSemestre()) ? a.getSemestre() : 0);
        txtPromedio.setText(formatoPromedio(a.getPromedio()));

        List<String> suyas = VtnAdministrador.nombresMaterias(a.getMaterias());
        for (JCheckBox chk : chkMaterias)
        {
            chk.setSelected(suyas.contains(chk.getText()));
        }
        limpiarErrores();
    }

    /** Selecciona el elemento; si ya no está en el catálogo, lo agrega. */
    private static <T> void seleccionar(JComboBox<T> combo, T valor)
    {
        if (valor == null)
        {
            combo.setSelectedIndex(0);
            return;
        }
        if (((DefaultComboBoxModel<T>) combo.getModel()).getIndexOf(valor) < 0)
        {
            combo.addItem(valor);
        }
        combo.setSelectedItem(valor);
    }

    /**
     * Arma el alumno con lo capturado (nombres y calle en MAYÚSCULAS, correo
     * en minúsculas, como los guarda la base). Llamar después de validar.
     */
    Alumno leer(String noControl)
    {
        String apMat = limpio(txtApMat.getText()).toUpperCase();
        return new Alumno(
                noControl,
                limpio(txtNombre.getText()).toUpperCase(),
                limpio(txtApPat.getText()).toUpperCase(),
                apMat.isEmpty() ? null : apMat,
                txtCorreo.getText().trim().toLowerCase(),
                (Sexo) cmbSexo.getSelectedItem(),
                (ItemCatalogo) cmbCarrera.getSelectedItem(),
                cmbSemestre.getSelectedIndex(),
                ValidadorAlumno.promedioValido(txtPromedio.getText()),
                dcNacimiento.getDate(),
                materiasMarcadas(),
                new Domicilio(limpio(txtCalle.getText()).toUpperCase(), txtCp.getText().trim()));
    }

    List<ItemCatalogo> materiasMarcadas()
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

    /** Nombre completo como se verá guardado (para los mensajes). */
    String nombreCompleto()
    {
        return (limpio(txtNombre.getText()) + " " + limpio(txtApPat.getText()) + " "
                + limpio(txtApMat.getText())).trim().replaceAll("\\s+", " ").toUpperCase();
    }

    /** ¿El usuario ya escribió o eligió algo? (para preguntar antes de salir) */
    boolean hayDatos()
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

    void limpiar()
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

    /** Bloquea o desbloquea todos los campos (mientras se guarda). */
    void setHabilitado(boolean si)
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
    void alCambiar(Runnable r)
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

    // ==================================================================
    // VALIDACIÓN (mismas reglas que los CHECK de la base de datos)
    // ==================================================================
    /**
     * Revisa los campos de un paso. Marca en rojo los que están mal, con un
     * mensaje que dice CÓMO corregirlo, y pone el cursor en el primero.
     */
    boolean validar(int paso)
    {
        limpiarErrores(paso);
        if (paso == PERSONALES)
        {
            validarNombre(txtNombre, true, "Escribe el nombre (solo letras)");
            validarNombre(txtApPat, true, "Escribe el apellido paterno (solo letras)");
            validarNombre(txtApMat, false, "Solo letras y espacios");
            Date fecha = dcNacimiento.getDate();
            if (ValidadorAlumno.fechaVacia(fecha))
            {
                marcarError(dcNacimiento, "Elige la fecha en el calendario");
            } else if (ValidadorAlumno.fechaFutura(fecha))
            {
                marcarError(dcNacimiento, "La fecha no puede ser después de hoy");
            } else if (ValidadorAlumno.fechaPasada(fecha))
            {
                marcarError(dcNacimiento, "Revisa el año (debe ser después de 1950)");
            } else if (ValidadorAlumno.muyJoven(fecha))
            {
                marcarError(dcNacimiento, "Debe tener al menos " + ValidadorAlumno.EDAD_MINIMA + " años");
            }
            if (ValidadorAlumno.seleccionCb(cmbSexo.getSelectedIndex()))
            {
                marcarError(cmbSexo, "Elige una opción de la lista");
            }
            String correo = txtCorreo.getText().trim();
            if (correo.isEmpty())
            {
                marcarError(txtCorreo, "Escribe el correo del alumno");
            } else if (!ValidadorAlumno.correoValido(correo) || !ValidadorAlumno.largoValido(correo, 100))
            {
                marcarError(txtCorreo, "Así no es un correo. Ejemplo: luis.estrada@gmail.com");
            }
        } else if (paso == DOMICILIO)
        {
            String calle = limpio(txtCalle.getText());
            if (calle.isEmpty())
            {
                marcarError(txtCalle, "Escribe la calle y el número de la casa");
            } else if (!ValidadorAlumno.largoValido(calle, 100))
            {
                marcarError(txtCalle, "Máximo 100 caracteres");
            } else if (!ValidadorAlumno.calleConNumero(calle))
            {
                marcarError(txtCalle, "Falta el número de la casa (ej. Av. Reforma 123, o S/N)");
            }
            String cp = txtCp.getText().trim();
            if (!ValidadorAlumno.codigoPostalValido(cp))
            {
                marcarError(txtCp, cp.isEmpty() ? "Escribe el código postal"
                        : "Deben ser 5 números (llevas " + cp.length() + ")");
            }
        } else
        {
            if (ValidadorAlumno.seleccionCb(cmbCarrera.getSelectedIndex()))
            {
                marcarError(cmbCarrera, "Elige una carrera de la lista");
            }
            if (ValidadorAlumno.seleccionCb(cmbSemestre.getSelectedIndex()))
            {
                marcarError(cmbSemestre, "Elige el semestre que cursa");
            }
            if (ValidadorAlumno.promedioValido(txtPromedio.getText()) == null)
            {
                marcarError(txtPromedio, txtPromedio.getText().isBlank()
                        ? "Escribe el promedio" : "Debe ser un número de 0 a 10 (ej. 8.5)");
            }
            if (ValidadorAlumno.materiasVacias(materiasMarcadas()))
            {
                marcarError(spMaterias, "Marca al menos una materia");
            }
        }
        return enfocarPrimerError(paso);
    }

    private void validarNombre(JTextField t, boolean obligatorio, String msg)
    {
        String v = limpio(t.getText());
        if (v.isEmpty())
        {
            if (obligatorio)
            {
                marcarError(t, msg);
            }
        } else if (!ValidadorAlumno.nombreValido(v))
        {
            marcarError(t, "Solo letras y espacios (sin números ni signos)");
        } else if (!ValidadorAlumno.largoValido(v, 50))
        {
            marcarError(t, "Máximo 50 letras");
        }
    }

    /** Pone el cursor en el primer campo con error del paso. true si no hay errores. */
    private boolean enfocarPrimerError(int paso)
    {
        for (Map.Entry<JComponent, JLabel> e : errores.entrySet())
        {
            if (grupo.get(e.getKey()) == paso && !e.getValue().getText().isBlank())
            {
                JComponent c = e.getKey();
                if (c instanceof JDateChooser)
                {
                    ((JDateChooser) c).getDateEditor().getUiComponent().requestFocusInWindow();
                } else if (c == spMaterias && !chkMaterias.isEmpty())
                {
                    chkMaterias.get(0).requestFocusInWindow();
                } else
                {
                    c.requestFocusInWindow();
                }
                return false;
            }
        }
        return true;
    }

    /** Marca un campo en rojo con su mensaje (también sirve para errores de la BD). */
    void marcarError(JComponent c, String msg)
    {
        JLabel l = errores.get(c);
        if (l != null)
        {
            l.setText(msg);
            Estilos.icono(l, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.EXCLAMATION_CIRCLE, 12);
        }
        c.setBorder(c instanceof JTextField
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ROJO, 2),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8))
                : BorderFactory.createLineBorder(ROJO, 2));
    }

    /** Quita el mensaje rojo de un solo campo en cuanto el usuario lo corrige. */
    void quitarError(JComponent c)
    {
        JLabel error = errores.get(c);
        if (error != null && !" ".equals(error.getText()))
        {
            error.setText(" ");
            error.setIcon(null);
            c.setBorder(bordes.get(c));
        }
    }

    void limpiarErrores()
    {
        for (JComponent c : errores.keySet())
        {
            quitarError(c);
        }
    }

    private void limpiarErrores(int paso)
    {
        for (JComponent c : errores.keySet())
        {
            if (grupo.get(c) == paso)
            {
                quitarError(c);
            }
        }
    }

    /** El primer campo (de arriba a abajo) que tiene error, o null si no hay. */
    JComponent primerConError()
    {
        for (Map.Entry<JComponent, JLabel> e : errores.entrySet())
        {
            if (!e.getValue().getText().isBlank())
            {
                return e.getKey();
            }
        }
        return null;
    }

    /** Cuántos campos con error hay en un paso (para el aviso de la sección). */
    int erroresEn(int paso)
    {
        int n = 0;
        for (Map.Entry<JComponent, JLabel> e : errores.entrySet())
        {
            if (grupo.get(e.getKey()) == paso && !e.getValue().getText().isBlank())
            {
                n++;
            }
        }
        return n;
    }

    // ==================================================================
    // CAMBIOS (solo en edición)
    // ==================================================================
    /**
     * Lista de campos que cambiaron respecto al alumno original. Además pinta
     * el título de esos campos en ámbar con "· MODIFICADO".
     */
    List<String> cambios(Alumno o)
    {
        List<String> c = new ArrayList<>();
        Domicilio d = o.getDomicilio();
        marcar(txtNombre, !igual(o.getNombres(), txtNombre.getText()), c, "Nombre", o.getNombres());
        marcar(txtApPat, !igual(o.getApellidoPat(), txtApPat.getText()), c, "Apellido paterno", o.getApellidoPat());
        marcar(txtApMat, !igual(o.getApellidoMat(), txtApMat.getText()), c, "Apellido materno", o.getApellidoMat());
        marcar(dcNacimiento, !mismoDia(o.getFechaNaciomiento(), dcNacimiento.getDate()), c, "Fecha",
                o.getFechaNaciomiento() == null ? null
                : new java.text.SimpleDateFormat("dd/MM/yyyy").format(o.getFechaNaciomiento()));
        Object sexoElegido = cmbSexo.getSelectedIndex() > 0 ? cmbSexo.getSelectedItem() : null;
        marcar(cmbSexo, !Objects.equals(o.getSexo(), sexoElegido), c, "Sexo", VtnAdministrador.texto(o.getSexo()));
        marcar(txtCorreo, !VtnAdministrador.texto(o.getCorreo()).equalsIgnoreCase(txtCorreo.getText().trim()), c,
                "Correo", o.getCorreo());
        marcar(txtCalle, !igual(d == null ? "" : d.getCalle(), txtCalle.getText()), c, "Calle",
                d == null ? null : d.getCalle());
        marcar(txtCp, !VtnAdministrador.texto(d == null ? "" : d.getCodigoPostal()).equals(txtCp.getText().trim()), c,
                "C.P.", d == null ? null : d.getCodigoPostal());
        marcar(cmbCarrera, !Objects.equals(o.getCarerra(), cmbCarrera.getSelectedItem()), c, "Carrera",
                VtnAdministrador.texto(o.getCarerra()));
        marcar(cmbSemestre, o.getSemestre() != cmbSemestre.getSelectedIndex(), c, "Semestre",
                o.getSemestre() > 0 ? o.getSemestre() + "°" : null);
        Double prom = ValidadorAlumno.promedioValido(txtPromedio.getText());
        marcar(txtPromedio, prom == null || Math.abs(prom - o.getPromedio()) > 0.001, c, "Promedio",
                formatoPromedio(o.getPromedio()));
        boolean materiasCambiaron = !new HashSet<>(VtnAdministrador.nombresMaterias(o.getMaterias()))
                .equals(new HashSet<>(VtnAdministrador.nombresMaterias(materiasMarcadas())));
        marcar(spMaterias, materiasCambiaron, c, "Materias", null); // la lista anterior se ve en la ficha
        return c;
    }

    /**
     * Pinta el título del campo en ámbar si cambió, con lo que tenía antes:
     * "PROMEDIO (0 A 10)  · CAMBIÓ (ANTES: 8.5)". Así no hay que recordar el
     * dato original.
     */
    private void marcar(JComponent campo, boolean cambio, List<String> lista, String nombre, String antes)
    {
        JLabel t = titulos.get(campo);
        if (t != null)
        {
            String base = (String) t.getClientProperty("textoBase");
            if (base == null)
            {
                base = t.getText();
                t.putClientProperty("textoBase", base);
            }
            String previo = antes == null || antes.isBlank() ? "vacío" : antes.trim();
            if (previo.length() > 28)
            {
                previo = previo.substring(0, 26) + "…";
            }
            t.setText(!cambio ? base
                    : campo == spMaterias ? base + "  · CAMBIÓ"
                    : base + "  · CAMBIÓ (ANTES: " + previo.toUpperCase() + ")");
            t.setForeground(cambio ? AMBAR : Estilos.AZUL_OSCURO);
            t.setToolTipText(cambio && campo != spMaterias ? "Antes decía: " + previo : null);
        }
        if (cambio)
        {
            lista.add(nombre);
        }
    }

    // ==================================================================
    // UTILERÍAS
    // ==================================================================
    /** Quita espacios de los lados y deja uno solo entre palabras. */
    static String limpio(String s)
    {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    /** Compara sin importar mayúsculas ni espacios de sobra. */
    private static boolean igual(String guardado, String escrito)
    {
        return limpio(guardado).equalsIgnoreCase(limpio(escrito));
    }

    static String formatoPromedio(double p)
    {
        // 9.0 -> "9", 8.75 -> "8.75"
        String s = String.format(java.util.Locale.US, "%.2f", p);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static boolean mismoDia(Date a, Date b)
    {
        if (a == null || b == null)
        {
            return Objects.equals(a, b);
        }
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyyMMdd");
        return f.format(a).equals(f.format(b));
    }
}

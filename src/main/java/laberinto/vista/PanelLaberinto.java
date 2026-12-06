package laberinto.vista;

import laberinto.modelo.Arista;
import laberinto.modelo.Grafo;
import laberinto.modelo.Laberinto;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class PanelLaberinto extends JPanel {
    private static final BufferedImage SUELO = cargar("suelo");
    private static final BufferedImage SUELO_AGRIETADO = cargar("suelo-agrietado");
    private static final BufferedImage MURO = cargar("muro");
    private static final BufferedImage MURO_MUSGO = cargar("muro-musgo");
    private static final BufferedImage ENTRADA = cargar("entrada");
    private static final BufferedImage SALIDA = cargar("salida");
    private static final BufferedImage EXPLORADOR = cargar("explorador");
    private static final BufferedImage HADA = cargar("hada");
    private static final BufferedImage RELIQUIA = cargar("reliquia");
    private static final BufferedImage ANTORCHA = cargar("antorcha");

    private static final int MARGEN_TABLERO = 10;
    private static final int INTERVALO_FOTOGRAMA_MS = 40;
    private static final int TAMANO_FOTOGRAMA = 48;
    private static final int FOTOGRAMA_REPOSO = 1;
    private static final int FRECUENCIA_GRIETAS = 3;
    private static final int FRECUENCIA_PIEDRA_LABRADA = 4;
    private static final int FRECUENCIA_ANTORCHAS = 4;
    private static final int CELDA_DETALLADA = 24;
    private static final long NANOS_POR_MS = 1_000_000;
    private static final int SIN_NODO = -1;
    private static final Font FUENTE = new Font(Font.SANS_SERIF, Font.BOLD, 13);

    private enum Direccion { ABAJO, IZQUIERDA, DERECHA, ARRIBA }

    private Laberinto laberinto;
    private List<Integer> ruta = List.of();
    private Set<Integer> nodosVisitados = Set.of();
    private Set<Integer> nodosEnRuta = Set.of();
    private Set<Integer> nodosOrdenados = Set.of();
    private List<Integer> ordenTopologico = List.of();
    private Set<Integer> vecinosConsultados = Set.of();
    private int nodoActual = SIN_NODO;
    private int destinoRelajacion = SIN_NODO;
    private int origenExplorador = SIN_NODO;
    private int destinoExplorador = SIN_NODO;
    private Direccion direccion = Direccion.ABAJO;
    private long inicioMovimiento;
    private int duracionMovimiento;
    private long tiempoPausa;
    private long tiempoSuspendido;
    private boolean pausado;
    // mientras el hada explora, el muñeco se queda quieto en esta celda esperando
    private boolean hadaExplorando;
    private int celdaMuneco = SIN_NODO;
    private final Timer fotogramas = new Timer(INTERVALO_FOTOGRAMA_MS, evento -> {
        repaint();
        if (avanceMovimiento(tiempoVisual()) >= 1) {
            ((Timer) evento.getSource()).stop();
        }
    });

    public PanelLaberinto() {
        setBackground(PaletaTemplo.FONDO);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PaletaTemplo.BORDE),
                BorderFactory.createEmptyBorder(MARGEN_TABLERO, MARGEN_TABLERO, MARGEN_TABLERO, MARGEN_TABLERO)));
    }

    @Override
    public void addNotify() {
        super.addNotify();
        animarMovimiento();
    }

    @Override
    public void removeNotify() {
        fotogramas.stop();
        super.removeNotify();
    }

    public void setPausado(boolean valor) {
        if (valor == pausado) {
            return;
        }
        long ahora = System.nanoTime() / NANOS_POR_MS;
        pausado = valor;
        if (pausado) {
            tiempoPausa = ahora;
            fotogramas.stop();
        } else {
            tiempoSuspendido += ahora - tiempoPausa;
            animarMovimiento();
        }
    }

    private void animarMovimiento() {
        if (isDisplayable() && !pausado && avanceMovimiento(tiempoVisual()) < 1) {
            fotogramas.start();
        } else {
            fotogramas.stop();
        }
    }

    private long tiempoVisual() {
        return (pausado ? tiempoPausa : System.nanoTime() / NANOS_POR_MS) - tiempoSuspendido;
    }

    public void setLaberinto(Laberinto laberinto) {
        this.laberinto = laberinto;
        limpiarResultados();
    }

    public void limpiarResultados() {
        ruta = List.of();
        nodosVisitados = Set.of();
        nodosEnRuta = Set.of();
        nodosOrdenados = Set.of();
        ordenTopologico = List.of();
        origenExplorador = SIN_NODO;
        destinoExplorador = laberinto == null ? SIN_NODO : laberinto.entradas().getFirst();
        duracionMovimiento = 0;
        fotogramas.stop();
        direccion = Direccion.ABAJO;
        hadaExplorando = false;
        celdaMuneco = SIN_NODO;
        limpiarMarcas();
    }

    // el muñeco se queda en la entrada y el hada sale de ahi a explorar
    // a partir de aqui caminar() mueve al hada y no al muñeco
    public void empezarExploracionConHada(int entrada) {
        hadaExplorando = true;
        celdaMuneco = entrada;
        caminar(entrada, entrada, 0);
    }

    // el hada desaparece y ahora si caminar() vuelve a mover al muñeco, que sigue en la entrada
    public void terminarExploracionConHada() {
        if (!hadaExplorando) {
            return;
        }
        hadaExplorando = false;
        direccion = Direccion.ABAJO;
        caminar(celdaMuneco, celdaMuneco, 0);
    }

    public void limpiarMarcas() {
        nodoActual = SIN_NODO;
        destinoRelajacion = SIN_NODO;
        vecinosConsultados = Set.of();
        repaint();
    }

    public void setRuta(List<Integer> ruta) {
        this.ruta = ruta;
        nodosEnRuta = Set.copyOf(ruta);
        repaint();
    }

    public void setVisitados(List<Integer> nodosVisitados) {
        this.nodosVisitados = Set.copyOf(nodosVisitados);
        repaint();
    }

    public void setOrdenTopologico(List<Integer> ordenTopologico) {
        this.ordenTopologico = ordenTopologico;
        nodosOrdenados = Set.copyOf(ordenTopologico);
        repaint();
    }

    public void setActual(int nodoActual, List<Integer> vecinosConsultados) {
        this.nodoActual = nodoActual;
        destinoRelajacion = SIN_NODO;
        this.vecinosConsultados = Set.copyOf(vecinosConsultados);
        repaint();
    }

    public void marcarRelajacion(int origen, int destino) {
        setActual(origen, List.of(destino));
        destinoRelajacion = destino;
    }

    /** Interpola unicamente pasos fisicos de la ruta, independiente del vertice activo. */
    public void caminar(int origen, int destino, int duracionMs) {
        origenExplorador = origen;
        destinoExplorador = destino;
        inicioMovimiento = tiempoVisual();
        duracionMovimiento = origen == destino ? 0 : duracionMs;
        if (origen != destino) {
            if (laberinto.col(destino) < laberinto.col(origen)) {
                direccion = Direccion.IZQUIERDA;
            } else if (laberinto.col(destino) > laberinto.col(origen)) {
                direccion = Direccion.DERECHA;
            } else if (laberinto.fila(destino) < laberinto.fila(origen)) {
                direccion = Direccion.ARRIBA;
            } else {
                direccion = Direccion.ABAJO;
            }
        }
        animarMovimiento();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graficos) {
        super.paintComponent(graficos);
        if (laberinto == null) {
            return;
        }

        Insets margen = getInsets();
        int ancho = getWidth() - margen.left - margen.right;
        int alto = getHeight() - margen.top - margen.bottom;
        int lado = Math.min(ancho / laberinto.columnas(), alto / laberinto.filas());
        if (lado < 1) {
            return;
        }

        int anchoTablero = lado * laberinto.columnas();
        int altoTablero = lado * laberinto.filas();
        Graphics2D g = (Graphics2D) graficos.create();
        try {
            g.translate(margen.left + (ancho - anchoTablero) / 2,
                    margen.top + (alto - altoTablero) / 2);
            g.setColor(PaletaTemplo.BORDE_PLACA);
            g.drawRect(-1, -1, anchoTablero + 1, altoTablero + 1);
            g.clipRect(0, 0, anchoTablero, altoTablero);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(FUENTE.deriveFont((float) Math.max(9, Math.min(14, lado / 4))));

            long tiempo = tiempoVisual();
            dibujarCeldas(g, lado);
            dibujarRuta(g, lado, tiempo);
            dibujarRelajacion(g, lado);
            dibujarExplorador(g, lado, tiempo);
            dibujarEtiquetas(g, lado);
            if (laberinto.grafo() != null && lado >= 15) {
                dibujarPesos(g, lado);
            }
        } finally {
            g.dispose();
        }
    }

    private void dibujarCeldas(Graphics2D g, int lado) {
        for (int fila = 0; fila < laberinto.filas(); fila++) {
            for (int columna = 0; columna < laberinto.columnas(); columna++) {
                int x = columna * lado;
                int y = fila * lado;
                if (!laberinto.esLibre(fila, columna)) {
                    boolean conMusgo = (fila - columna) % FRECUENCIA_PIEDRA_LABRADA != 0;
                    g.drawImage(conMusgo ? MURO_MUSGO : MURO, x, y, lado, lado, null);
                    if (lado >= CELDA_DETALLADA && (fila + columna) % FRECUENCIA_ANTORCHAS == 0) {
                        dibujarAntorcha(g, x, y, lado);
                    }
                    continue;
                }

                boolean agrietado = (fila - columna) % FRECUENCIA_GRIETAS == 0;
                g.drawImage(agrietado ? SUELO_AGRIETADO : SUELO, x, y, lado, lado, null);
                if (laberinto.esEntrada(fila, columna)) {
                    g.drawImage(ENTRADA, x, y, lado, lado, null);
                } else if (laberinto.esSalida(fila, columna)) {
                    g.drawImage(SALIDA, x, y, lado, lado, null);
                    int medida = Math.max(1, lado / 2);
                    g.drawImage(RELIQUIA, x + lado / 4, y + lado / 6, medida, medida, null);
                }

                int nodo = laberinto.id(fila, columna);
                if (nodo == nodoActual) {
                    pintarEstado(g, PaletaTemplo.ACTUAL, x, y, lado);
                    g.setColor(PaletaTemplo.BORDE_ACTUAL);
                    g.drawRect(x, y, lado - 1, lado - 1);
                } else if (nodosEnRuta.contains(nodo)) {
                    pintarEstado(g, PaletaTemplo.RUTA, x, y, lado);
                } else if (vecinosConsultados.contains(nodo)) {
                    pintarEstado(g, PaletaTemplo.CONSULTADO, x, y, lado);
                } else if (nodosVisitados.contains(nodo) || nodosOrdenados.contains(nodo)) {
                    pintarEstado(g, PaletaTemplo.VISITADO, x, y, lado);
                }
            }
        }
    }

    private void pintarEstado(Graphics2D g, Color color, int x, int y, int lado) {
        g.setColor(color);
        g.fillRect(x, y, lado, lado);
    }

    private void dibujarRuta(Graphics2D g, int lado, long tiempo) {
        if (ruta.size() < 2) {
            return;
        }
        float grosor = Math.max(1, Math.min(6, lado / 11f));
        conOpacidad(g, 0.46f, brillo -> trazarRuta(brillo, lado, grosor * 2, tiempo));
        trazarRuta(g, lado, grosor, tiempo);
    }

    private void trazarRuta(Graphics2D g, int lado, float grosor, long tiempo) {
        g.setColor(PaletaTemplo.TRAZO_RUTA);
        g.setStroke(new BasicStroke(grosor,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 1; i < ruta.size(); i++) {
            int origen = ruta.get(i - 1);
            int destino = ruta.get(i);
            double avance = destino == destinoExplorador && origen == origenExplorador
                    && i == ruta.size() - 1 ? avanceMovimiento(tiempo) : 1;
            g.drawLine(centroX(origen, lado), centroY(origen, lado),
                    interpolar(centroX(origen, lado), centroX(destino, lado), avance),
                    interpolar(centroY(origen, lado), centroY(destino, lado), avance));
        }
        g.setStroke(new BasicStroke(1));
    }

    private double avanceMovimiento(long tiempo) {
        return duracionMovimiento == 0 ? 1 : Math.clamp((double) (tiempo - inicioMovimiento) / duracionMovimiento, 0, 1);
    }

    private int interpolar(int origen, int destino, double avance) {
        return origen + (int) Math.round((destino - origen) * avance);
    }

    private void dibujarRelajacion(Graphics2D g, int lado) {
        if (destinoRelajacion == SIN_NODO) {
            return;
        }
        g.setColor(PaletaTemplo.RELAJACION);
        g.setStroke(new BasicStroke(Math.max(1, lado / 20f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(centroX(nodoActual, lado), centroY(nodoActual, lado),
                centroX(destinoRelajacion, lado), centroY(destinoRelajacion, lado));
        g.setStroke(new BasicStroke(1));
    }

    private void dibujarAntorcha(Graphics2D g, int x, int y, int lado) {
        int medida = lado * 3 / 4;
        conOpacidad(g, 0.34f, brillo -> {
            brillo.setColor(PaletaTemplo.ENTRADA);
            brillo.fillOval(x + lado / 3, y + lado / 6, lado / 3, lado / 3);
        });
        g.drawImage(ANTORCHA, x + (lado - medida) / 2, y + lado / 8, medida, medida, null);
    }

    private void dibujarExplorador(Graphics2D g, int lado, long tiempo) {
        if (destinoExplorador == SIN_NODO) {
            return;
        }
        double avance = avanceMovimiento(tiempo);
        int origen = origenExplorador == SIN_NODO ? destinoExplorador : origenExplorador;
        int x = interpolar(centroX(origen, lado), centroX(destinoExplorador, lado), avance);
        int y = interpolar(centroY(origen, lado), centroY(destinoExplorador, lado), avance);

        // mientras explora el hada: el muñeco se dibuja quieto en la entrada
        // y el hada grande (con un brillito) es la que se mueve
        if (hadaExplorando) {
            dibujarMuneco(g, lado, centroX(celdaMuneco, lado), centroY(celdaMuneco, lado), Direccion.ABAJO);
            int tamanoHada = Math.max(1, lado / 2);
            conOpacidad(g, 0.35f, brillo -> {
                brillo.setColor(PaletaTemplo.ENTRADA);
                brillo.fillOval(x - tamanoHada / 2 - 3, y - tamanoHada / 2 - 3, tamanoHada + 6, tamanoHada + 6);
            });
            g.drawImage(HADA, x - tamanoHada / 2, y - tamanoHada / 2, tamanoHada, tamanoHada, null);
            return;
        }

        dibujarMuneco(g, lado, x, y, direccion);
        if (lado < CELDA_DETALLADA) {
            return;
        }
        // el hada chiquita acompaña al muñeco cuando no esta explorando
        int tamanoHada = Math.max(1, lado / 5);
        g.drawImage(HADA, x + lado / 6, y - lado / 4, tamanoHada, tamanoHada, null);
    }

    // dibuja el muñeco centrado en x,y viendo hacia la direccion que se le pase
    private void dibujarMuneco(Graphics2D g, int lado, int x, int y, Direccion haciaDonde) {
        int medida = Math.max(1, lado * 4 / 5);
        int recorteX = FOTOGRAMA_REPOSO * TAMANO_FOTOGRAMA;
        int recorteY = haciaDonde.ordinal() * TAMANO_FOTOGRAMA;
        g.drawImage(EXPLORADOR, x - medida / 2, y - medida / 2, x - medida / 2 + medida,
                y - medida / 2 + medida, recorteX, recorteY, recorteX + TAMANO_FOTOGRAMA,
                recorteY + TAMANO_FOTOGRAMA, null);
    }

    private void conOpacidad(Graphics2D g, float opacidad, Consumer<Graphics2D> dibujo) {
        Graphics2D capa = (Graphics2D) g.create();
        try {
            capa.setComposite(AlphaComposite.SrcOver.derive(opacidad));
            dibujo.accept(capa);
        } finally {
            capa.dispose();
        }
    }

    private int centroX(int nodo, int lado) {
        return laberinto.col(nodo) * lado + lado / 2;
    }

    private int centroY(int nodo, int lado) {
        return laberinto.fila(nodo) * lado + lado / 2;
    }

    private void dibujarEtiquetas(Graphics2D g, int lado) {
        if (lado < CELDA_DETALLADA) {
            return;
        }
        FontMetrics metricas = g.getFontMetrics();
        int alto = metricas.getHeight();
        for (int fila = 0; fila < laberinto.filas(); fila++) {
            if (laberinto.esEntrada(fila, 0)) {
                dibujarPlaca(g, "E", 2, fila * lado + 2, PaletaTemplo.TEXTO);
            }
            int ultimaColumna = laberinto.columnas() - 1;
            if (laberinto.esSalida(fila, ultimaColumna)) {
                int ancho = metricas.stringWidth("S") + 6;
                dibujarPlaca(g, "S", (ultimaColumna + 1) * lado - ancho - 2, fila * lado + 2, PaletaTemplo.TEXTO);
            }
        }
        for (int i = 0; i < ordenTopologico.size(); i++) {
            int nodo = ordenTopologico.get(i);
            // -1 es una celda que todavia no se muestra
            if (nodo < 0) {
                continue;
            }
            dibujarPlaca(g, Integer.toString(i + 1), laberinto.col(nodo) * lado + 2,
                    (laberinto.fila(nodo) + 1) * lado - alto - 2, PaletaTemplo.TEXTO);
        }
    }

    private void dibujarPesos(Graphics2D g, int lado) {
        for (int fila = 0; fila < laberinto.filas(); fila++) {
            for (int columna = 0; columna < laberinto.columnas(); columna++) {
                if (!laberinto.esLibre(fila, columna)) {
                    continue;
                }
                int nodo = laberinto.id(fila, columna);
                if (columna + 1 < laberinto.columnas() && laberinto.esLibre(fila, columna + 1)) {
                    dibujarPeso(g, nodo, laberinto.id(fila, columna + 1),
                            (columna + 1) * lado, centroY(nodo, lado), lado, "→", "←");
                }
                if (fila + 1 < laberinto.filas() && laberinto.esLibre(fila + 1, columna)) {
                    dibujarPeso(g, nodo, laberinto.id(fila + 1, columna),
                            centroX(nodo, lado), (fila + 1) * lado, lado, "↓", "↑");
                }
            }
        }
    }

    private void dibujarPeso(Graphics2D g, int origen, int destino, int x, int y,
                             int lado, String flecha, String flechaInversa) {
        Grafo grafo = laberinto.grafo();
        Arista arista = buscarArista(grafo, origen, destino);
        if (arista == null) {
            arista = buscarArista(grafo, destino, origen);
            flecha = flechaInversa;
        }
        if (arista == null) {
            return;
        }

        int peso = arista.getPeso();
        String texto = grafo.esDirigido() ? flecha + " " + peso : Integer.toString(peso);
        FontMetrics metricas = g.getFontMetrics();
        int ancho = metricas.stringWidth(texto) + 6;
        int alto = metricas.getHeight();
        if (ancho <= lado - 2 && alto <= lado - 2) {
            dibujarPlaca(g, texto, x - ancho / 2, y - alto / 2, peso < 0 ? PaletaTemplo.PESO_NEGATIVO : PaletaTemplo.TEXTO);
        }
    }

    private void dibujarPlaca(Graphics2D g, String texto, int x, int y, Color color) {
        FontMetrics metricas = g.getFontMetrics();
        int ancho = metricas.stringWidth(texto) + 6;
        int alto = metricas.getHeight();
        g.setColor(PaletaTemplo.PLACA);
        g.fillRect(x, y, ancho, alto);
        g.setColor(PaletaTemplo.BORDE_PLACA);
        g.drawRect(x, y, ancho - 1, alto - 1);
        g.setColor(color);
        g.drawString(texto, x + 3, y + metricas.getAscent());
    }

    private Arista buscarArista(Grafo grafo, int origen, int destino) {
        for (Arista arista : grafo.vecinos(origen)) {
            if (arista.getDestino() == destino) {
                return arista;
            }
        }
        return null;
    }

    private static BufferedImage cargar(String nombre) {
        String ruta = "/themes/forest-temple/" + nombre + ".png";
        try (InputStream recurso = PanelLaberinto.class.getResourceAsStream(ruta)) {
            if (recurso == null) {
                throw new IOException("Recurso no encontrado: " + ruta);
            }
            BufferedImage imagen = ImageIO.read(recurso);
            if (imagen == null) {
                throw new IOException("Imagen PNG inválida: " + ruta);
            }
            return imagen;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}

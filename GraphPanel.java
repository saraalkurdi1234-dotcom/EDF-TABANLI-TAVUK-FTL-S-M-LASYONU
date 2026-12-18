import javax.swing.*;
import java.awt.*;
import java.util.List;

/** 90 sn'lik Zaman/Doygunluk çizgi grafiği (-%100 ... +%100), 10 renk. */
public class GraphPanel extends JPanel {
    private static final Color[] COLORS = { Color.RED, Color.BLUE, new Color(0,150,0), Color.ORANGE, Color.MAGENTA,
        Color.CYAN.darker(), Color.BLACK, new Color(139,69,19), Color.PINK.darker(), Color.GRAY };
    private final List<Chicken> chickens;

    GraphPanel(List<Chicken> chickens) { this.chickens = chickens; setBackground(Color.WHITE); }

    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int L = 60, R = 120, Tp = 30, B = 50, w = getWidth() - L - R, h = getHeight() - Tp - B, N = FeederMonitor.DURATION;
        g.drawString("Zaman / Doygunluk Grafiği (0-90 sn)", L, 18);
        for (int y = -100; y <= 100; y += 25) {                       // yatay ızgara + etiketler
            int py = Tp + (int) ((100 - y) / 200.0 * h);
            g.setColor(y == 0 ? Color.DARK_GRAY : Color.LIGHT_GRAY); g.drawLine(L, py, L + w, py);
            g.setColor(Color.BLACK); g.drawString("%" + y, 10, py + 4);
        }
        for (int x = 0; x <= N; x += 10) {                            // dikey ızgara + etiketler
            int px = L + x * w / N;
            g.setColor(Color.LIGHT_GRAY); g.drawLine(px, Tp, px, Tp + h);
            g.setColor(Color.BLACK); g.drawString(x + " sn", px - 12, Tp + h + 18);
        }
        for (Chicken c : chickens) {                                  // çizgiler + gösterge
            g.setColor(COLORS[c.id % COLORS.length]); g.setStroke(new BasicStroke(2f));
            for (int t = 1; t < N; t++)
                g.drawLine(L + (t - 1) * w / N, y(c.history[t - 1], Tp, h), L + t * w / N, y(c.history[t], Tp, h));
            g.drawString("Tavuk " + c.id, L + w + 15, Tp + 15 + c.id * 18);
        }
    }

    private static int y(double v, int top, int h) { return top + (int) ((100 - v) / 200.0 * h); }
}

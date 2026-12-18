import javax.swing.*;
import java.awt.*;

/** Tek tavuk için panel: durum metni/rengi + 3 ilerleme çubuğu. */
public class ChickenPanel extends JPanel {
    private final JLabel title = new JLabel("", SwingConstants.CENTER);
    private final JProgressBar eat = bar("Yeme"), full = bar("Tokluk"), death = bar("Ölüm eşiği");

    ChickenPanel(Chicken c) {
        setLayout(new GridLayout(4, 1, 2, 2));
        setBorder(BorderFactory.createTitledBorder("Tavuk " + c.id + "  (C=" + c.C + " T=" + c.T + " S=" + c.S + ")"));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        add(title); add(eat); add(full); add(death);
    }

    private static JProgressBar bar(String s) {
        JProgressBar b = new JProgressBar(0, 1000);
        b.setStringPainted(true); b.setString(s); return b;
    }

    /** Monitör kilidi altında çağrılır. frac: son tick'ten beri geçen saniye kesri (akıcı animasyon). */
    void update(Chicken c, double frac) {
        Chicken.State s = c.state;
        String text; Color bg;
        switch (s) {
            case EATING -> { text = "YİYOR";  bg = new Color(144, 238, 144); }
            case FULL   -> { text = "TOK";    bg = new Color(173, 216, 230); }
            case HUNGRY -> { text = "ACIKTI"; bg = new Color(255, 200, 120); }
            default     -> { text = "ÖLÜ";    bg = new Color(190, 190, 190); frac = 0; }
        }
        setBackground(bg); title.setText(text);
        boolean live = s == Chicken.State.EATING || s == Chicken.State.FULL;
        eat.setValue(live ? pct((c.eaten + (s == Chicken.State.EATING ? frac : 0)) / c.C) : 0);
        full.setValue(s == Chicken.State.FULL ? pct((c.fullLeft - frac) / c.fullTotal) : 0);
        death.setValue(s == Chicken.State.HUNGRY ? pct((c.hungerLeft - frac) / c.S)
                     : s == Chicken.State.EATING ? pct(Math.max(0, c.hungerLeft) / (double) c.S) : 0);
    }

    private static int pct(double x) { return (int) (Math.max(0, Math.min(1, x)) * 1000); }
}

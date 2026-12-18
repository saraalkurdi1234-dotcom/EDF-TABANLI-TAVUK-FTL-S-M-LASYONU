import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

public class Main {
    static final int[][] DATA = { // {C, T, S}
        {15,20,10}, {4,15,6}, {12,25,22}, {5,12,7}, {15,30,28},
        {6,18,8}, {10,22,15}, {3,10,4}, {14,28,24}, {7,19,10} };

    public static void main(String[] args) throws Exception {
        double speed = args.length > 0 ? Double.parseDouble(args[0]) : 1;
        if (args.length > 1 && args[1].equals("stress")) { DATA[0][2] = 10; DATA[2][2] = 11; DATA[8][2] = 12; }

        // Tavukları oluştur (monitör Condition'ları için önce monitör gerekir -> geçici liste paylaşılır)
        List<Chicken> chickens = new ArrayList<>();
        FeederMonitor feeder = new FeederMonitor(chickens, FeederMonitor.plan(DATA)); // önce plan, sonra çalıştır
        for (int i = 0; i < DATA.length; i++)
            chickens.add(new Chicken(i, DATA[i][0], DATA[i][1], DATA[i][2], feeder));
        feeder.reset();                                    // bekleme kuyruğunu doldur

        // Arayüz: 10 panel
        JFrame f = new JFrame("EDF Tavuk Çiftliği");
        JPanel grid = new JPanel(new GridLayout(2, 5, 6, 6));
        List<ChickenPanel> panels = new ArrayList<>();
        for (Chicken c : chickens) { ChickenPanel p = new ChickenPanel(c); panels.add(p); grid.add(p); }
        f.add(grid); f.setSize(1300, 500); f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); f.setVisible(true);

        // Akıcı çubuklar için 50 ms'de bir ekranı yenile
        boolean[] graphShown = {false};
        new javax.swing.Timer(50, e -> {
            feeder.read(() -> {
                double frac = feeder.isOver() ? 0 : Math.min(1, (System.nanoTime() - feeder.lastTickNs) / (1e9 / speed));
                for (int i = 0; i < chickens.size(); i++) panels.get(i).update(chickens.get(i), frac);
            });
            if (feeder.isOver() && !graphShown[0]) {       // 90 sn bitti -> grafiği çiz
                graphShown[0] = true;
                JFrame g = new JFrame("Doygunluk Grafiği");
                g.add(new GraphPanel(chickens)); g.setSize(1000, 600); g.setVisible(true);
            }
        }).start();

        chickens.forEach(Thread::start);
        Thread clock = new Thread(() -> {                  // 1 sn hassasiyetli sistem saati
            try { for (int i = 0; i < FeederMonitor.DURATION; i++) { Thread.sleep((long) (1000 / speed)); feeder.tick(); } }
            catch (InterruptedException ignored) { }
        });
        clock.setDaemon(true); clock.start();
    }
}

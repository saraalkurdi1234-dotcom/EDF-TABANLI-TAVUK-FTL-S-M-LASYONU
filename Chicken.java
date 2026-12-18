/** Bir tavuk = bir iş parçacığı. Durum geçişlerini FeederMonitor (zamanlayıcı) yapar. */
public class Chicken extends Thread {
    public enum State { EATING, FULL, HUNGRY, DEAD }

    final int id, C, T, S;               // Doyma, Tok kalma, Açlık dayanma süreleri (sn)
    State state = State.HUNGRY;          // Başlangıçta herkes aç
    int eaten = 0;                       // Bu öğünde yemlikte geçen süre
    int hungerLeft;                      // Mutlak deadline'a kalan süre (EDF anahtarı)
    int fullLeft = 0, fullTotal = 1;     // Kalan tokluk / toplam tokluk (Tyeni)
    double fullPeak = 100;               // Tokluk evresinin başlangıç yüzdesi
    double startLevel = 0;               // Yemeye başlarken doygunluk yüzdesi
    final double[] history = new double[FeederMonitor.DURATION]; // saniyelik doygunluk %
    private final FeederMonitor feeder;
    private final java.util.concurrent.locks.Condition changed;

    Chicken(int id, int c, int t, int s, FeederMonitor feeder) {
        super("Tavuk-" + id);
        this.id = id; this.C = c; this.T = t; this.S = s; this.feeder = feeder;
        this.hungerLeft = s;
        this.changed = feeder.lock.newCondition();
        setDaemon(true);
    }

    java.util.concurrent.locks.Condition changed() { return changed; }

    /** Monitör durumunu değiştirene kadar uyur; her uyanışta yeni durumu raporlar. */
    @Override public void run() {
        while (feeder.awaitChange(this))
            System.out.printf("[t=%2d] Tavuk %d -> %s%n", feeder.time, id, state);
    }
}

import java.util.*;
import java.util.concurrent.locks.*;

/**
 * Yemlik = Monitör + EDF Zamanlayıcı. Kapasite 3.
 * Her saniye clock thread'i tick() çağırır: ölüm kontrolü -> EDF atama / kovma -> kayıt -> zaman ilerletme.
 */
public class FeederMonitor {
    static final int CAPACITY = 3, DURATION = 90;

    final ReentrantLock lock = new ReentrantLock(true);       // Tüm paylaşılan durumu korur
    private final List<Chicken> chickens;
    private final List<Chicken> waiting = new ArrayList<>();  // Aç tavuk kuyruğu (EDF ile seçilir)
    private final List<Chicken> eating  = new ArrayList<>();  // Yemlikteki tavuklar
        volatile int time = 0;
    volatile long lastTickNs = System.nanoTime();
    private volatile boolean over = false;

    /** Öncelik ağırlıkları. {0,0,0,0} = saf EDF (anahtar = kalan deadline). */
    private final double[] w;

    FeederMonitor(List<Chicken> chickens, double[] w) { this.chickens = chickens; this.w = w; }

    /** Planlama için GUI'siz, thread'siz bir kopya monitör üretir. */
    private static FeederMonitor shadow(int[][] d, double[] w) {
        List<Chicken> l = new ArrayList<>();
        FeederMonitor m = new FeederMonitor(l, w);
        for (int i = 0; i < d.length; i++) l.add(new Chicken(i, d[i][0], d[i][1], d[i][2], m));
        m.reset();
        return m;
    }

    /** 90 sn'yi önceden (hızlıca) simüle edip ölen tavuk sayısını döndürür. */
    private static int deaths(int[][] d, double[] w) {
        FeederMonitor m = shadow(d, w);
        for (int i = 0; i < DURATION; i++) m.tick();
        int n = 0;
        for (Chicken c : m.chickens) if (c.state == Chicken.State.DEAD) n++;
        return n;
    }

    /**
     * Sistem deterministik olduğundan monitör, gerçek çalışmadan önce ağırlıkları arar:
     * önce saf EDF, yetmezse hiç tavuk ölmeyen ilk ağırlık kümesi. Hiçbiri yoksa en az ölümlüsü.
     * (S değerleri fiziksel olarak imkânsızsa ölümsüz çizelge de yoktur.)
     */
    static double[] plan(int[][] d) {
        double[] best = {0, 0, 0, 0};
        int bestDeaths = deaths(d, best);
        Random r = new Random(1);
        for (int k = 0; k < 20000 && bestDeaths > 0; k++) {
            double[] cand = new double[4];
            for (int j = 0; j < 4; j++) cand[j] = r.nextDouble() * 4 - 2;
            int x = deaths(d, cand);
            if (x < bestDeaths) { bestDeaths = x; best = cand; }
        }
        System.out.println("Planlayıcı: öngörülen ölüm = " + bestDeaths + ", ağırlıklar = " + Arrays.toString(best));
        return best;
    }

    /** EDF önceliği: küçük = acil. Ağırlıklar sıfırsa tam EDF'dir. */
    private double key(Chicken c) {
        boolean e = c.state == Chicken.State.EATING;
        return c.hungerLeft + w[0] * (e ? c.C - c.eaten : c.C) + w[1] * c.C
             + (e ? w[2] * c.eaten : 0) + w[3] * c.T / (double) c.C;
    }

    /** Tavuklar oluşturulduktan sonra: hepsi aç olarak kuyruğa girer. */
    void reset() { lock.lock(); try { waiting.clear(); waiting.addAll(chickens); } finally { lock.unlock(); } }

    boolean isOver() { return over; }

    /** Chicken thread'i: durumu değişene kadar kendi Condition'ında bekler. false = thread bitebilir. */
    boolean awaitChange(Chicken c) {
        lock.lock();
        try {
            Chicken.State old = c.state;
            while (c.state == old && !over) c.changed().awaitUninterruptibly();
            return !over && c.state != Chicken.State.DEAD;
        } finally { lock.unlock(); }
    }

    /** GUI güvenli okuma için. */
    void read(Runnable r) { lock.lock(); try { r.run(); } finally { lock.unlock(); } }

    /** Bir saniyelik zamanlayıcı adımı. */
    void tick() {
        lock.lock();
        try {
            Map<Chicken, Chicken.State> before = new HashMap<>();
            for (Chicken c : chickens) before.put(c, c.state);

            // 1) Deadline kaçırma: sadece bekleyen (aç) tavuklar ölür
            for (Chicken c : new ArrayList<>(waiting))
                if (c.hungerLeft <= 0) { c.state = Chicken.State.DEAD; waiting.remove(c); }

            // 2) EDF atama + kesintili (preemptive) kovma:
            //    aday havuzu = bekleyenler + yiyenler; en acil 3 tavuk yemlikte kalır/girer, diğer yiyenler kovulur.
            List<Chicken> cand = new ArrayList<>(waiting);
            cand.addAll(eating);
            cand.sort(Comparator.comparingDouble(this::key)
                    .thenComparingInt((Chicken c) -> c.state == Chicken.State.EATING ? 0 : 1)  // eşitlikte içerideki kalır
                    .thenComparingInt(c -> c.id));
            Set<Chicken> chosen = new HashSet<>(cand.subList(0, Math.min(CAPACITY, cand.size())));
            for (Chicken c : new ArrayList<>(eating)) if (!chosen.contains(c)) preempt(c);
            for (Chicken c : cand) if (chosen.contains(c) && c.state == Chicken.State.HUNGRY) startEating(c);

            // 3) Bu saniyenin doygunluk yüzdesini kaydet
            if (time < DURATION) for (Chicken c : chickens) c.history[time] = level(c);

            // 4) Zamanı bir saniye ilerlet
            for (Chicken c : chickens) advance(c);
            time++;
            lastTickNs = System.nanoTime();
            if (time >= DURATION) over = true;

            // 5) Durumu değişen (veya bitişte tüm) thread'leri uyandır
            for (Chicken c : chickens) if (over || before.get(c) != c.state) c.changed().signalAll();
        } finally { lock.unlock(); }
    }

    private void startEating(Chicken h) {
        waiting.remove(h);
        h.startLevel = level(h);
        h.state = Chicken.State.EATING; h.eaten = 0;
        eating.add(h);
    }

    /** Kovulan tavuk yediği kadar tokluk kazanır: Tyeni = T * (yenen / C). */
    private void preempt(Chicken w) {
        eating.remove(w);
        if (w.eaten == 0) { w.state = Chicken.State.HUNGRY; waiting.add(w); return; }
        w.fullTotal = Math.max(1, (int) Math.round(w.T * (double) w.eaten / w.C));
        w.fullLeft = w.fullTotal;
        w.fullPeak = 100.0 * w.eaten / w.C;
        w.state = Chicken.State.FULL;
    }

    private void advance(Chicken c) {
        switch (c.state) {
            case EATING -> {
                c.eaten++; c.hungerLeft--;                       // deadline akmaya devam eder (EDF için)
                if (c.eaten >= c.C) {                            // tam doydu
                    eating.remove(c);
                    c.fullTotal = c.T; c.fullLeft = c.T; c.fullPeak = 100;
                    c.state = Chicken.State.FULL;
                }
            }
            case FULL -> {
                if (--c.fullLeft <= 0) { c.state = Chicken.State.HUNGRY; c.hungerLeft = c.S; waiting.add(c); }
            }
            case HUNGRY -> c.hungerLeft--;
            default -> { }
        }
    }

    /** Doygunluk yüzdesi: -100 (ölüm) ... +100 (tam tok). */
    private double level(Chicken c) {
        return switch (c.state) {
            case DEAD   -> -100;
            case HUNGRY -> -100.0 * (c.S - c.hungerLeft) / c.S;
            case EATING -> c.startLevel + (100 - c.startLevel) * c.eaten / c.C;
            case FULL   -> c.fullPeak * c.fullLeft / c.fullTotal;
        };
    }
}
